package com.oliver.botanikos;

import net.minecraft.block.BlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.ActionResult;

final class TopiaryBlockItem extends PlantingSurface.PlantedItem {
    TopiaryBlockItem(TopiaryBlock topiary, Settings settings) {
        super(topiary, settings);
    }

    @Override
    protected BlockState getPlacementState(ItemPlacementContext context) {
        TopiaryBlock plant = heldPlant(context.getStack().getItem());
        BlockState state = (plant == null ? getBlock() : plant).getPlacementState(context);
        if (state == null || !canPlace(context, state)) {
            return null;
        }
        NbtCompound tag = context.getStack().getSubNbt("BlockStateTag");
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
        public String getTranslationKey() {
            return block.getTranslationKey();
        }
    }
}
