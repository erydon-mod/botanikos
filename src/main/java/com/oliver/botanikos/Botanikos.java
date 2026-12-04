package com.oliver.botanikos;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

public final class Botanikos implements ModInitializer {
    static final Identifier MOWED_LAWN_ID = new Identifier("botanikos", "mowed_lawn");
    static final Block MOWED_LAWN = new MowedLawnBlock(AbstractBlock.Settings.create()
        .mapColor(MapColor.PALE_GREEN)
        .strength(0.6f)
        .sounds(BlockSoundGroup.GRASS));

    @Override
    public void onInitialize() {
        Registry.register(Registries.BLOCK, MOWED_LAWN_ID, MOWED_LAWN);
        Item lawnItem = Registry.register(Registries.ITEM, MOWED_LAWN_ID, new BlockItem(MOWED_LAWN, new Item.Settings()));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> entries.add(lawnItem));
    }
}
