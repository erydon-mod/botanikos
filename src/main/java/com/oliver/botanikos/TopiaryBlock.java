package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

class TopiaryBlock extends Block {
    // Earlier saves store a block for every cell. New values describe the single planting block.
    private static final IntProperty MEDIUM_PART = IntProperty.of("part", 0, 11);
    private static final IntProperty LARGE_PART = IntProperty.of("part", 0, 27);

    private final int size;

    TopiaryBlock(Settings settings) {
        this(settings, 1);
    }

    private TopiaryBlock(Settings settings, int size) {
        super(settings);
        this.size = size;
        setDefaultState(stateForPart(size == 1 ? 0 : partCount()));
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
        if (context.getBlockPos().getY() + size > context.getWorld().getTopY()) {
            return null;
        }
        if (size != 2) {
            return getDefaultState();
        }

        Direction facing = context.getHorizontalPlayerFacing();
        BlockPos target = context.getBlockPos();
        Vec3d hit = context.getHitPos();
        // The clicked row stays nearest the player. On the cross-axis use the nearer corner of the hit cell.
        int x = facing.getAxis() == Direction.Axis.X ? (facing == Direction.WEST ? 1 : 0)
            : (hit.x - target.getX() < 0.5 ? 1 : 0);
        int z = facing.getAxis() == Direction.Axis.Z ? (facing == Direction.NORTH ? 1 : 0)
            : (hit.z - target.getZ() < 0.5 ? 1 : 0);
        return stateForPart(partCount() + partIndex(x, 0, z));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        if (isCrownAnchor(state)) {
            return TopiaryShapes.whole(size, part(state) - partCount());
        }
        return TopiaryShapes.forPart(size, part(state));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    static boolean isCrownAnchor(BlockState state) {
        return state.getBlock() instanceof TopiaryBlock plant && plant.size > 1
            && plant.part(state) >= plant.partCount();
    }

    static boolean isLegacyPart(BlockState state) {
        return state.getBlock() instanceof TopiaryBlock plant && plant.size > 1
            && plant.part(state) < plant.partCount();
    }

    @Override
    public float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0f;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState replacement, boolean moved) {
        if (!world.isClient && isLegacyPart(state) && !replacement.isOf(this)) {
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
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        if (world instanceof ServerWorld server && isLegacyPart(state)) {
            BlockPos origin = origin(pos, state);
            if (server.isChunkLoaded(origin)) {
                server.scheduleBlockTick(origin, this, 1);
            }
        }
    }

    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (!isLegacyPart(state) || part(state) != 0) {
            return;
        }
        for (int part = 0; part < partCount(); part++) {
            BlockPos peer = partPosition(pos, part);
            if (!world.isChunkLoaded(peer) || world.getBlockState(peer) != stateForPart(part)) {
                return;
            }
        }
        // Change ownership before releasing cells so legacy removal callbacks cannot uproot the new anchor.
        BlockPos anchor = size == 2 ? pos : pos.add(1, 0, 1);
        if (world.setBlockState(anchor, stateForPart(partCount()), Block.NOTIFY_ALL)) {
            for (int part = 0; part < partCount(); part++) {
                BlockPos peer = partPosition(pos, part);
                if (!peer.equals(anchor) && world.getBlockState(peer) == stateForPart(part)) {
                    world.removeBlock(peer, false);
                }
            }
        }
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return transformPart(state, rotation, BlockMirror.NONE);
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return transformPart(state, BlockRotation.NONE, mirror);
    }

    private BlockState transformPart(BlockState state, BlockRotation rotation, BlockMirror mirror) {
        boolean anchor = isCrownAnchor(state);
        if (size == 1 || (anchor && size == 3)) {
            return state;
        }
        int first = anchor ? partCount() : 0;
        int cell = part(state) - first;
        int x = localX(cell);
        int z = localZ(cell);
        int y = localY(cell);
        if (mirror == BlockMirror.FRONT_BACK) x = size - 1 - x;
        if (mirror == BlockMirror.LEFT_RIGHT) z = size - 1 - z;
        int target = switch (rotation) {
            case CLOCKWISE_90 -> partIndex(size - 1 - z, y, x);
            case CLOCKWISE_180 -> partIndex(size - 1 - x, y, size - 1 - z);
            case COUNTERCLOCKWISE_90 -> partIndex(z, y, size - 1 - x);
            case NONE -> partIndex(x, y, z);
        };
        return stateForPart(first + target);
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
