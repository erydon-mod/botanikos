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
    private static final int ALL_SIDES = NORTH | EAST | SOUTH | WEST;
    private static final int ALL_CORNERS = NW | NE | SE | SW;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int[] CORNER_SIDES = {NORTH | WEST, NORTH | EAST, SOUTH | EAST, SOUTH | WEST};
    private static final int[] CORNER_X = {-1, 1, 1, -1};
    private static final int[] CORNER_Z = {-1, -1, 1, 1};

    private LawnSlope() {
    }

    static int mask(BlockView view, BlockPos pos, int layers) {
        return mask(view, pos, layers, ALL_SIDES | ALL_CORNERS);
    }

    static int seamMask(BlockView view, BlockPos pos, int layers, Direction side) {
        int relevant = switch (side) {
            case NORTH -> NORTH | WEST | EAST | NW | NE;
            case EAST -> EAST | NORTH | SOUTH | NE | SE;
            case SOUTH -> SOUTH | EAST | WEST | SE | SW;
            case WEST -> WEST | SOUTH | NORTH | SW | NW;
            default -> 0;
        };
        return mask(view, pos, layers, relevant);
    }

    static int mask(BlockView view, BlockPos pos, int layers, int relevantBits) {
        if (relevantBits == 0) {
            return 0;
        }

        BlockPos.Mutable samplePos = new BlockPos.Mutable();
        if (layers == FULL_HEIGHT) {
            samplePos.set(pos, Direction.UP);
            if (coversSurface(view, samplePos, view.getBlockState(samplePos))) {
                return 0;
            }
        }

        int requiredSides = relevantBits & ALL_SIDES;
        for (int corner = 0; corner < CORNER_SIDES.length; corner++) {
            if ((relevantBits & (NW << corner)) != 0) {
                requiredSides |= CORNER_SIDES[corner];
            }
        }

        int unsupportedSides = 0;
        for (int side = 0; side < SIDES.length; side++) {
            int bit = NORTH << side;
            if ((requiredSides & bit) != 0 && !holdsAtHeight(view, samplePos.set(pos, SIDES[side]), layers)) {
                unsupportedSides |= bit;
            }
        }

        int result = unsupportedSides & relevantBits;
        for (int corner = 0; corner < CORNER_SIDES.length; corner++) {
            int bit = NW << corner;
            if ((relevantBits & bit) == 0 || (unsupportedSides & CORNER_SIDES[corner]) != 0) {
                continue;
            }
            samplePos.set(pos.getX() + CORNER_X[corner], pos.getY(), pos.getZ() + CORNER_Z[corner]);
            if (!holdsAtHeight(view, samplePos, layers)) {
                result |= bit;
            }
        }
        return result;
    }

    static float drop(int mask, float x, float z) {
        float distance = INSET;
        if ((mask & NORTH) != 0) {
            distance = Math.min(distance, z);
        }
        if ((mask & EAST) != 0) {
            distance = Math.min(distance, 1.0f - x);
        }
        if ((mask & SOUTH) != 0) {
            distance = Math.min(distance, 1.0f - z);
        }
        if ((mask & WEST) != 0) {
            distance = Math.min(distance, x);
        }
        float fraction = 1.0f - Math.max(0.0f, distance) / INSET;
        if (x < INSET) {
            if (z < INSET) {
                fraction = Math.max(fraction, cornerFraction(mask, NORTH | WEST, NW, x, z));
            } else if (z > 1.0f - INSET) {
                fraction = Math.max(fraction, cornerFraction(mask, SOUTH | WEST, SW, x, 1.0f - z));
            }
        } else if (x > 1.0f - INSET) {
            if (z < INSET) {
                fraction = Math.max(fraction, cornerFraction(mask, NORTH | EAST, NE, 1.0f - x, z));
            } else if (z > 1.0f - INSET) {
                fraction = Math.max(fraction, cornerFraction(mask, SOUTH | EAST, SE, 1.0f - x, 1.0f - z));
            }
        }
        return STEP_HEIGHT * Math.min(1.0f, fraction);
    }

    private static float cornerFraction(int mask, int edges, int corner, float dx, float dz) {
        float distanceFromTip = (Math.max(0.0f, dx) + Math.max(0.0f, dz)) / INSET;
        if ((mask & edges) == edges) {
            return 2.0f - distanceFromTip;
        }
        return (mask & corner) != 0 ? 1.0f - distanceFromTip : 0.0f;
    }

    // Side clipping only accounts for terrain that fills a column continuously from the bottom.
    static int surfaceLayers(BlockView view, BlockPos pos, BlockState state) {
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

    private static boolean holdsAtHeight(BlockView view, BlockPos pos, int layers) {
        BlockState state = view.getBlockState(pos);
        return surfaceLayers(view, pos, state) >= layers
            || (layers > FULL_HEIGHT / 2 && state.contains(Properties.SLAB_TYPE) && state.get(Properties.SLAB_TYPE) == SlabType.TOP);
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
