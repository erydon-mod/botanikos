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

        checkStackedCorners(plot);
        plot.set(8, 8, 8, 8);
        plot.ground[0] = Botanikos.MOWED_LAWN.getDefaultState();
        check(plot.survey(ORIGIN).mask() == 0, "Full block and eight layers");
        plot.caps[1] = layer(1);
        check(plot.height(ORIGIN, 1, 0.5f) == 1, "One eighth above block boundary");
        plot.caps[1] = layer(2);
        check(plot.height(ORIGIN, 1, 0.5f) == 1 + STEP, "Two eighths above block boundary");
        plot.ground[2] = layer(4);
        LawnSlope.Survey mixed = plot.survey(ORIGIN);
        check(mixed.covered(1) && (mixed.hiddenWalls() & LawnSlope.EAST) != 0
            && (mixed.mask() & LawnSlope.SE) != 0, "Stacked corner needs a closing wedge");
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
        System.out.println("Lawn seams passed for all height pairs, 4096 corners and 16384 stacked corners.");
    }

    private static void checkStackedCorners(Plot plot) {
        // The lower block's wall is culled against a full neighbour. Its lip must
        // never stick up above that neighbour's visible roof, even at a single tip.
        BlockPos eastCap = ORIGIN.east().up();
        for (int low = 1; low <= 8; low++) {
            for (int high = 9; high <= 16; high++) {
                for (int south = 1; south <= 16; south++) {
                    for (int diagonal = 1; diagonal <= 16; diagonal++) {
                        plot.set(low, high, south, diagonal);
                        float left = plot.height(ORIGIN, 1, 1);
                        float right = 1 + plot.height(eastCap, 0, 1);
                        if (left > right) {
                            throw new AssertionError("Exposed lawn lip at " + low + "/" + high + "/"
                                + south + "/" + diagonal + ": " + left + " > " + right);
                        }
                    }
                }
            }
        }

        // Both full-height neighbours share the low tip. The two-layer step
        // must still meet the rising bevel in the middle of the east edge.
        plot.set(8, 10, 8, 9);
        plot.ground[0] = Botanikos.MOWED_LAWN.getDefaultState();
        check(plot.height(ORIGIN, 1, 1) == 1 && plot.height(ORIGIN.south(), 1, 0) == 1, "Shared stacked tip");
        check(plot.height(ORIGIN, 1, 0.5f) == 1 + STEP, "Keep the uphill bevel beside a thin cap");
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
        final BlockState[] caps = new BlockState[4];
        BlockState north;

        void set(int a, int b, int c, int d) {
            column(0, a);
            column(1, b);
            column(2, c);
            column(3, d);
        }

        private void column(int index, int height) {
            ground[index] = height > 8 ? Botanikos.MOWED_LAWN.getDefaultState() : layer(height);
            caps[index] = height > 8 ? layer(height - 8) : Blocks.AIR.getDefaultState();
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
            return pos.getY() == 1 ? caps[index] : Blocks.AIR.getDefaultState();
        }

        public int getHeight() { return 384; }
        public int getBottomY() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    }
}
