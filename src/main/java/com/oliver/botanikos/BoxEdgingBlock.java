package com.oliver.botanikos;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

final class BoxEdgingBlock extends Block {
    static final BooleanProperty TALL = BooleanProperty.of("tall");
    static final EnumProperty<Direction.Axis> AXIS = Properties.HORIZONTAL_AXIS;
    static final IntProperty LAYERS = Properties.LAYERS;
    private static final Map<Direction, BooleanProperty> CONNECTIONS = Map.of(
        Direction.NORTH, Properties.NORTH, Direction.EAST, Properties.EAST,
        Direction.SOUTH, Properties.SOUTH, Direction.WEST, Properties.WEST);
    private static final int PROFILE_COUNT = 16;
    private static final int SHAPE_RESOLUTION = 16;
    private static final VoxelShape[][] SHORT_SHAPES = buildShapes(false);
    private static final VoxelShape[][] TALL_SHAPES = buildShapes(true);
    private static final Map<StepShape, VoxelShape> STEP_SHAPES = new ConcurrentHashMap<>();
    private static final Cache<Incline, VoxelShape> SLOPE_SHAPES = CacheBuilder.newBuilder().maximumSize(192).build();
    private final String tooltipKey;

    BoxEdgingBlock(Settings settings, String tooltipKey) {
        super(settings);
        this.tooltipKey = tooltipKey;
        setDefaultState(getStateManager().getDefaultState().with(AXIS, Direction.Axis.Z).with(TALL, false)
            .with(LAYERS, 8)
            .with(Properties.NORTH, false).with(Properties.EAST, false)
            .with(Properties.SOUTH, false).with(Properties.WEST, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(AXIS, TALL, LAYERS, Properties.NORTH, Properties.EAST, Properties.SOUTH, Properties.WEST);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        BlockView world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        BlockPos support = pos.down();
        BlockState below = world.getBlockState(support);
        BlockState state = getDefaultState().with(AXIS, context.getHorizontalPlayerFacing().getAxis())
            .with(TALL, below.isOf(this) || world.getBlockState(pos.up()).isOf(this))
            .with(LAYERS, below.isOf(this) ? below.get(LAYERS) : PlantingSurface.layersAt(world, support, below));
        return updateConnections(state, world, pos);
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        boolean connects = neighborState.isOf(this);
        if (direction.getAxis().isVertical()) {
            state = state.with(TALL, connects || world.getBlockState(pos.offset(direction.getOpposite())).isOf(this));
            if (direction == Direction.DOWN) {
                int layers = connects ? neighborState.get(LAYERS) : PlantingSurface.layersAt(world, neighborPos, neighborState);
                if (state.get(LAYERS) != layers) {
                    state = updateConnections(state.with(LAYERS, layers), world, pos);
                }
            }
            return state;
        }
        return state.with(CONNECTIONS.get(direction), connects && state.get(LAYERS).equals(neighborState.get(LAYERS)));
    }

    private BlockState updateConnections(BlockState state, BlockView world, BlockPos pos) {
        for (Direction side : Direction.Type.HORIZONTAL) {
            BlockState neighbor = world.getBlockState(pos.offset(side));
            state = state.with(CONNECTIONS.get(side), neighbor.isOf(this) && state.get(LAYERS).equals(neighbor.get(LAYERS)));
        }
        return state;
    }

    record Layout(int key, int shorter, int above, int below, int belowShorter, HedgeSlope bend) {
        long slope() { return bend.rise(); }
    }

    private record Row(int mask, int shorter, long rise) {
        static final Row NONE = new Row(-1, 0, 0);
    }

    // Saved connections stay level for renderers without a world view. Resolve inclines
    // locally so old edging, pasted rows and neighbours across a cell boundary all join.
    static Layout survey(BlockState state, BlockView world, BlockPos pos) {
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        boolean tall = state.get(TALL);
        Row here = row(state, world, pos, 0, cursor, tall);
        Row below = Row.NONE, above = Row.NONE;
        boolean stretch = false;
        long lowerRise = 0;
        if (tall) {
            BlockState lower = PlantingSurface.outlineNeighbor(world, cursor.set(pos, Direction.DOWN));
            BlockState upper = PlantingSurface.outlineNeighbor(world, cursor.set(pos, Direction.UP));
            if (lower.isOf(state.getBlock())) {
                below = row(lower, world, pos, -1, cursor, true);
                // A legacy lower piece stretched to y=1 ends on a level plane.
                if (lower.get(LAYERS).equals(state.get(LAYERS))) lowerRise = below.rise;
            }
            if (upper.isOf(state.getBlock())) {
                above = row(upper, world, pos, 1, cursor, false);
                stretch = upper.get(LAYERS) == 8 && state.get(LAYERS) != 8;
            }
        }
        return new Layout(here.mask, here.shorter, above.mask, below.mask, below.shorter,
            HedgeSlope.of(here.mask, here.rise, below.mask, lowerRise, stretch));
    }

    private static Row row(BlockState state, BlockView world, BlockPos pos, int dy, BlockPos.Mutable cursor,
                           boolean checkHeight) {
        Block species = state.getBlock();
        int layers = state.get(LAYERS);
        int crossing = layers >= 7 ? 1 : layers <= 2 ? -1 : 0;
        int mask = connectionMask(state), shorter = 0;
        long rise = 0;
        int x = pos.getX(), y = pos.getY() + dy, z = pos.getZ();
        // Cardinal, then 45°, then 2:1. A nearer arm occupies the whole quadrant.
        for (HedgeDirection arm : HedgeDirection.ALL) {
            if ((mask & arm.closer) != 0 || !checkHeight && (mask & arm.bit) != 0) continue;
            cursor.set(x + arm.dx, y, z + arm.dz);
            BlockState neighbour = PlantingSurface.outlineNeighbor(world, cursor);
            int delta = neighbour.isOf(species) ? neighbour.get(LAYERS) - layers : 8;
            if (Math.abs(delta) > 2 && crossing != 0) {
                // A planted uphill neighbour needs a layer under it. The exposed sides
                // of an ordinary level run usually end here after one read.
                if (crossing > 0 && neighbour.isAir()) continue;
                neighbour = PlantingSurface.outlineNeighbor(world, cursor.move(0, crossing, 0));
                if (neighbour.isOf(species)) delta = crossing * 8 + neighbour.get(LAYERS) - layers;
            }
            if (Math.abs(delta) > 2) continue;
            if (arm.closer != 0 && !clearRoute(world, cursor, x, z, 8 * y + layers, delta, arm)) continue;
            mask |= arm.bit;
            rise |= (delta & 15L) << (4 * arm.ordinal());
            if (checkHeight && !neighbour.get(TALL)) shorter |= arm.bit;
        }
        return new Row(mask, shorter, rise);
    }

    // Both ends inspect the same columns, regardless of placement order or a
    // step across a block boundary. Heights are in eighths, with 8 at y = 0.
    private static boolean clearRoute(BlockView world, BlockPos.Mutable cursor, int x, int z,
                                      int height, int delta, HedgeDirection arm) {
        int low = height + Math.min(0, delta), high = height + Math.max(0, delta);
        // Mirror the uphill air check when looking down from a pasted, unsupported row.
        if (delta < 0 && ((low - 1) >> 3) != ((high - 1) >> 3)
            && PlantingSurface.outlineNeighbor(world, cursor.set(x, (low - 1) >> 3, z)).isAir()) return false;
        int tx = x + arm.dx, tz = z + arm.dz;
        if (arm.length < 1) {
            return clearColumn(world, cursor, tx, z, low, high, false)
                && clearColumn(world, cursor, x, tz, low, high, false);
        }
        // Divide towards zero to get the single step along the longer axis.
        // The two middle cells carry the span. The outer corners prevent an X
        // across parallel rows, as in ERYDON's Georgian wall connection rule.
        int mx = arm.dx / 2, mz = arm.dz / 2;
        return clearColumn(world, cursor, x + mx, z + mz, low, high, true)
            && clearColumn(world, cursor, tx - mx, tz - mz, low, high, true)
            && clearColumn(world, cursor, x + 2 * mx, z + 2 * mz, low, high, false)
            && clearColumn(world, cursor, tx - 2 * mx, tz - 2 * mz, low, high, false);
    }

    private static boolean clearColumn(BlockView world, BlockPos.Mutable cursor, int x, int z,
                                       int low, int high, boolean passage) {
        // A missing chunk is not a clear passage. Never load one while picking.
        if (world instanceof World level) {
            world = level.getChunkManager().getWorldChunk(x >> 4, z >> 4);
            if (world == null) return false;
        }
        int first = (low - 1) >> 3, last = (high - 1) >> 3;
        // Include any shorter connection reachable by either end on a nearby tier.
        for (int row = (low - 3) >> 3; row <= ((high + 1) >> 3); row++) {
            BlockState cell = world.getBlockState(cursor.set(x, row, z));
            if (cell.getBlock() instanceof BoxEdgingBlock) {
                int base = row * 8 + cell.get(LAYERS);
                if (base >= low - 2 && base <= high + 2) return false;
            }
            if (row < first || row > last) continue;
            if (cell.isOf(Blocks.VOID_AIR) || passage && !cell.isAir() && !cell.isOf(Blocks.WATER)) return false;
            if (row == last && cell.isAir()) break; // Nothing can be planted on air.
        }
        return true;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        Layout run = survey(state, world, pos);
        int layers = state.get(LAYERS);
        boolean tall = state.get(TALL);
        int profile = BoxEdgingFootprint.stepProfile(run.key, run.below, run.belowShorter);
        int lowerCaps = profile & run.belowShorter & ~run.key;
        int upperCaps = lowerCaps | run.shorter;
        if (profile > 15 || run.bend != HedgeSlope.FLAT) {
            var incline = new Incline(profile, layers, tall, lowerCaps, upperCaps, run.bend);
            return SLOPE_SHAPES.asMap().computeIfAbsent(incline, BoxEdgingBlock::buildIncline);
        }
        if (upperCaps == 0) return (tall ? TALL_SHAPES : SHORT_SHAPES)[layers - 1][profile];
        return STEP_SHAPES.computeIfAbsent(new StepShape(profile, layers, lowerCaps, upperCaps), BoxEdgingBlock::buildStep);
    }

    @Override
    public void appendTooltip(ItemStack stack, BlockView world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable(tooltipKey).formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.botanikos.hedge.diagonal").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.botanikos.hedge.stack").formatted(Formatting.GRAY));
    }

