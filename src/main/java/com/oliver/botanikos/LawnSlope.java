package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.SlabType;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

final class LawnSlope {
    static final int NORTH = 1;
    static final int EAST = 2;
    static final int SOUTH = 4;
    static final int WEST = 8;
    static final int NW = 16;
    static final int NE = 32;
    static final int SE = 64;
    static final int SW = 128;
    static final float INSET = 5.0f / 16.0f;
    static final float STEP_HEIGHT = 1.0f / 8.0f;

    private static final int FULL_HEIGHT = 8;
    // One byte per column. Height includes a lawn cap above a full support.
    private static final int HEIGHT = 31;
    private static final int TOP_SLAB = 17; // taller than any two stacked cells
    private static final int LAWN_TOP = 32;
    private static final int LAWN_BASE = 64;
    private static final int COVERED = 128;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private LawnSlope() {
    }

    // The low byte marks lowered edges and tips. The high byte marks raised ones.
    // These bits live only during chunk meshing, never in a block state or a save.
    record Survey(int mask, int hiddenWalls, long columns) {
        static final Survey FLAT = new Survey(0, 0, 0);
        // Flat interiors never need seam samples or wedge restoration.
        static final Survey INTERIOR = new Survey(0, NORTH | EAST | SOUTH | WEST, 0);

        boolean covered(int side) {
            return (column(columns, side) & COVERED) != 0;
        }

        // The three points on the other side of a seam involve exactly the same
        // four columns at each end. No second world scan or neighbour model bake.
        int lowerSeam(int side, int layers, int lower) {
            int opposite = (side + 2) & 3;
            int next = (side + 1) & 3;
            int previous = (side + 3) & 3;
            int here = layers | LAWN_TOP;
            return edge(lower, here, NORTH << opposite)
                | corner(lower, here, column(columns, previous), column(columns, side + 4), NW << previous)
                | corner(lower, here, column(columns, next), column(columns, next + 4), NW << opposite);
        }
    }

    static Survey survey(BlockView view, BlockPos pos, int layers, BlockState above) {
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        boolean covered = above != null && coversSurface(view, cursor.set(pos, Direction.UP), above);
        int hidden = 0;
        long columns = 0;
        int mask = 0;
        for (int i = 0; i < 4; i++) {
            int side = sample(view, cursor.set(pos, SIDES[i]), layers, !covered);
            if ((side & LAWN_BASE) != 0 && (side & HEIGHT) >= layers) {
                hidden |= NORTH << i;
            }
            columns |= (long) side << (8 * i);
            if (!covered) {
                mask |= edge(layers, side, NORTH << i);
            }
        }
        if (!covered) {
            for (int i = 0; i < 4; i++) {
                int x = i == 0 || i == 3 ? -1 : 1;
                int z = i < 2 ? -1 : 1;
                cursor.set(pos.getX() + x, pos.getY(), pos.getZ() + z);
                int diagonal = sample(view, cursor, layers, true);
                columns |= (long) diagonal << (8 * (i + 4));
                mask |= corner(layers, column(columns, (i + 3) & 3), column(columns, i), diagonal, NW << i);
            }
        }
        return mask == 0 && hidden == Survey.INTERIOR.hiddenWalls() ? Survey.INTERIOR : new Survey(mask, hidden, columns);
    }

    private static int column(long columns, int index) {
        return (int) (columns >>> (index * 8)) & 255;
    }

    private static int sample(BlockView view, BlockPos.Mutable cursor, int layers, boolean exposed) {
        BlockState state = view.getBlockState(cursor);
        boolean lawn = state.getBlock() instanceof MowedLawnBlock;
        int height = surfaceLayers(view, cursor, state);
        if (height == 0 && state.contains(Properties.SLAB_TYPE) && state.get(Properties.SLAB_TYPE) == SlabType.TOP) {
            return TOP_SLAB;
        }
        int flags = lawn ? LAWN_BASE | LAWN_TOP : 0;
        // A lawn cap may start above a full block. A solid wall or a plant's
        // planting offset alone should never make the lower turf rise.
        if (exposed && height == FULL_HEIGHT && (layers >= FULL_HEIGHT - 1 || !lawn)) {
            cursor.move(Direction.UP);
            BlockState cap = view.getBlockState(cursor);
            if (cap.getBlock() instanceof MowedLawnBlock) {
                return flags | LAWN_TOP | COVERED | (height + surfaceLayers(view, cursor, cap));
            }
            if (lawn && layers == FULL_HEIGHT && coversSurface(view, cursor, cap)) {
                flags |= COVERED;
            }
        }
        return height | flags;
    }

    private static int edge(int layers, int adjacent, int bit) {
        if (supportHeight(adjacent, layers) < layers) {
            return bit;
        }
        return lawnHeight(adjacent) >= layers + 2 ? bit << 8 : 0;
    }

