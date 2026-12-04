package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.entity.ai.pathing.NavigationType;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;

public final class MowedLawnLayerBlock extends MowedLawnBlock implements Waterloggable {
    public static final IntProperty LAYERS = Properties.LAYERS;
    private static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;
    private static final int MAX_LAYERS = 8;
    private static final VoxelShape[] SHAPES = new VoxelShape[MAX_LAYERS];
    // A full Conquest layer leaves clearance beneath its bottom two model pixels.
    private static final VoxelShape FULL_COLLISION = createCuboidShape(0, 2, 0, 16, 16, 16);

    static {
        for (int layer = 0; layer < MAX_LAYERS; layer++) {
            SHAPES[layer] = createCuboidShape(0, 0, 0, 16, (layer + 1) * 2, 16);
        }
    }

    public MowedLawnLayerBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(LAYERS, 1).with(WATERLOGGED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(LAYERS, WATERLOGGED);
    }

    @Override
    public boolean canReplace(BlockState state, ItemPlacementContext context) {
        return context.getStack().isOf(asItem()) && context.getSide() == Direction.UP
            && state.get(LAYERS) < MAX_LAYERS;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        BlockPos pos = context.getBlockPos();
        BlockState existing = context.getWorld().getBlockState(pos);
        if (existing.isOf(this)) {
            int layers = existing.get(LAYERS);
            return layers < MAX_LAYERS ? existing.with(LAYERS, layers + 1) : null;
        }
        return super.getPlacementState(context).with(WATERLOGGED, context.getWorld().getFluidState(pos).isOf(Fluids.WATER));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES[state.get(LAYERS) - 1];
    }

    @Override
    public VoxelShape getCullingShape(BlockState state, BlockView world, BlockPos pos) {
        return SHAPES[state.get(LAYERS) - 1];
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        int layers = state.get(LAYERS);
        return layers == MAX_LAYERS ? FULL_COLLISION : SHAPES[layers - 1];
    }

    @Override
    public VoxelShape getRaycastShape(BlockState state, BlockView world, BlockPos pos) {
        return SHAPES[state.get(LAYERS) - 1];
    }

    @Override
    public boolean hasSidedTransparency(BlockState state) {
        return true;
    }

    @Override
    public boolean canPathfindThrough(BlockState state, BlockView world, BlockPos pos, NavigationType type) {
        return type == NavigationType.LAND && state.get(LAYERS) < 5;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                               WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (state.get(WATERLOGGED)) {
            world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }
}