    @Override
    public boolean isSideInvisible(BlockState state, BlockState adjacent, Direction side) {
        if (!adjacent.isOf(this) || !state.get(TALL) || !adjacent.get(TALL)) {
            return false;
        }
        if (side.getAxis().isHorizontal()) {
            return state.get(LAYERS).equals(adjacent.get(LAYERS)) && state.get(CONNECTIONS.get(side))
                && adjacent.get(CONNECTIONS.get(side.getOpposite()));
        }
        int mask = connectionMask(state);
        return state.get(LAYERS).equals(adjacent.get(LAYERS)) && mask == connectionMask(adjacent);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        Direction along = state.get(AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        return transformConnections(state, rotation::rotate).with(AXIS, rotation.rotate(along).getAxis());
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return transformConnections(state, mirror::apply);
    }

    static int connectionMask(BlockState state) {
        return (state.get(Properties.NORTH) ? BoxEdgingFootprint.NORTH : 0)
            | (state.get(Properties.EAST) ? BoxEdgingFootprint.EAST : 0)
            | (state.get(Properties.SOUTH) ? BoxEdgingFootprint.SOUTH : 0)
            | (state.get(Properties.WEST) ? BoxEdgingFootprint.WEST : 0);
    }

    private static BlockState transformConnections(BlockState state, UnaryOperator<Direction> transform) {
        BlockState result = state;
        for (Direction side : Direction.Type.HORIZONTAL) {
            result = result.with(CONNECTIONS.get(transform.apply(side)), state.get(CONNECTIONS.get(side)));
        }
        return result;
    }

    private static VoxelShape[][] buildShapes(boolean tall) {
        VoxelShape[][] shapes = new VoxelShape[8][];
        for (int layers = 1; layers <= shapes.length; layers++) {
            float bottom = PlantingSurface.verticalOffset(layers);
            shapes[layers - 1] = buildShapes(bottom, bottom + (tall ? 1 : 0.5f));
        }
        return shapes;
    }

    private static VoxelShape[] buildShapes(float bottom, float top) {
        VoxelShape[] shapes = new VoxelShape[PROFILE_COUNT];
        for (int i = 0; i < shapes.length; i++) {
            shapes[i] = buildShape(i, bottom, top, 0);
        }
        return shapes;
    }

    private static VoxelShape buildStep(StepShape step) {
        float bottom = PlantingSurface.verticalOffset(step.layers);
        if (step.lowerCaps == step.upperCaps) {
            return buildShape(step.profile, bottom, bottom + 1, step.upperCaps);
        }
        float shortRoof = bottom + 0.5f;
        VoxelShape lower = step.lowerCaps == 0 ? SHORT_SHAPES[step.layers - 1][step.profile]
            : buildShape(step.profile, bottom, shortRoof, step.lowerCaps);
        return VoxelShapes.union(lower, buildShape(step.profile, shortRoof, bottom + 1, step.upperCaps));
    }

    private static VoxelShape buildShape(int profile, float bottom, float top, int roundedPorts) {
        float step = 1.0f / SHAPE_RESOLUTION;
        VoxelShape shape = VoxelShapes.empty();
        for (int z = 0; z < SHAPE_RESOLUTION; z++) {
            int start = -1;
            for (int x = 0; x <= SHAPE_RESOLUTION; x++) {
                boolean inside = BoxEdgingFootprint.contains(profile, false, (x + 0.5f) * step,
                    (z + 0.5f) * step, BoxEdgingFootprint.HALF_WIDTH, roundedPorts);
                if (inside && start == -1) {
                    start = x;
                } else if (!inside && start != -1) {
                    shape = VoxelShapes.union(shape, VoxelShapes.cuboid(start * step, bottom, z * step,
                        x * step, top, (z + 1) * step));
                    start = -1;
                }
            }
        }
        return shape;
    }

    private record StepShape(int profile, int layers, int lowerCaps, int upperCaps) {
    }

    private record Incline(int profile, int layers, boolean tall, int lowerCaps, int upperCaps, HedgeSlope slope) {
    }

    // Quantise only the picking outline. Merge equal spans before combining the rows.
    private static VoxelShape buildIncline(Incline run) {
        float offset = PlantingSurface.verticalOffset(run.layers);
        VoxelShape shape = VoxelShapes.empty();
        // A two-by-one half ends a block from the centre, plus the
        // projection of its half width. Only these wider runs need extra rows.
        int padding = run.profile > 255 ? 10 : run.profile > 15 ? 3 : 0;
        int end = SHAPE_RESOLUTION + padding;
        for (int z = -padding; z < end; z++) {
            float pz = (z + .5f) / SHAPE_RESOLUTION;
            int start = 0, bottom = 0, top = 0;
            for (int x = -padding; x <= end; x++) {
                float px = (x + .5f) / SHAPE_RESOLUTION;
                int low = 0, high = 0;
                if (x < end && BoxEdgingFootprint.contains(run.profile, false, px, pz,
                        BoxEdgingFootprint.HALF_WIDTH, run.lowerCaps)) {
                    boolean full = run.tall && (run.lowerCaps == run.upperCaps
                        || BoxEdgingFootprint.contains(run.profile, false, px, pz, BoxEdgingFootprint.HALF_WIDTH, run.upperCaps));
                    low = Math.round(run.slope.height(px, 0, pz, offset) * 16);
                    high = Math.round(run.slope.height(px, full ? 1 : .5f, pz, offset) * 16);
                }
                if (low != bottom || high != top) {
                    if (top > bottom) {
                        shape = VoxelShapes.combine(shape, createCuboidShape(start, bottom, z, x, top, z + 1),
                            BooleanBiFunction.OR);
                    }
                    start = x;
                    bottom = low;
                    top = high;
                }
            }
        }
        return shape.simplify();
    }
}