    private static int corner(int layers, int a, int b, int c, int bit) {
        int low = Math.min(supportHeight(a, layers), Math.min(supportHeight(b, layers), supportHeight(c, layers)));
        int high = Math.max(lawnHeight(a), Math.max(lawnHeight(b), lawnHeight(c)));
        if (low < layers) {
            // At a mixed 3/4/5 corner the middle tile stays at 4, meeting both ramps.
            if (low > 0 && low == layers - 1 && high > layers
                && (lawnHeight(a) == low || lawnHeight(b) == low || lawnHeight(c) == low)) {
                return 0;
            }
            return bit;
        }
        if (high < layers + 2) {
            return 0;
        }
        // A one-layer cap sees air above the exposed full lawn and slopes
        // almost to its base. A taller column at the same corner mustn't lift
        // the full lawn past that cap: the shared base wall is already hidden.
        if (layers == FULL_HEIGHT && (lawnHeight(a) == FULL_HEIGHT + 1
                || lawnHeight(b) == FULL_HEIGHT + 1 || lawnHeight(c) == FULL_HEIGHT + 1)) {
            return 0;
        }
        return bit << 8;
    }

    private static int supportHeight(int column, int layers) {
        // A top slab can support this edge and leave the lower neighbour exposed.
        if (column == TOP_SLAB) {
            return layers > FULL_HEIGHT / 2 ? FULL_HEIGHT : 0;
        }
        return column & HEIGHT;
    }

    private static int lawnHeight(int column) {
        return (column & LAWN_TOP) == 0 ? 0 : column & HEIGHT;
    }

    static float offset(int mask, int bit, float downScale) {
        return (mask & bit) != 0 ? -STEP_HEIGHT * downScale : (mask & (bit << 8)) != 0 ? STEP_HEIGHT : 0;
    }

    // Interpolate the very same planes as the roof triangles. Beyond the block
    // boundary a blade keeps the height of its owner's edge.
    static float offsetAt(int mask, float x, float z, float downScale) {
        float dx = Math.min(x, 1.0f - x);
        float dz = Math.min(z, 1.0f - z);
        int xSide = x < 0.5f ? WEST : EAST;
        int zSide = z < 0.5f ? NORTH : SOUTH;
        float fx = 1 - Math.max(0, dx) / INSET;
        float fz = 1 - Math.max(0, dz) / INSET;
        if (dx >= INSET) {
            return dz >= INSET ? 0 : fz * offset(mask, zSide, downScale);
        }
        float sx = offset(mask, xSide, downScale);
        if (dz >= INSET) {
            return fx * sx;
        }
        float sz = offset(mask, zSide, downScale);
        int corner = xSide == WEST ? (zSide == NORTH ? NW : SW) : (zSide == NORTH ? NE : SE);
        float tip = offset(mask, corner, downScale);
        return fx * sx + fz * sz + Math.max(0, fx + fz - 1) * (tip - sx - sz);
    }

    // Side clipping only accounts for terrain that fills a column continuously from the bottom.
    static int surfaceLayers(BlockView view, BlockPos pos, BlockState state) {
        if (state.isOf(Botanikos.MOWED_LAWN)) {
            return FULL_HEIGHT;
        }
        if (state.isAir()) {
            return 0;
        }
        if (state.contains(Properties.LAYERS)) {
            return isFullWidthLayer(view, pos, state) ? state.get(Properties.LAYERS) : 0;
        }
        if (state.contains(Properties.SLAB_TYPE)) {
            return switch (state.get(Properties.SLAB_TYPE)) {
                case BOTTOM -> FULL_HEIGHT / 2;
                case TOP -> 0;
                case DOUBLE -> FULL_HEIGHT;
            };
        }
        return state.isIn(Tags.FULL_GROUND) || state.isFullCube(view, pos) ? FULL_HEIGHT : 0;
    }

    private static boolean coversSurface(BlockView view, BlockPos pos, BlockState state) {
        // A thin layer such as snow can cover the turf even without collision.
        return !state.isAir() && (state.isIn(Tags.FULL_GROUND)
            || state.isSideSolidFullSquare(view, pos, Direction.DOWN)
            || isFullWidthLayer(view, pos, state));
    }

    static boolean isFullWidthLayer(BlockView view, BlockPos pos, BlockState state) {
        // Plant offset and vertical layer states can also carry LAYERS without filling the ground footprint.
        return state.isOf(Botanikos.MOWED_LAWN_LAYER) || state.isOf(Blocks.SNOW)
            || (state.contains(Properties.LAYERS)
            && !state.getCollisionShape(view, pos).isEmpty()
            && hasFullLowerFace(view, pos, state));
    }

    static boolean hasFullLowerFace(BlockView view, BlockPos pos, BlockState state) {
        return Block.isFaceFullSquare(state.getCullingShape(view, pos), Direction.DOWN);
    }

    private static final class Tags {
        private static final TagKey<Block> FULL_GROUND = TagKey.of(RegistryKeys.BLOCK, new Identifier("botanikos", "slope_full_ground"));
    }
}
