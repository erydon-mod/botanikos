package com.oliver.botanikos;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

class TopiaryBlock extends Block {
    static final IntProperty SIZE = IntProperty.of("size", 1, 3);
    static final IntProperty LAYERS = Properties.LAYERS;
    // Earlier saves store a block for every cell. New values describe the single planting block.
    private static final IntProperty MEDIUM_PART = IntProperty.of("part", 0, 11);
    private static final IntProperty LARGE_PART = IntProperty.of("part", 0, 27);

    private final int legacySize;
    private final TopiaryBlock canonical;
    private final TopiaryForm form;

    TopiaryBlock(Settings settings, TopiaryForm form) {
        this(settings, 1, null, form);
    }

    private TopiaryBlock(Settings settings, int legacySize, TopiaryBlock canonical, TopiaryForm form) {
        super(settings);
        this.form = form;
        this.legacySize = legacySize;
        this.canonical = canonical == null ? this : canonical;
        setDefaultState(legacySize == 1 ? getStateManager().getDefaultState().with(SIZE, 1).with(LAYERS, 8)
            : stateForPart(partCount()));
    }

    IntProperty partProperty() {
        return null;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        IntProperty property = partProperty();
        if (property != null) {
            builder.add(property);
        } else {
            builder.add(SIZE, LAYERS);
        }
    }

    int partCount() {
        return legacySize * legacySize * legacySize;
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
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        return pos.getY() + legacySize <= world.getTopY() ? plantedState(world, pos, legacySize) : null;
    }

    private BlockState plantedState(BlockView world, BlockPos pos, int size) {
        return canonical.getDefaultState().with(SIZE, size).with(LAYERS, PlantingSurface.layersUnder(world, pos));
    }

