package com.oliver.botanikos;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.client.color.world.GrassColors;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

public final class BotanikosClient implements ClientModInitializer {
    private static final SpriteIdentifier LAWN_TOP = new SpriteIdentifier(
        PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier("botanikos", "block/mowed_lawn_top"));

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(Botanikos.MOWED_LAWN, RenderLayer.getCutoutMipped());
        ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> {
            if (tintIndex < 0 || tintIndex > 1) {
                return -1;
            }
            int grassColor = world == null || pos == null ? GrassColors.getDefaultColor() : BiomeColors.getGrassColor(world, pos);
            if (tintIndex == 0) {
                return grassColor;
            }
            Direction facing = state.get(MowedLawnBlock.FACING);
            return shadeGrass(grassColor, facing == Direction.SOUTH || facing == Direction.WEST ? 0.88f : 1.04f);
        }, Botanikos.MOWED_LAWN);
        ColorProviderRegistry.ITEM.register((stack, tintIndex) -> switch (tintIndex) {
            case 0 -> GrassColors.getDefaultColor();
            case 1 -> shadeGrass(GrassColors.getDefaultColor(), 1.04f);
            default -> -1;
        },
            Botanikos.MOWED_LAWN.asItem());

        ModelLoadingPlugin.register(context -> context.modifyModelAfterBake().register((model, bake) -> {
            if (model == null || !(bake.id() instanceof ModelIdentifier id)
                || !id.getNamespace().equals(Botanikos.MOWED_LAWN_ID.getNamespace())
                || !id.getPath().equals(Botanikos.MOWED_LAWN_ID.getPath())) {
                return model;
            }
            Direction facing = switch (id.getVariant()) {
                case "facing=north" -> Direction.NORTH;
                case "facing=east" -> Direction.EAST;
                case "facing=south" -> Direction.SOUTH;
                case "facing=west" -> Direction.WEST;
                default -> null;
            };
            return facing == null ? model : new LawnSurfaceModel(model, facing, bake.textureGetter().apply(LAWN_TOP));
        }));
    }

    private static int shadeGrass(int color, float brightness) {
        int red = MathHelper.clamp(Math.round(((color >> 16) & 255) * brightness), 0, 255);
        int green = MathHelper.clamp(Math.round(((color >> 8) & 255) * brightness), 0, 255);
        int blue = MathHelper.clamp(Math.round((color & 255) * brightness), 0, 255);
        return (red << 16) | (green << 8) | blue;
    }
}
