package com.oliver.botanikos;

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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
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
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final VoxelShape[][] SHORT_SHAPES = buildShapes(false);
    private static final VoxelShape[][] TALL_SHAPES = buildShapes(true);
    private static final Map<StepShape, VoxelShape> STEP_SHAPES = new ConcurrentHashMap<>();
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
        BlockState state = getDefaultState().with(AXIS, context.getHorizontalPlayerFacing().getAxis())
            .with(TALL, world.getBlockState(pos.up()).isOf(this) || world.getBlockState(pos.down()).isOf(this))
            .with(LAYERS, PlantingSurface.layersUnder(world, pos));
        return updateConnections(state, world, pos);
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        boolean connects = neighborState.isOf(this);
        if (direction.getAxis().isVertical()) {
            state = state.with(TALL, connects || world.getBlockState(pos.offset(direction.getOpposite())).isOf(this));
            if (direction == Direction.DOWN) {
                int layers = PlantingSurface.layersAt(world, neighborPos, neighborState);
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

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        int nativeProfile = connectionMask(state);
        int layers = state.get(LAYERS) - 1;
        if (!state.get(TALL)) {
            return SHORT_SHAPES[layers][nativeProfile];
        }
        BlockPos belowPos = pos.down();
        BlockState below = outlineNeighbor(world, belowPos);
        int belowMask = below.isOf(this) ? connectionMask(below) : -1;
        int belowShorter = belowMask < 0 ? 0 : shorterNeighbors(world, belowPos, belowMask);
        int profile = BoxEdgingFootprint.stepProfile(nativeProfile, belowMask, belowShorter);
        int lowerCaps = belowShorter & ~nativeProfile;
        int upperCaps = lowerCaps | shorterNeighbors(world, pos, nativeProfile);
        if (upperCaps == 0) {
            return TALL_SHAPES[layers][profile];
        }
        return STEP_SHAPES.computeIfAbsent(new StepShape(profile, layers + 1, lowerCaps, upperCaps), BoxEdgingBlock::buildStep);
    }

    private int shorterNeighbors(BlockView world, BlockPos pos, int mask) {
        int shorter = 0;
        for (int i = 0; i < SIDES.length; i++) {
            int bit = 1 << i;
            if ((mask & bit) != 0) {
                BlockState neighbor = outlineNeighbor(world, pos.offset(SIDES[i]));
                if (neighbor.isOf(this) && !neighbor.get(TALL)) {
                    shorter |= bit;
                }
            }
        }
        return shorter;
    }

    private static BlockState outlineNeighbor(BlockView world, BlockPos pos) {
        if (world instanceof World level) {
            var chunk = level.getChunkManager().getWorldChunk(ChunkSectionPos.getSectionCoord(pos.getX()),
                ChunkSectionPos.getSectionCoord(pos.getZ()));
            // Looking at a saved hedge with stale connections must not load the next chunk.
            return chunk == null ? Blocks.AIR.getDefaultState() : chunk.getBlockState(pos);
        }
        return world.getBlockState(pos);
    }

    @Override
    public void appendTooltip(ItemStack stack, BlockView world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable(tooltipKey).formatted(Formatting.GRAY));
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
        BlockState upper = side == Direction.UP ? adjacent : state;
        return upper.get(LAYERS) == 8 && mask == connectionMask(adjacent);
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
            shapes[layers - 1] = buildShapes(bottom, tall ? 1.0f : bottom + 0.5f);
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
            return buildShape(step.profile, bottom, 1.0f, step.upperCaps);
        }
        float shortRoof = bottom + 0.5f;
        VoxelShape lower = step.lowerCaps == 0 ? SHORT_SHAPES[step.layers - 1][step.profile]
            : buildShape(step.profile, bottom, shortRoof, step.lowerCaps);
        return VoxelShapes.union(lower, buildShape(step.profile, shortRoof, 1.0f, step.upperCaps));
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
}
