package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class TopiaryBlockItem extends BlockItem {
    private static final int STAGE = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private final TopiaryBlock topiary;

    TopiaryBlockItem(TopiaryBlock topiary, Settings settings) {
        super(topiary, settings);
        this.topiary = topiary;
    }

    @Override
    public ActionResult place(ItemPlacementContext context) {
        NbtCompound stateTag = context.getStack().getSubNbt("BlockStateTag");
        if (stateTag != null && stateTag.contains("part")) {
            return ActionResult.FAIL;
        }
        return super.place(context);
    }

    @Override
    protected boolean place(ItemPlacementContext context, BlockState state) {
        World world = context.getWorld();
        BlockPos origin = topiary.origin(context.getBlockPos(), state);
        PlayerEntity player = context.getPlayer();
        ShapeContext shapeContext = player == null ? ShapeContext.absent() : ShapeContext.of(player);
        int count = topiary.partCount();
        BlockState[] previousStates = new BlockState[count];
        for (int part = 0; part < count; part++) {
            BlockPos pos = topiary.partPosition(origin, part);
            if (!world.isInBuildLimit(pos) || !world.getWorldBorder().contains(pos) || !world.isChunkLoaded(pos)
                || (player != null && !world.canPlayerModifyAt(player, pos))) {
                return false;
            }
            BlockState previous = world.getBlockState(pos);
            if (!previous.isAir() || !world.canPlace(topiary.stateForPart(part), pos, shapeContext)) {
                return false;
            }
            previousStates[part] = previous;
        }
        if (world.isClient) {
            // Predict only the clicked cell. The server supplies the rest of the footprint.
            return super.place(context, state);
        }

        int staged = 0;
        boolean complete = false;
        try {
            for (int part = 0; part < count; part++) {
                BlockPos pos = topiary.partPosition(origin, part);
                if (world.getBlockState(pos) != previousStates[part]) {
                    return false;
                }
                staged = part + 1;
                if (!world.setBlockState(pos, topiary.stateForPart(part), STAGE)) {
                    return false;
                }
            }
            for (int part = 0; part < count; part++) {
                if (world.getBlockState(topiary.partPosition(origin, part)) != topiary.stateForPart(part)) {
                    return false;
                }
            }
            complete = true;
        } finally {
            if (!complete) {
                rollBack(world, origin, previousStates, staged);
            }
        }
        for (int part = 0; part < count; part++) {
            BlockPos pos = topiary.partPosition(origin, part);
            world.updateNeighborsAlways(pos, previousStates[part].getBlock());
            topiary.stateForPart(part).updateNeighbors(world, pos, Block.NOTIFY_LISTENERS);
        }
        return true;
    }

    private void rollBack(World world, BlockPos origin, BlockState[] previousStates, int staged) {
        for (int part = 0; part < staged; part++) {
            BlockPos pos = topiary.partPosition(origin, part);
            BlockState current = world.getBlockState(pos);
            if (current.isAir() || current == topiary.stateForPart(part)) {
                world.setBlockState(pos, previousStates[part], STAGE);
            }
        }
    }
}
