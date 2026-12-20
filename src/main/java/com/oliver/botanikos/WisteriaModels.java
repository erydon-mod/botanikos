package com.oliver.botanikos;

import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

final class WisteriaModels extends ForwardingBakedModel {
    private final Atlas atlas;
    private final List<BakedQuad> inventory;

    static void register() {
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), Botanikos.WISTERIA);
        ColorProviderRegistry.ITEM.register((stack, shade) -> shade * 0x00010101, Botanikos.WISTERIA);
        ModelLoadingPlugin.register(context -> {
            Map<Sprite, Atlas> atlases = new ConcurrentHashMap<>();
            context.modifyModelAfterBake().register((model, bake) -> {
                if (model == null || !(bake.id() instanceof ModelIdentifier id)
                    || !id.getNamespace().equals(Botanikos.WISTERIA_ID.getNamespace())
                    || !id.getPath().equals(Botanikos.WISTERIA_ID.getPath())) {
                    return model;
                }
                Sprite leaves = bake.textureGetter().apply(sprite(WisteriaMesh.LEAVES));
                Atlas atlas = atlases.computeIfAbsent(leaves, leaf -> new Atlas(Map.of(
                    WisteriaMesh.LEAVES, leaf,
                    WisteriaMesh.BARK, bake.textureGetter().apply(sprite(WisteriaMesh.BARK)),
                    WisteriaMesh.SPRAY, bake.textureGetter().apply(sprite(WisteriaMesh.SPRAY)),
                    WisteriaMesh.FLOWERS, bake.textureGetter().apply(sprite(WisteriaMesh.FLOWERS)))));
                return new WisteriaModels(model, atlas, id.getVariant().equals("inventory"));
            });
        });
    }

    private static SpriteIdentifier sprite(String name) {
        return new SpriteIdentifier(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier("botanikos", "block/" + name));
    }

    private WisteriaModels(BakedModel model, Atlas atlas, boolean item) {
        this.wrapped = model;
        this.atlas = atlas;
        inventory = item ? atlas.standalone(true, true) : null;
    }

    @Override
    public boolean isVanillaAdapter() {
        return inventory != null || atlas.renderer == null;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    @Override
    public Sprite getParticleSprite() {
        return atlas.sprites.get(WisteriaMesh.LEAVES);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, Random random) {
        if (face != null) {
            return List.of();
        }
        if (inventory != null) {
            return inventory;
        }
        boolean canopy = state == null || state.get(WisteriaBlock.GROWTH) != WisteriaBlock.Growth.STEM;
        return atlas.fallback.computeIfAbsent(canopy, flowering -> atlas.standalone(flowering, false));
    }

    @Override
    public void emitBlockQuads(BlockRenderView world, BlockState state, BlockPos pos, Supplier<Random> random,
                               RenderContext context) {
        if (isVanillaAdapter()) {
            super.emitBlockQuads(world, state, pos, random, context);
            return;
        }
        WisteriaBlock.Layout layout = WisteriaBlock.survey(state, world, pos);
        int variant = WisteriaMesh.variant(pos.getX(), pos.getY(), pos.getZ());
        atlas.mesh(layout, variant).outputTo(context.getEmitter());
    }

    private record Key(WisteriaBlock.Layout layout, int variant) {}

    // One bounded cache per atlas reload. Keys contain no world, position or block state references.
    static final class Atlas {
        private final Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        private final RenderMaterial material = renderer == null ? null : renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT_MIPPED).ambientOcclusion(TriState.FALSE).find();
        private final Map<String, Sprite> sprites;
        private final Map<Boolean, List<BakedQuad>> fallback = new ConcurrentHashMap<>();
        private final ConcurrentMap<Key, Mesh> meshes =
            CacheBuilder.newBuilder().maximumSize(384).<Key, Mesh>build().asMap();

        Atlas(Map<String, Sprite> sprites) {
            this.sprites = sprites;
        }

        Mesh mesh(WisteriaBlock.Layout layout, int variant) {
            Key key = new Key(layout, variant);
            Mesh existing = meshes.get(key);
            return existing != null ? existing : meshes.computeIfAbsent(key, this::bake);
        }

        private Mesh bake(Key key) {
            MeshBuilder builder = renderer.meshBuilder();
            QuadEmitter emitter = builder.getEmitter();
            emit(key.layout, key.variant, false, quad -> emitter.fromVanilla(quad, material, null).emit());
            return builder.build();
        }

        private List<BakedQuad> standalone(boolean canopy, boolean item) {
            List<BakedQuad> quads = new ArrayList<>();
            emit(new WisteriaBlock.Layout(0, WisteriaMesh.DOWN, canopy), 7, item, quads::add);
            return List.copyOf(quads);
        }

        private void emit(WisteriaBlock.Layout layout, int variant, boolean item, Consumer<BakedQuad> out) {
            for (var face : WisteriaMesh.build(layout.links(), layout.solid(), layout.canopy(), variant)) {
                var normal = face.normal();
                Sprite sprite = sprites.get(face.texture());
                int tint = item ? Math.round((face.a().tone() + face.b().tone() + face.c().tone() + face.d().tone()) * 63.75f) : -1;
                out.accept(TopiaryModels.bakeFace(face.a(), face.b(), face.c(), face.d(), sprite, normal, 0, 0, 0, 1, tint));
                if (face.doubleSided()) {
                    out.accept(TopiaryModels.bakeFace(face.d(), face.c(), face.b(), face.a(), sprite,
                        normal.scale(-1), 0, 0, 0, 1, tint));
                }
            }
        }
    }
}
