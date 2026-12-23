package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Botanikos implements ModInitializer {
    static final Identifier MOWED_LAWN_ID = new Identifier("botanikos", "mowed_lawn");
    static final Identifier MOWED_LAWN_LAYER_ID = new Identifier("botanikos", "mowed_lawn_layer");
    static final Identifier BOX_EDGING_ID = new Identifier("botanikos", "box_edging");
    static final Identifier YEW_HEDGE_ID = new Identifier("botanikos", "yew_hedge");
    static final Identifier WISTERIA_ID = new Identifier("botanikos", "wisteria_lilac");
    static final Identifier WHITE_WISTERIA_ID = new Identifier("botanikos", "wisteria_white");
    static final Block MOWED_LAWN = new MowedLawnBlock(lawnSettings());
    static final Block MOWED_LAWN_LAYER = new MowedLawnLayerBlock(lawnSettings().nonOpaque());
    static final Block BOX_EDGING = hedge(BOX_EDGING_ID, MapColor.GREEN);
    static final Block YEW_HEDGE = hedge(YEW_HEDGE_ID, MapColor.DARK_GREEN);
    static final Block WISTERIA = wisteria();
    static final Block WHITE_WISTERIA = wisteria();
    private static final EnumMap<OrnamentalGrass, OrnamentalGrassBlock> GRASSES = new EnumMap<>(OrnamentalGrass.class);

    public static OrnamentalGrassBlock grass(OrnamentalGrass species) {
        return GRASSES.get(species);
    }

    public static boolean isLegacyTopiary(Block block) {
        return TopiaryBlock.isLegacyState(block.getDefaultState());
    }

    public static boolean isHedge(Block block) {
        return block instanceof BoxEdgingBlock;
    }

    @Override
    public void onInitialize() {
        LegacyTopiary.register();
        List<Item> gardenItems = new ArrayList<>(List.of(
            registerBlockItem(MOWED_LAWN_ID, MOWED_LAWN),
            registerBlockItem(MOWED_LAWN_LAYER_ID, MOWED_LAWN_LAYER),
            registerPlantedItem(BOX_EDGING_ID, BOX_EDGING),
            registerPlantedItem(YEW_HEDGE_ID, YEW_HEDGE),
            registerTopiary(TopiaryForm.BALL, "buxus", MapColor.GREEN),
            registerTopiary(TopiaryForm.BALL, "yew", MapColor.DARK_GREEN),
            registerTopiary(TopiaryForm.BEEHIVE, "buxus", MapColor.GREEN),
            registerTopiary(TopiaryForm.BEEHIVE, "yew", MapColor.DARK_GREEN),
            registerTopiary(TopiaryForm.CONE, "buxus", MapColor.GREEN),
            registerTopiary(TopiaryForm.CONE, "yew", MapColor.DARK_GREEN),
            registerPlantedItem(WISTERIA_ID, WISTERIA),
            registerPlantedItem(WHITE_WISTERIA_ID, WHITE_WISTERIA)));
        for (OrnamentalGrass species : OrnamentalGrass.values()) {
            var block = new OrnamentalGrassBlock(AbstractBlock.Settings.create().mapColor(MapColor.PALE_GREEN)
                .strength(0.2f).nonOpaque().noCollision().sounds(BlockSoundGroup.GRASS)
                .pistonBehavior(PistonBehavior.BLOCK), species);
            GRASSES.put(species, block);
            gardenItems.add(registerPlantedItem(new Identifier("botanikos", species.path()), block));
        }

        Item emblem = Registry.register(Registries.ITEM, new Identifier("botanikos", "emblem"),
            new Item(new Item.Settings()));
        Registry.register(Registries.ITEM_GROUP, new Identifier("botanikos", "botanikos"),
            FabricItemGroup.builder()
                .icon(() -> new ItemStack(emblem))
                .displayName(Text.translatable("itemGroup.botanikos"))
                .entries((context, entries) -> gardenItems.forEach(entries::add))
                .build());
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> gardenItems.forEach(entries::add));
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

    private static Block hedge(Identifier id, MapColor color) {
        return new BoxEdgingBlock(AbstractBlock.Settings.create().mapColor(color).strength(0.35f)
            .noCollision().nonOpaque().sounds(BlockSoundGroup.AZALEA_LEAVES), "tooltip.botanikos." + id.getPath());
    }

    private static Block wisteria() {
        return new WisteriaBlock(AbstractBlock.Settings.create().mapColor(MapColor.DARK_GREEN)
            .strength(0.35f).nonOpaque().noCollision().dynamicBounds().sounds(BlockSoundGroup.AZALEA_LEAVES));
    }

    private static Item registerPlantedItem(Identifier id, Block block) {
        Registry.register(Registries.BLOCK, id, block);
        return Registry.register(Registries.ITEM, id, new PlantingSurface.PlantedItem(block, new Item.Settings()));
    }

    private static AbstractBlock.Settings topiarySettings(MapColor mapColor) {
        return AbstractBlock.Settings.create().mapColor(mapColor).strength(0.35f)
            .nonOpaque().noCollision().sounds(BlockSoundGroup.AZALEA_LEAVES).pistonBehavior(PistonBehavior.BLOCK);
    }

    private static Item registerTopiary(TopiaryForm form, String species, MapColor color) {
        String name = form.blockPath(species);
        TopiaryBlock block = new TopiaryBlock(topiarySettings(color), form);
        Identifier id = new Identifier("botanikos", name);
        Registry.register(Registries.BLOCK, id, block);
        Item item = Registry.register(Registries.ITEM, id, new TopiaryBlockItem(block, new Item.Settings()));
        if (form == TopiaryForm.BALL) {
            registerLegacyTopiary(name + "_medium", new TopiaryBlock.Medium(topiarySettings(color), block));
            registerLegacyTopiary(name + "_large", new TopiaryBlock.Large(topiarySettings(color), block));
        }
        return item;
    }

    private static void registerLegacyTopiary(String name, TopiaryBlock block) {
        Identifier id = new Identifier("botanikos", name);
        Registry.register(Registries.BLOCK, id, block);
        Registry.register(Registries.ITEM, id, new TopiaryBlockItem.LegacyItem(block, new Item.Settings()));
    }
}
