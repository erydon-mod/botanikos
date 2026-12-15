package com.oliver.botanikos;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.fluid.FluidState;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

public final class LawnGeometryTest {
    private static final BlockPos ORIGIN = BlockPos.ORIGIN;
    private static final float STEP = LawnSlope.STEP_HEIGHT;

    public static void main(String[] args) {
        check(Botanikos.MOWED_LAWN.getStateManager().getStates().size() == 4, "Full lawn states");
        check(Botanikos.MOWED_LAWN_LAYER.getStateManager().getStates().size() == 64, "Layer states");
        Plot plot = new Plot();
        for (int low = 1; low <= 8; low++) {
            for (int high = low; high <= 8; high++) {
                plot.set(low, high, low, high);
                float left = plot.height(ORIGIN, 1, 0.5f);
                float right = plot.height(ORIGIN.east(), 0, 0.5f);
                check(left == (low + (high - low >= 2 ? 1 : 0)) * STEP, "Lower edge rise");
                check(right == (high - (high > low ? 1 : 0)) * STEP, "Upper edge drop");
                check(right - left == Math.max(0, high - low - 2) * STEP, "Remaining vertical face");
                check(plot.height(ORIGIN, 1 - LawnSlope.INSET, 0.5f) == low * STEP, "Bevel width");
            }
        }

        // A repeating two-by-two plot exercises every ordering of heights at a shared tip.
        for (int pattern = 0; pattern < 4096; pattern++) {
            int a = 1 + (pattern & 7), b = 1 + ((pattern >>> 3) & 7);
            int c = 1 + ((pattern >>> 6) & 7), d = 1 + (pattern >>> 9);
            plot.set(a, b, c, d);
            int low = Math.min(Math.min(a, b), Math.min(c, d));
            int high = Math.max(Math.max(a, b), Math.max(c, d));
            int target = low + (high - low >= 2 ? 1 : 0);
            check(plot.height(ORIGIN, 1, 1) == Math.max(a - 1, Math.min(a + 1, target)) * STEP, "Corner");
            LawnSlope.Survey here = plot.survey(ORIGIN);
            for (int i = 0; i < 4; i++) {
                Direction side = LawnSlopeSurface.SIDES[i];
                BlockPos other = ORIGIN.offset(side);
                int adjacent = plot.layers(other);
                check(((here.hiddenWalls() >>> i) & 1) == (adjacent >= a ? 1 : 0), "Shared wall");
                if (adjacent < a) {
                    int seam = here.lowerSeam(i, a, adjacent);
                    int opposite = (i + 2) & 3;
                    int bits = (1 << opposite) | (LawnSlope.NW << opposite) | (LawnSlope.NW << ((opposite + 1) & 3));
                    check(((seam ^ plot.survey(other).mask()) & (bits | bits << 8)) == 0, "Clipped side");
                }
            }
        }

        plot.set(8, 8, 8, 8);
        plot.ground[0] = Botanikos.MOWED_LAWN.getDefaultState();
        check(plot.survey(ORIGIN).mask() == 0, "Full block and eight layers");
        plot.cap = layer(1);
        check(plot.height(ORIGIN, 1, 0.5f) == 1, "One eighth above block boundary");
        plot.cap = layer(2);
        check(plot.height(ORIGIN, 1, 0.5f) == 1 + STEP, "Two eighths above block boundary");
        plot.ground[2] = layer(4);
        LawnSlope.Survey mixed = plot.survey(ORIGIN);
        check(mixed.covered(1) && (mixed.hiddenWalls() & LawnSlope.EAST) != 0
            && (mixed.mask() & LawnSlope.SE) != 0, "Stacked corner needs a closing wedge");
        plot.cap = Blocks.AIR.getDefaultState();
        plot.set(6, 4, 6, 4);
        plot.north = Blocks.STONE_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.TOP);
        int eastSeam = plot.survey(ORIGIN).lowerSeam(1, 6, 4);
        check((eastSeam & LawnSlope.NW) != 0 && (eastSeam & (LawnSlope.SW << 8)) != 0,
            "Top slab covers only the upper half of a mixed seam");
        plot.north = null;
        plot.set(1, 1, 1, 1);
        plot.ground[1] = Blocks.STONE.getDefaultState();
        check(plot.height(ORIGIN, 1, 0.5f) == STEP, "No ramp against a wall");
        plot.ground[1] = Blocks.AIR.getDefaultState();
        check(plot.height(ORIGIN, 1, 0.5f) == 1f / 256, "Thin lawn skin");
        System.out.println("Lawn seams passed for all height pairs, 4096 corners and stacked edges.");
    }

    private static BlockState layer(int height) {
        return Botanikos.MOWED_LAWN_LAYER.getDefaultState().with(Properties.LAYERS, height);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static final class Plot implements BlockView {
        final BlockState[] ground = new BlockState[4];
        BlockState cap = Blocks.AIR.getDefaultState();
        BlockState north;

        void set(int a, int b, int c, int d) {
            ground[0] = layer(a);
            ground[1] = layer(b);
            ground[2] = layer(c);
            ground[3] = layer(d);
        }

        int layers(BlockPos pos) {
            return LawnSlope.surfaceLayers(this, pos, getBlockState(pos));
        }

        LawnSlope.Survey survey(BlockPos pos) {
            return LawnSlope.survey(this, pos, layers(pos), layers(pos) == 8 ? getBlockState(pos.up()) : null);
        }

        float height(BlockPos pos, float x, float z) {
            float y = STEP * layers(pos);
            return y + LawnSlope.offsetAt(survey(pos).mask(), x, z, LawnSlopeSurface.dropScale(y));
        }

        public BlockState getBlockState(BlockPos pos) {
            if (north != null && pos.getX() == 0 && pos.getZ() == -1 && pos.getY() == 0) return north;
            int index = (pos.getX() & 1) + 2 * (pos.getZ() & 1);
            if (pos.getY() == 0) return ground[index];
            return pos.getY() == 1 && index == 1 ? cap : Blocks.AIR.getDefaultState();
        }

        public int getHeight() { return 384; }
        public int getBottomY() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    }
}