    TopiaryBlock canonicalBlock() {
        return canonical;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
                              BlockHitResult hit) {
        TopiaryBlock held = TopiaryBlockItem.heldPlant(player.getStackInHand(hand).getItem());
        if (this != canonical || held == null || held.canonical != this) {
            return ActionResult.PASS;
        }
        int availableSizes = Math.min(3, world.getTopY() - pos.getY());
        int currentSize = state.get(SIZE);
        BlockState above = world.getBlockState(pos.up(currentSize));
        if (above.getBlock() instanceof TopiaryBlock && above.contains(LAYERS) && above.get(LAYERS).equals(state.get(LAYERS))) {
            return ActionResult.success(world.isClient);
        }
        int nextSize = currentSize % availableSizes + 1;
        if (!world.isClient && player.canModifyAt(world, pos)) {
            world.setBlockState(pos, state.with(SIZE, nextSize), Block.NOTIFY_ALL);
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, BlockView world, List<Text> tooltip, TooltipContext context) {
        if (this == canonical) {
            tooltip.add(Text.translatable("tooltip.botanikos.topiary.resize").formatted(Formatting.GRAY));
            tooltip.add(Text.translatable("tooltip.botanikos.topiary.stack").formatted(Formatting.GRAY));
        }
    }

    @Override
    public ItemStack getPickStack(BlockView world, BlockPos pos, BlockState state) {
        return new ItemStack(canonical);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        if (this == canonical) {
            return TopiaryShapes.planted(form, state.get(SIZE), state.get(LAYERS));
        }
        int part = part(state);
        return part >= partCount() ? TopiaryShapes.whole(legacySize, part - partCount())
            : TopiaryShapes.forPart(legacySize, part);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    static boolean isCrownAnchor(BlockState state) {
        return state.getBlock() instanceof TopiaryBlock plant
            && (plant == plant.canonical || plant.part(state) >= plant.partCount());
    }

    static boolean isLegacyState(BlockState state) {
        return state.getBlock() instanceof TopiaryBlock plant && plant != plant.canonical;
    }

    static boolean isLegacyPart(BlockState state) {
        return state.getBlock() instanceof TopiaryBlock plant && plant != plant.canonical
            && plant.part(state) < plant.partCount();
    }

    @Override
    public float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0f;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState replacement, boolean moved) {
        if (!world.isClient && isLegacyPart(state) && !replacement.isOf(this) && !replacement.isOf(canonical)) {
            int part = part(state);
            BlockPos origin = origin(pos, state);
            if (part == 0) {
                // Only the removed origin dismantles its peers. Their callbacks see that the origin is gone.
                for (int peer = 1; peer < partCount(); peer++) {
                    BlockPos peerPos = partPosition(origin, peer);
                    if (world.isChunkLoaded(peerPos) && world.getBlockState(peerPos) == stateForPart(peer)) {
                        world.removeBlock(peerPos, false);
                    }
                }
            } else if (world.isChunkLoaded(origin) && world.getBlockState(origin) == stateForPart(0)) {
                world.removeBlock(origin, false);
            }
        }
        super.onStateReplaced(state, world, pos, replacement, moved);
    }

    @Override
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        if (world instanceof ServerWorld server && isLegacyState(state)) {
            BlockPos origin = isLegacyPart(state) ? origin(pos, state) : pos;
            if (server.isChunkLoaded(origin)) {
                server.scheduleBlockTick(origin, this, 1);
            }
        }
    }

    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (!isLegacyState(state)) {
            return;
        }
        if (!isLegacyPart(state)) {
            world.setBlockState(pos, plantedState(world, pos, legacySize), Block.NOTIFY_ALL);
            return;
        }
        if (part(state) != 0) {
            return;
        }
        for (int part = 0; part < partCount(); part++) {
            BlockPos peer = partPosition(pos, part);
            if (!world.isChunkLoaded(peer) || world.getBlockState(peer) != stateForPart(part)) {
                return;
            }
        }
        // Change ownership before releasing cells so legacy removal callbacks cannot uproot the new anchor.
        BlockPos anchor = legacySize == 2 ? pos : pos.add(1, 0, 1);
        if (world.setBlockState(anchor, plantedState(world, anchor, legacySize), Block.NOTIFY_ALL)) {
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
        if (this == canonical || (anchor && legacySize == 3)) {
            return state;
        }
        int first = anchor ? partCount() : 0;
        int cell = part(state) - first;
        int x = localX(cell);
        int z = localZ(cell);
        int y = localY(cell);
        if (mirror == BlockMirror.FRONT_BACK) x = legacySize - 1 - x;
        if (mirror == BlockMirror.LEFT_RIGHT) z = legacySize - 1 - z;
        int target = switch (rotation) {
            case CLOCKWISE_90 -> partIndex(legacySize - 1 - z, y, x);
            case CLOCKWISE_180 -> partIndex(legacySize - 1 - x, y, legacySize - 1 - z);
            case COUNTERCLOCKWISE_90 -> partIndex(z, y, legacySize - 1 - x);
            case NONE -> partIndex(x, y, z);
        };
        return stateForPart(first + target);
    }

    private int part(BlockState state) {
        IntProperty property = partProperty();
        return property == null ? 0 : state.get(property);
    }

    private int partIndex(int x, int y, int z) {
        return x + legacySize * z + legacySize * legacySize * y;
    }

    private int localX(int part) {
        return part % legacySize;
    }

    private int localY(int part) {
        return part / (legacySize * legacySize);
    }

    private int localZ(int part) {
        return part / legacySize % legacySize;
    }

    static final class Medium extends TopiaryBlock {
        Medium(Settings settings, TopiaryBlock canonical) {
            super(settings, 2, canonical, TopiaryForm.BALL);
        }

        @Override
        IntProperty partProperty() {
            return MEDIUM_PART;
        }
    }

    static final class Large extends TopiaryBlock {
        Large(Settings settings, TopiaryBlock canonical) {
            super(settings, 3, canonical, TopiaryForm.BALL);
        }

        @Override
        IntProperty partProperty() {
            return LARGE_PART;
        }
    }
}
