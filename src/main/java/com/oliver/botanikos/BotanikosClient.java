package com.oliver.botanikos;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;

public final class BotanikosClient implements ClientModInitializer {
    private static final SpriteIdentifier LAWN_TOP = new SpriteIdentifier(
        PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier("botanikos", "block/mowed_lawn_top"));
    private static final SpriteIdentifier LAWN_FRONDS = new SpriteIdentifier(
        PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier("botanikos", "block/mowed_lawn_fronds"));

    @Override
    public void onInitializeClient() {
        TopiaryModels.register();
        BoxEdgingModels.register();
        WisteriaModels.register();
        OrnamentalGrassModels.register();
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), Botanikos.MOWED_LAWN, Botanikos.MOWED_LAWN_LAYER);
        ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> grassTint(world, pos, tintIndex),
            Botanikos.MOWED_LAWN, Botanikos.MOWED_LAWN_LAYER);
        ColorProviderRegistry.ITEM.register((stack, tintIndex) -> grassTint(null, null, tintIndex),
            Botanikos.MOWED_LAWN.asItem(), Botanikos.MOWED_LAWN_LAYER.asItem());

        ModelLoadingPlugin.register(context -> {
            Renderer renderer = RendererAccess.INSTANCE.getRenderer();
            UnaryOperator<RenderMaterial> frondMaterial = cutoutMaterials(renderer);
            record FrondTileSet(Sprite sprite, Direction facing) {}
            var frondAtlasMeshes = new ConcurrentHashMap<FrondTileSet, Mesh[]>();
            context.modifyModelAfterBake().register((model, bake) -> {
                if (model == null || !(bake.id() instanceof ModelIdentifier id)
                    || !id.getNamespace().equals(Botanikos.MOWED_LAWN_ID.getNamespace())
                    || !(id.getPath().equals(Botanikos.MOWED_LAWN_ID.getPath())
                        || id.getPath().equals(Botanikos.MOWED_LAWN_LAYER_ID.getPath()))) {
                    return model;
                }
                String variant = id.getVariant();
                int separator = variant.indexOf(',');
                Direction facing = switch (separator < 0 ? variant : variant.substring(0, separator)) {
                    case "facing=north" -> Direction.NORTH;
                    case "facing=east" -> Direction.EAST;
                    case "facing=south" -> Direction.SOUTH;
                    case "facing=west" -> Direction.WEST;
                    default -> null;
                };
                if (facing == null) {
                    return model;
                }
                float surfaceY = separator < 0 ? 1.0f : Character.digit(variant.charAt(separator + ",layers=".length()), 10) / 8.0f;
                Mesh[] meshes = null;
                if (renderer != null) {
                    Sprite sprite = bake.textureGetter().apply(LAWN_FRONDS);
                    if (sprite.getContents().getId().equals(LAWN_FRONDS.getTextureId())) {
                        meshes = frondAtlasMeshes.computeIfAbsent(new FrondTileSet(sprite, facing),
                            key -> LawnFronds.bake(renderer, key.sprite(), key.facing()));
                    }
                }
                return new LawnSurfaceModel(model, facing, bake.textureGetter().apply(LAWN_TOP), frondMaterial, meshes, surfaceY);
            });
        });
    }

    private static int grassTint(BlockRenderView world, BlockPos pos, int tintIndex) {
        if (tintIndex < 0 || tintIndex > 2) {
            return -1;
        }
        // The rim, turf and fronds all use the active grass provider, including pack overrides.
        return MinecraftClient.getInstance().getBlockColors().getColor(Blocks.GRASS_BLOCK.getDefaultState(), world, pos, 0);
    }

    private static UnaryOperator<RenderMaterial> cutoutMaterials(Renderer renderer) {
        if (renderer == null) {
            return UnaryOperator.identity();
        }
        var materials = new ConcurrentHashMap<RenderMaterial, RenderMaterial>();
        return material -> materials.computeIfAbsent(material,
            original -> renderer.materialFinder().copyFrom(original).blendMode(BlendMode.CUTOUT).find());
    }

}
