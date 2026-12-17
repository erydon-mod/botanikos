package com.oliver.botanikos;

import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

final class TopiaryBlockItem extends PlantingSurface.PlantedItem {
    TopiaryBlockItem(TopiaryBlock topiary, Settings settings) {
        super(topiary, settings);
    }

    @Override
    public ActionResult place(ItemPlacementContext context) {
        if (context.getSide() != Direction.UP || context.canReplaceExisting()) {
            return super.place(context);
        }
        World world = context.getWorld();
        BlockPos anchor = context.getBlockPos().down();
        BlockState lower = world.getBlockState(anchor);
        if (!(lower.getBlock() instanceof TopiaryBlock topiary) || !lower.contains(TopiaryBlock.SIZE)) {
            return super.place(context);
        }
        TopiaryBlock held = heldPlant(context.getStack().getItem());
        if (held != null && held.canonicalBlock() == topiary && !context.shouldCancelInteraction()) {
            return ActionResult.PASS;
        }
        BlockPos destination = anchor.up(lower.get(TopiaryBlock.SIZE));
        PlayerEntity player = context.getPlayer();
        if (world.isOutOfHeightLimit(destination) || !world.getBlockState(destination).isAir()
            || player != null && !player.canModifyAt(world, destination)
            || !hitsCrownTop(world, anchor, lower, context.getHitPos())) {
            return ActionResult.FAIL;
        }
        return super.place(new StackPlacement(context, destination, lower.get(TopiaryBlock.LAYERS)));
    }

    private static boolean hitsCrownTop(World world, BlockPos anchor, BlockState state, Vec3d hit) {
        int size = state.get(TopiaryBlock.SIZE);
        float bottom = TopiaryDimensions.anchorVerticalOffset(state.get(TopiaryBlock.LAYERS));
        if (hit.y < anchor.getY() + bottom + TopiaryDimensions.crownClearance(size)) {
            return false;
        }
        Vec3d margin = new Vec3d(0.0, 1.0 / 32.0, 0.0);
        BlockHitResult top = state.getOutlineShape(world, anchor).raycast(hit.add(margin), hit.subtract(margin), anchor);
        return top != null && top.getSide() == Direction.UP && hit.squaredDistanceTo(top.getPos()) < 1.0 / 65536.0;
    }

    @Override
    protected BlockState getPlacementState(ItemPlacementContext context) {
        TopiaryBlock plant = heldPlant(context.getStack().getItem());
        BlockState state = (plant == null ? getBlock() : plant).getPlacementState(context);
        if (state == null || !canPlace(context, state)) {
            return null;
        }
        NbtCompound tag = context.getStack().getSubNbt("BlockStateTag");
        if (context instanceof StackPlacement stack) {
            if (tag != null && tag.contains("layers") && TopiaryBlock.LAYERS.parse(tag.get("layers").asString())
                .filter(value -> value != stack.layers).isPresent()) {
                return null;
            }
            state = state.with(TopiaryBlock.LAYERS, stack.layers);
        }
        int size = tag != null && tag.contains("size") ? TopiaryBlock.SIZE.parse(tag.get("size").asString())
            .orElse(state.get(TopiaryBlock.SIZE)) : state.get(TopiaryBlock.SIZE);
        return context.getBlockPos().getY() + size <= context.getWorld().getTopY() ? state : null;
    }

    static TopiaryBlock heldPlant(Item item) {
        if (item instanceof TopiaryBlockItem topiary) {
            return (TopiaryBlock) topiary.getBlock();
        }
        return item instanceof LegacyItem legacy ? legacy.block : null;
    }

    private static final class StackPlacement extends ItemPlacementContext {
        private final int layers;

        StackPlacement(ItemPlacementContext original, BlockPos destination, int layers) {
            super(original.getWorld(), original.getPlayer(), original.getHand(), original.getStack(),
                new BlockHitResult(Vec3d.ofBottomCenter(destination), Direction.UP, destination, false));
            this.layers = layers;
        }
    }

    static final class LegacyItem extends Item {
        private final TopiaryBlock block;

        LegacyItem(TopiaryBlock block, Settings settings) {
            super(settings);
            this.block = block;
        }

        @Override
        public ActionResult useOnBlock(ItemUsageContext context) {
            TopiaryBlockItem canonical = (TopiaryBlockItem) block.canonicalBlock().asItem();
            return canonical.place(new ItemPlacementContext(context));
        }

        @Override
        public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
            block.canonicalBlock().appendTooltip(stack, world, tooltip, context);
        }

        @Override
        public String getTranslationKey() {
            return block.getTranslationKey();
        }
    }
}
