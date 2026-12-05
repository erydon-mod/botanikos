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
        .strength(0.35f).noCollision().nonOpaque().sounds(BlockSoundGroup.AZALEA_LEAVES));

    public static boolean isLegacyTopiary(Block block) {
        return TopiaryBlock.isLegacyState(block.getDefaultState());
    }

    @Override
    public void onInitialize() {
        LegacyTopiary.register();
        Item lawnItem = registerBlockItem(MOWED_LAWN_ID, MOWED_LAWN);
        Item layerItem = registerBlockItem(MOWED_LAWN_LAYER_ID, MOWED_LAWN_LAYER);
        Registry.register(Registries.BLOCK, BOX_EDGING_ID, BOX_EDGING);
        Item boxEdgingItem = Registry.register(Registries.ITEM, BOX_EDGING_ID,
            new PlantingSurface.PlantedItem(BOX_EDGING, new Item.Settings()));
        List<Item> topiaryItems = List.of(registerTopiary("topiary_ball_buxus", MapColor.GREEN),
            registerTopiary("topiary_ball_yew", MapColor.DARK_GREEN));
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

    private static Item registerTopiary(String name, MapColor color) {
        TopiaryBlock block = new TopiaryBlock(topiarySettings(color));
        Identifier id = new Identifier("botanikos", name);
        Registry.register(Registries.BLOCK, id, block);
        Item item = Registry.register(Registries.ITEM, id, new TopiaryBlockItem(block, new Item.Settings()));
        registerLegacyTopiary(name + "_medium", new TopiaryBlock.Medium(topiarySettings(color), block));
        registerLegacyTopiary(name + "_large", new TopiaryBlock.Large(topiarySettings(color), block));
        return item;
    }

    private static void registerLegacyTopiary(String name, TopiaryBlock block) {
        Identifier id = new Identifier("botanikos", name);
        Registry.register(Registries.BLOCK, id, block);
        Registry.register(Registries.ITEM, id, new TopiaryBlockItem.LegacyItem(block, new Item.Settings()));
    }
}
