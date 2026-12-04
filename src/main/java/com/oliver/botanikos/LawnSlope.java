package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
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
    static final float INSET = 5.0f / 16.0f;
    static final float STEP_HEIGHT = 1.0f / 8.0f;

    private static final int FULL_HEIGHT = 8;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final TagKey<Block> FULL_GROUND = TagKey.of(RegistryKeys.BLOCK, new Identifier("botanikos", "slope_full_ground"));

    private LawnSlope() {
    }

    static int mask(BlockView view, BlockPos pos, int layers) {
        return mask(view, pos, layers, NORTH | EAST | SOUTH | WEST);
    }

    static int mask(BlockView view, BlockPos pos, int layers, int relevantSides) {
        if (relevantSides == 0) {
            return 0;
        }

        BlockPos.Mutable samplePos = new BlockPos.Mutable();
        if (layers == FULL_HEIGHT) {
            samplePos.set(pos, Direction.UP);
            if (coversSurface(view, samplePos, view.getBlockState(samplePos))) {
                return 0;
            }
        }

        int result = 0;
        for (int side = 0; side < SIDES.length; side++) {
            int bit = 1 << side;
            if ((relevantSides & bit) == 0) {
                continue;
            }
            samplePos.set(pos, SIDES[side]);
            BlockState adjacent = view.getBlockState(samplePos);
            if (layers == 1) {
                if (!coversSurface(view, samplePos, adjacent)) {
                    samplePos.move(Direction.DOWN);
                    if (surfaceLayers(view.getBlockState(samplePos)) == FULL_HEIGHT) {
                        result |= bit;
                    }
                }
            } else if (surfaceLayers(adjacent) == layers - 1) {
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
        return STEP_HEIGHT * (1.0f - Math.max(0.0f, distance) / INSET);
    }

    static int surfaceLayers(BlockState state) {
        if (state.contains(Properties.LAYERS)) {
            return state.get(Properties.LAYERS);
        }
        return state.isIn(FULL_GROUND) ? FULL_HEIGHT : 0;
    }

    private static boolean coversSurface(BlockView view, BlockPos pos, BlockState state) {
        // A layer can cover the join even when its lowest state has no collision, as with snow.
        return !state.isAir() && (surfaceLayers(state) != 0
            || state.getCollisionShape(view, pos).getMin(Direction.Axis.Y) <= 0.0);
    }
}
