package com.oliver.botanikos;

import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.ActionResult;

final class TopiaryBlockItem extends BlockItem {
    TopiaryBlockItem(TopiaryBlock topiary, Settings settings) {
        super(topiary, settings);
    }

    @Override
    public ActionResult place(ItemPlacementContext context) {
        NbtCompound stateTag = context.getStack().getSubNbt("BlockStateTag");
        if (stateTag != null && stateTag.contains("part")) {
            return ActionResult.FAIL;
        }
        return super.place(context);
    }
}
