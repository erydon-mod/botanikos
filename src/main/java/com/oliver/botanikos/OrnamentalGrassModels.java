package com.oliver.botanikos;

import com.oliver.botanikos.TopiaryMesh.Vec;
import com.oliver.botanikos.TopiaryMesh.Vertex;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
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
import net.minecraft.resource.ResourceManager;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The grass cards share an atlas and one mesh per size and appearance across all planting heights. */
final class OrnamentalGrassModels extends ForwardingBakedModel {
    private static final Logger LOGGER = LoggerFactory.getLogger("Botanikos");
    private final OrnamentalGrass grass;
    private final Atlas atlas;

    static void register() {
        for (var grass : OrnamentalGrass.values()) {
            BlockRenderLayerMap.INSTANCE.putBlock(Botanikos.grass(grass), RenderLayer.getCutout());
        }
        PreparableModelLoadingPlugin.register(
            (resources, executor) -> CompletableFuture.supplyAsync(() -> load(resources), executor),
            (plants, context) -> {
                Map<OrnamentalGrass, Atlas> atlases = new ConcurrentHashMap<>();
                context.modifyModelAfterBake().register((model, bake) -> {
                    if (model == null || !(bake.id() instanceof ModelIdentifier id)
                        || !id.getNamespace().equals("botanikos") || id.getVariant().equals("inventory")) {
                        return model;
                    }
                    Plant plant = plants.get(id.getPath());
                    if (plant == null) {
                        return model;
                    }
                    Atlas atlas = atlases.computeIfAbsent(plant.grass, grass -> {
                        Sprite[] pages = new Sprite[OrnamentalGrassMesh.PAGE_COUNT];
                        for (int i = 0; i < pages.length; i++) {
                            Identifier page = new Identifier("botanikos", OrnamentalGrassMesh.pagePath(i));
                            pages[i] = bake.textureGetter().apply(new SpriteIdentifier(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, page));
                        }
                        return new Atlas(plant.data, pages);
                    });
                    return new OrnamentalGrassModels(model, plant.grass, atlas);
                });
            });
    }

    private record Plant(OrnamentalGrass grass, OrnamentalGrassMesh data) {}

    private static Map<String, Plant> load(ResourceManager resources) {
        Map<String, Plant> plants = new HashMap<>();
        for (var grass : OrnamentalGrass.values()) {
            Identifier id = new Identifier("botanikos", "grass/" + grass.path() + ".bin");
            try (var stream = resources.open(id)) {
                plants.put(grass.path(), new Plant(grass, OrnamentalGrassMesh.read(stream)));
            } catch (IOException e) {
                LOGGER.warn("Using the cross model because {} could not be read", id, e);
            }
        }
        return plants;
    }

    private OrnamentalGrassModels(BakedModel model, OrnamentalGrass grass, Atlas atlas) {
        wrapped = model;
        this.grass = grass;
        this.atlas = atlas;
    }

    @Override
    public boolean isVanillaAdapter() {
        return atlas.renderer == null;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, Random random) {
        if (face != null) {
            return List.of();
        }
        return atlas.fallback(state == null ? Botanikos.grass(grass).getDefaultState() : state);
    }

    @Override
    public void emitBlockQuads(BlockRenderView world, BlockState state, BlockPos pos, Supplier<Random> random,
                               RenderContext context) {
        if (isVanillaAdapter()) {
            super.emitBlockQuads(world, state, pos, random, context);
            return;
        }
        int variant = grass.variant(pos.getX(), pos.getY(), pos.getZ());
        Mesh mesh = atlas.mesh(state.get(OrnamentalGrassBlock.SIZE), variant);
        float dy = OrnamentalGrassBlock.verticalOffset(state);
        if (dy == 0) {
            mesh.outputTo(context.getEmitter());
            return;
        }
        context.pushTransform(quad -> {
            for (int i = 0; i < 4; i++) {
                quad.pos(i, quad.x(i), quad.y(i) + dy, quad.z(i));
            }
            return true;
        });
        try {
            mesh.outputTo(context.getEmitter());
        } finally {
            context.popTransform();
        }
    }

    static final class Atlas {
        private final Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        private final RenderMaterial material = renderer == null ? null : renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT).ambientOcclusion(TriState.FALSE).find();
        private final OrnamentalGrassMesh data;
        private final Sprite[] pages;
        private final Map<Integer, Mesh> meshes = new ConcurrentHashMap<>();
        private final Map<BlockState, List<BakedQuad>> fallback = new ConcurrentHashMap<>();

        Atlas(OrnamentalGrassMesh data, Sprite[] pages) {
            this.data = data;
            this.pages = pages;
        }

        Mesh mesh(int size, int variant) {
            int key = (size - 1) * OrnamentalGrass.VARIANTS + variant;
            Mesh existing = meshes.get(key);
            return existing != null ? existing : meshes.computeIfAbsent(key, unused -> {
                MeshBuilder builder = renderer.meshBuilder();
                QuadEmitter emitter = builder.getEmitter();
                emit(size, variant, 0, quad -> emitter.fromVanilla(quad, material, null).emit());
                return builder.build();
            });
        }

        // Positionless callers such as model previews still see all three planes at the correct height.
        List<BakedQuad> fallback(BlockState state) {
            return fallback.computeIfAbsent(state, block -> {
                List<BakedQuad> quads = new ArrayList<>();
                emit(block.get(OrnamentalGrassBlock.SIZE), 0, OrnamentalGrassBlock.verticalOffset(block), quads::add);
                return List.copyOf(quads);
            });
        }

        private void emit(int size, int variant, float dy, Consumer<BakedQuad> out) {
            for (var face : data.faces(size, variant)) {
                Sprite sprite = pages[face.page()];
                Vertex a = vertex(face, 0, face.u0(), face.v1());
                Vertex b = vertex(face, 1, face.u1(), face.v1());
                Vertex c = vertex(face, 2, face.u1(), face.v0());
                Vertex d = vertex(face, 3, face.u0(), face.v0());
                Vec normal = c.position().minus(a.position()).cross(d.position().minus(b.position())).normalized();
                out.accept(TopiaryModels.bakeFace(a, b, c, d, sprite, normal, 0, dy, 0, 1, -1));
                out.accept(TopiaryModels.bakeFace(d, c, b, a, sprite, normal.scale(-1), 0, dy, 0, 1, -1));
            }
        }

        private static Vertex vertex(OrnamentalGrassMesh.Face face, int corner, float u, float v) {
            return new Vertex(new Vec(face.x(corner), face.y(corner), face.z(corner)), u / 16, v / 16, 1);
        }
    }
}
