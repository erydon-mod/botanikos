package com.oliver.botanikos;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

public final class Botanikos implements ModInitializer {
    static final Identifier MOWED_LAWN_ID = new Identifier("botanikos", "mowed_lawn");
    static final Identifier MOWED_LAWN_LAYER_ID = new Identifier("botanikos", "mowed_lawn_layer");
    static final Identifier BOX_EDGING_ID = new Identifier("botanikos", "box_edging");
    static final Block MOWED_LAWN = new MowedLawnBlock(lawnSettings());
    static final Block MOWED_LAWN_LAYER = new MowedLawnLayerBlock(lawnSettings().nonOpaque());
    static final Block BOX_EDGING = new BoxEdgingBlock(AbstractBlock.Settings.create().mapColor(MapColor.GREEN)
        .strength(0.35f).nonOpaque().sounds(BlockSoundGroup.AZALEA_LEAVES));

    @Override
    public void onInitialize() {
        LegacyTopiary.register();
        Item lawnItem = registerBlockItem(MOWED_LAWN_ID, MOWED_LAWN);
        Item layerItem = registerBlockItem(MOWED_LAWN_LAYER_ID, MOWED_LAWN_LAYER);
        Item boxEdgingItem = registerBlockItem(BOX_EDGING_ID, BOX_EDGING);
        List<Item> topiaryItems = List.of(
            registerTopiary("topiary_ball_buxus", new TopiaryBlock(topiarySettings(MapColor.GREEN))),
            registerTopiary("topiary_ball_buxus_medium", new TopiaryBlock.Medium(topiarySettings(MapColor.GREEN))),
            registerTopiary("topiary_ball_buxus_large", new TopiaryBlock.Large(topiarySettings(MapColor.GREEN))),
            registerTopiary("topiary_ball_yew", new TopiaryBlock(topiarySettings(MapColor.DARK_GREEN))),
            registerTopiary("topiary_ball_yew_medium", new TopiaryBlock.Medium(topiarySettings(MapColor.DARK_GREEN))),
            registerTopiary("topiary_ball_yew_large", new TopiaryBlock.Large(topiarySettings(MapColor.DARK_GREEN)))
        );
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> {
            entries.add(lawnItem);
            entries.add(layerItem);
            entries.add(boxEdgingItem);
            topiaryItems.forEach(entries::add);
        });
    }

    private static AbstractBlock.Settings lawnSettings() {
        return AbstractBlock.Settings.create()
            .mapColor(MapColor.PALE_GREEN)
            .strength(0.6f)
            .sounds(BlockSoundGroup.GRASS);
    }

    private static Item registerBlockItem(Identifier id, Block block) {
        Registry.register(Registries.BLOCK, id, block);
        return Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
    }

    private static AbstractBlock.Settings topiarySettings(MapColor mapColor) {
        return AbstractBlock.Settings.create().mapColor(mapColor).strength(0.35f)
            .nonOpaque().noCollision().sounds(BlockSoundGroup.AZALEA_LEAVES).pistonBehavior(PistonBehavior.BLOCK);
    }

    private static Item registerTopiary(String name, TopiaryBlock block) {
        Identifier id = new Identifier("botanikos", name);
        Registry.register(Registries.BLOCK, id, block);
        return Registry.register(Registries.ITEM, id, new TopiaryBlockItem(block, new Item.Settings()));
    }
}
