package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

class TopiaryBlock extends Block {
    private static final IntProperty MEDIUM_PART = IntProperty.of("part", 0, 7);
    private static final IntProperty LARGE_PART = IntProperty.of("part", 0, 26);

    private final int size;

    TopiaryBlock(Settings settings) {
        this(settings, 1);
    }

    private TopiaryBlock(Settings settings, int size) {
        super(settings);
        this.size = size;
        setDefaultState(stateForPart(0));
    }

    IntProperty partProperty() {
        return null;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        IntProperty property = partProperty();
        if (property != null) {
            builder.add(property);
        }
    }

    int partCount() {
        return size * size * size;
    }

    BlockState stateForPart(int part) {
        IntProperty property = partProperty();
        BlockState state = getStateManager().getDefaultState();
        return property == null ? state : state.with(property, part);
    }

    BlockPos partPosition(BlockPos origin, int part) {
        return origin.add(localX(part), localY(part), localZ(part));
    }

    BlockPos origin(BlockPos pos, BlockState state) {
        int part = part(state);
        return pos.add(-localX(part), -localY(part), -localZ(part));
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        if (size != 2) {
            return stateForPart(partIndex(size / 2, 0, size / 2));
        }

        Direction facing = context.getHorizontalPlayerFacing();
        BlockPos target = context.getBlockPos();
        Vec3d hit = context.getHitPos();
        // The clicked row stays nearest the player. On the cross-axis use the nearer corner of the hit cell.
        int x = facing.getAxis() == Direction.Axis.X ? (facing == Direction.WEST ? 1 : 0)
            : (hit.x - target.getX() < 0.5 ? 1 : 0);
        int z = facing.getAxis() == Direction.Axis.Z ? (facing == Direction.NORTH ? 1 : 0)
            : (hit.z - target.getZ() < 0.5 ? 1 : 0);
        return stateForPart(partIndex(x, 0, z));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return TopiaryShapes.forPart(size, part(state));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return TopiaryShapes.forPart(size, part(state));
    }

    @Override
    public float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0f;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState replacement, boolean moved) {
        if (!world.isClient && size > 1 && !replacement.isOf(this)) {
            int part = part(state);
            BlockPos origin = origin(pos, state);
            if (part == 0) {
                // Only the removed origin dismantles its peers. Their callbacks see that the origin is gone.
                for (int peer = 1; peer < partCount(); peer++) {
                    BlockPos peerPos = partPosition(origin, peer);
                    if (world.getBlockState(peerPos) == stateForPart(peer)) {
                        world.removeBlock(peerPos, false);
                    }
                }
            } else if (world.getBlockState(origin) == stateForPart(0)) {
                world.removeBlock(origin, false);
            }
        }
        super.onStateReplaced(state, world, pos, replacement, moved);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        int part = part(state);
        int x = localX(part);
        int y = localY(part);
        int z = localZ(part);
        return switch (rotation) {
            case CLOCKWISE_90 -> stateForPart(partIndex(size - 1 - z, y, x));
            case CLOCKWISE_180 -> stateForPart(partIndex(size - 1 - x, y, size - 1 - z));
            case COUNTERCLOCKWISE_90 -> stateForPart(partIndex(z, y, size - 1 - x));
            case NONE -> state;
        };
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        int part = part(state);
        int x = localX(part);
        int y = localY(part);
        int z = localZ(part);
        return switch (mirror) {
            case LEFT_RIGHT -> stateForPart(partIndex(x, y, size - 1 - z));
            case FRONT_BACK -> stateForPart(partIndex(size - 1 - x, y, z));
            case NONE -> state;
        };
    }

    private int part(BlockState state) {
        IntProperty property = partProperty();
        return property == null ? 0 : state.get(property);
    }

    private int partIndex(int x, int y, int z) {
        return x + size * z + size * size * y;
    }

    private int localX(int part) {
        return part % size;
    }

    private int localY(int part) {
        return part / (size * size);
    }

    private int localZ(int part) {
        return part / size % size;
    }

    static final class Medium extends TopiaryBlock {
        Medium(Settings settings) {
            super(settings, 2);
        }

        @Override
        IntProperty partProperty() {
            return MEDIUM_PART;
        }
    }

    static final class Large extends TopiaryBlock {
        Large(Settings settings) {
            super(settings, 3);
        }

        @Override
        IntProperty partProperty() {
            return LARGE_PART;
        }
    }
}
