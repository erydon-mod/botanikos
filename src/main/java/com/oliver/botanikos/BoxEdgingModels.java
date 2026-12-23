package com.oliver.botanikos;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
import net.minecraft.block.Block;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

final class BoxEdgingModels {

    private BoxEdgingModels() {
    }

    static void register() {
        Block[] blocks = {Botanikos.BOX_EDGING, Botanikos.YEW_HEDGE};
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), blocks);
        Map<String, Style> styles = Map.of(
            Botanikos.BOX_EDGING_ID.getPath(), new Style(Botanikos.BOX_EDGING, TopiaryMesh.Species.BUXUS,
                sprite("topiary_buxus"), sprite("topiary_buxus_sprig"), sprite("box_edging_repeat")),
            Botanikos.YEW_HEDGE_ID.getPath(), new Style(Botanikos.YEW_HEDGE, TopiaryMesh.Species.YEW,
                sprite("topiary_yew"), sprite("topiary_yew_sprig"), sprite("yew_hedge_repeat"))
        );
        for (Style style : styles.values()) {
            var foliage = BoxEdgingMesh.Foliage.of(style.species);
            ColorProviderRegistry.ITEM.register((stack, shade) -> foliage.rgb(shade), style.block);
        }
        ModelLoadingPlugin.register(context -> {
            Map<Style, AtlasMeshes> atlases = new ConcurrentHashMap<>();
            context.modifyModelAfterBake().register((model, bake) -> {
                if (model == null || !(bake.id() instanceof ModelIdentifier id)
                    || !id.getNamespace().equals(Botanikos.BOX_EDGING_ID.getNamespace())) {
                    return model;
                }
                Style style = styles.get(id.getPath());
                if (style == null) {
                    return model;
                }
                AtlasMeshes meshes = atlases.computeIfAbsent(style, variety -> new AtlasMeshes(variety,
                    bake.textureGetter().apply(variety.leaves), bake.textureGetter().apply(variety.sprigs),
                    bake.textureGetter().apply(variety.repeat)));
                return new EdgingModel(model, meshes, id.getVariant().equals("inventory"));
            });
        });
    }

    private static SpriteIdentifier sprite(String path) {
        return new SpriteIdentifier(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier("botanikos", "block/" + path));
    }

    private static int profile(BlockState state) {
        return BoxEdgingMesh.profileKey(BoxEdgingBlock.connectionMask(state), state.get(BoxEdgingBlock.AXIS) == Direction.Axis.X);
    }

    static final class EdgingModel extends ForwardingBakedModel {
        private final AtlasMeshes meshes;
        private final List<BakedQuad> inventory;

        EdgingModel(BakedModel model, AtlasMeshes meshes, boolean item) {
            wrapped = model;
            this.meshes = meshes;
            inventory = item ? meshes.bake(BoxEdgingMesh.build(0, false, false, 0, -1, -1, 0, 8,
                0, 0, 0, meshes.style.species), true) : null;
        }

        @Override
        public boolean isVanillaAdapter() {
            return inventory != null || meshes.renderer == null;
        }

        @Override
        public boolean useAmbientOcclusion() {
            // Inset walls otherwise get one block-light value across the entire face.
            // Let the renderer interpolate the lightmap, keeping the baked leaf tones.
            return inventory == null;
        }

        @Override
        public Sprite getParticleSprite() {
            return meshes.leaves;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction face, Random random) {
            if (inventory != null) {
                return face == null ? inventory : List.of();
            }
            BlockState actual = state == null ? meshes.style.block.getDefaultState() : state;
            VanillaFaces fallback = meshes.fallback(profile(actual), actual.get(BoxEdgingBlock.TALL),
                actual.get(BoxEdgingBlock.LAYERS));
            if (face == null) {
                return fallback.body;
            }
            return switch (face) {
                case UP -> fallback.roof;
                case DOWN -> fallback.bottom;
                case NORTH -> fallback.ends.get(0);
                case EAST -> fallback.ends.get(1);
                case SOUTH -> fallback.ends.get(2);
                case WEST -> fallback.ends.get(3);
            };
        }

        @Override
        public void emitBlockQuads(BlockRenderView world, BlockState state, BlockPos pos, Supplier<Random> random,
                                   RenderContext context) {
            if (isVanillaAdapter()) {
                super.emitBlockQuads(world, state, pos, random, context);
                return;
            }
            boolean tall = state.get(BoxEdgingBlock.TALL);
            emitEdging(pos, context, BoxEdgingBlock.survey(state, world, pos), tall, state.get(BoxEdgingBlock.LAYERS));
        }

        private void emitEdging(BlockPos pos, RenderContext context, BoxEdgingBlock.Layout run, boolean tall, int layers) {
            int key = run.key();
            HedgeSlope bend = run.bend();
            QuadEmitter emitter = context.getEmitter();
            int phaseIndex = BoxEdgingMesh.phaseIndex(pos.getX(), pos.getY(), pos.getZ());
            RenderContext.QuadTransform phase = meshes.phases[phaseIndex];
            if (!tall) {
                Parts parts = meshes.parts(key, false, layers, 0, 0, bend);
                meshes.emit(parts.body, emitter, phase);
                meshes.emit(parts.roof, emitter, phase);
                // A supporting block covers only the anchor, not the span beyond its edge.
                if (key > 15 || layers < 8 || !context.isFaceCulled(Direction.DOWN)) {
                    meshes.emit(parts.bottom, emitter, phase);
                }
                AccentMeshes accents = meshes.accents(new AccentKey(key, false, layers, 0, 0, key, null, phaseIndex, bend));
                accents.walls.outputTo(emitter);
                accents.roof.outputTo(emitter);
                return;
            }
            int shorter = run.shorter(), above = run.above(), below = run.below(), belowShorter = run.belowShorter();
            int visible = BoxEdgingFootprint.stepProfile(key, below, belowShorter);
            int borrowed = visible & ~key;
            int roundedBase = borrowed & belowShorter;
            int roundedTop = roundedBase | shorter;
            BoxEdgingMesh.Profile covering = above == BoxEdgingMesh.NO_CONTACT ? null : new BoxEdgingMesh.Profile(
                BoxEdgingFootprint.stepProfile(above, key, shorter), shorter & ~above);
            boolean roofVisible = covering != null || visible > 15 || layers < 8
                || bend != HedgeSlope.FLAT || !context.isFaceCulled(Direction.UP);
            Parts parts = meshes.parts(visible, true, layers, roundedBase, roundedTop, bend);
            meshes.emit(parts.body, emitter, phase);
            for (int side = 0; side < parts.ports.size(); side++) {
                int bit = 1 << side;
                PortMeshes port = parts.ports.get(side);
                if ((borrowed & bit) != 0) {
                    meshes.emit(port.full, emitter, phase);
                    meshes.emit(port.lower, emitter, phase);
                } else if ((shorter & bit) != 0) {
                    meshes.emit(port.raised, emitter, phase);
                } else {
                    continue;
                }
                if (above != BoxEdgingMesh.NO_CONTACT || !roofVisible) {
                    meshes.emit(port.upper, emitter, phase);
                }
            }
            if (covering != null || !roofVisible) {
                meshes.emit(parts.upperWalls, emitter, phase);
            } else {
                meshes.emit(parts.roof, emitter, phase);
            }
            if (covering != null) {
                meshes.emitContact(emitter, phase, new Contact(new BoxEdgingMesh.Profile(visible, roundedTop),
                    covering, true, layers, bend));
            }
            if (below != BoxEdgingMesh.NO_CONTACT) {
                meshes.emit(parts.lowerWalls, emitter, phase);
                meshes.emitContact(emitter, phase, new Contact(new BoxEdgingMesh.Profile(visible, roundedBase),
                    new BoxEdgingMesh.Profile(below, belowShorter), false, layers, bend));
            } else if (visible > 15 || layers < 8 || !context.isFaceCulled(Direction.DOWN)) {
                meshes.emit(parts.bottom, emitter, phase);
            }
            AccentMeshes accents = meshes.accents(new AccentKey(visible, true, layers, roundedBase, roundedTop,
                key, covering, phaseIndex, bend));
            accents.walls.outputTo(emitter);
            if (roofVisible) {
                accents.roof.outputTo(emitter);
            }
        }
    }

    static final class AtlasMeshes {
        private final Style style;
        private final BoxEdgingMesh.Foliage foliage;
        private final Sprite leaves;
        private final Sprite sprigs;
        private final Sprite canopy;
        private final boolean useSheet;
        private final RenderContext.QuadTransform[] phases;
        private final Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        private final RenderMaterial material = renderer == null ? null : renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT_MIPPED).find();
        private final Cache<PartKey, Parts> parts = CacheBuilder.newBuilder().maximumSize(384).build();
        private final Map<Integer, VanillaFaces> fallback = new ConcurrentHashMap<>();
        private final Cache<Contact, Mesh> contact = CacheBuilder.newBuilder().maximumSize(512).build();
        private final Cache<AccentKey, AccentMeshes> accents = CacheBuilder.newBuilder().maximumSize(192).build();

        AtlasMeshes(Style style, Sprite leaves, Sprite sprigs, Sprite sheet) {
            this.style = style;
            foliage = BoxEdgingMesh.Foliage.of(style.species);
            this.leaves = leaves;
            this.sprigs = sprigs;
            useSheet = sheet.getContents().getId().equals(style.repeat.getTextureId());
            canopy = useSheet ? sheet : leaves;
            phases = phases(canopy);
        }

        Parts parts(int key, boolean tall, int layers, int roundedBase, int roundedTop, HedgeSlope bend) {
            var index = new PartKey(key, tall, layers, roundedBase, roundedTop, bend);
            Parts existing = parts.getIfPresent(index);
            if (existing != null) {
                return existing;
            }
            BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(key, tall, roundedBase, roundedTop, foliage);
            Parts baked = new Parts(mesh(geometry.body(), layers, bend), mesh(geometry.roof(), layers, bend),
                mesh(geometry.bottom(), layers, bend), mesh(geometry.upperWalls(), layers, bend),
                mesh(geometry.lowerWalls(), layers, bend), geometry.ports().stream()
                .map(port -> new PortMeshes(mesh(port.raised(), layers, bend), mesh(port.full(), layers, bend),
                    mesh(port.upper(), layers, bend), mesh(port.lower(), layers, bend))).toList());
            Parts shared = parts.asMap().putIfAbsent(index, baked);
            return shared == null ? baked : shared;
        }

        VanillaFaces fallback(int key, boolean tall, int layers) {
            return fallback.computeIfAbsent((key * 2 + (tall ? 1 : 0)) * 8 + layers - 1, id -> {
                HedgeSlope bend = HedgeSlope.FLAT;
                BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(key, tall, 0, 0, foliage);
                List<BakedQuad> quads = new ArrayList<>(bake(BoxEdgingMesh.seat(geometry.body(), layers, bend), false));
                quads.addAll(bake(BoxEdgingMesh.seat(geometry.upperWalls(), layers, bend), false));
                quads.addAll(bake(BoxEdgingMesh.seat(geometry.lowerWalls(), layers, bend), false));
                BoxEdgingMesh.Accents accents = BoxEdgingMesh.accents(key, tall, 0, 0, key, null, 0, style.species);
                quads.addAll(bake(BoxEdgingMesh.seat(accents.walls(), layers, bend), false));
                var cap = tall ? BoxEdgingMesh.flatRoof(key) : geometry.roof();
                List<BakedQuad> roof = new ArrayList<>(bake(BoxEdgingMesh.seat(cap, layers, bend), false));
                roof.addAll(bake(BoxEdgingMesh.seat(accents.roof(), layers, bend), false));
                roof = List.copyOf(roof);
                if (!tall) {
                    quads.addAll(roof);
                    roof = List.of();
                }
                List<List<BakedQuad>> ends = new ArrayList<>(4);
                for (BoxEdgingMesh.Port port : geometry.ports()) {
                    List<BakedQuad> end = new ArrayList<>(bake(BoxEdgingMesh.seat(port.raised(), layers, bend), false));
                    end.addAll(bake(BoxEdgingMesh.seat(port.upper(), layers, bend), false));
                    ends.add(List.copyOf(end));
                }
                List<BakedQuad> bottom = bake(BoxEdgingMesh.seat(geometry.bottom(), layers, bend), false);
                if (layers < 8) {
                    quads.addAll(bottom);
                    bottom = List.of();
                }
                return new VanillaFaces(List.copyOf(quads), roof, bottom, List.copyOf(ends));
            });
        }

        AccentMeshes accents(AccentKey key) {
            AccentMeshes existing = accents.getIfPresent(key);
            if (existing != null) {
                return existing;
            }
            BoxEdgingMesh.Accents geometry = BoxEdgingMesh.accents(key.profile, key.tall, key.roundedBase,
                key.roundedTop, key.links, key.covering, key.phase, style.species);
            AccentMeshes baked = new AccentMeshes(mesh(geometry.walls(), key.layers, key.bend),
                mesh(geometry.roof(), key.layers, key.bend));
            AccentMeshes shared = accents.asMap().putIfAbsent(key, baked);
            return shared == null ? baked : shared;
        }

        void emit(Mesh mesh, QuadEmitter emitter, RenderContext.QuadTransform phase) {
            if (!useSheet) {
                mesh.outputTo(emitter);
                return;
            }
            mesh.forEach(quad -> {
                emitter.copyFrom(quad);
                // Outer render adapters, including Continuity, receive atlas coordinates from the first emit.
                phase.transform(emitter);
                emitter.emit();
            });
        }

        void emitContact(QuadEmitter emitter, RenderContext.QuadTransform phase, Contact join) {
            if (!join.owned.equals(join.neighbor)) {
                Mesh existing = contact.getIfPresent(join);
                if (existing == null) {
                    Mesh baked = mesh(BoxEdgingMesh.contact(join.owned, join.neighbor, join.top, foliage), join.layers, join.bend);
                    existing = contact.asMap().putIfAbsent(join, baked);
                    if (existing == null) {
                        existing = baked;
                    }
                }
                emit(existing, emitter, phase);
            }
        }

        private Mesh mesh(List<BoxEdgingMesh.Face> faces, int layers, HedgeSlope bend) {
            MeshBuilder builder = renderer.meshBuilder();
            QuadEmitter emitter = builder.getEmitter();
            for (BoxEdgingMesh.Face face : HedgeUv.split(BoxEdgingMesh.seat(faces, layers, bend))) {
                Sprite sprite = face.sprig() ? sprigs : canopy;
                TopiaryMesh.Vec normal = face.normal();
                meshFace(emitter, sprite, normal, face.projection(), face.a(), face.b(), face.c(), face.d());
                if (face.doubleSided()) {
                    meshFace(emitter, sprite, normal.scale(-1), face.projection(), face.d(), face.c(), face.b(), face.a());
                }
            }
            return builder.build();
        }

        private void meshFace(QuadEmitter emitter, Sprite sprite, TopiaryMesh.Vec normal, int projection,
                              TopiaryMesh.Vertex a, TopiaryMesh.Vertex b, TopiaryMesh.Vertex c, TopiaryMesh.Vertex d) {
            emitter.fromVanilla(hedgeFace(a, b, c, d, sprite, normal, -1), material, null);
            if (useSheet && projection >= 0) {
                emitter.tag(projection + 1).uv(0, a.u(), a.v()).uv(1, b.u(), b.v())
                    .uv(2, c.u(), c.v()).uv(3, d.u(), d.v());
            }
            emitter.emit();
        }

        private static RenderContext.QuadTransform[] phases(Sprite sprite) {
            int cycle = BoxEdgingMesh.REPEAT;
            RenderContext.QuadTransform[] phases = new RenderContext.QuadTransform[cycle * cycle * cycle];
            float[] uEdges = edges(sprite.getMinU(), sprite.getMaxU());
            float[] vEdges = edges(sprite.getMinV(), sprite.getMaxV());
            for (int z = 0; z < cycle; z++) {
                for (int y = 0; y < cycle; y++) {
                    for (int x = 0; x < cycle; x++) {
                        int[] u = new int[BoxEdgingMesh.PROJECTIONS];
                        int[] v = new int[u.length];
                        for (int i = 0; i < u.length; i++) {
                            u[i] = BoxEdgingMesh.tileU(i, x, y, z);
                            v[i] = BoxEdgingMesh.tileV(i, x, y, z);
                        }
                        phases[(z * cycle + y) * cycle + x] = quad -> {
                            int type = quad.tag() - 1;
                            if (type >= 0) {
                                for (int i = 0; i < 4; i++) {
                                    quad.uv(i, MathHelper.lerp(quad.u(i), uEdges[u[type]], uEdges[u[type] + 1]),
                                        MathHelper.lerp(quad.v(i), vEdges[v[type]], vEdges[v[type] + 1]));
                                }
                                quad.tag(0);
                            }
                            return true;
                        };
                    }
                }
            }
            return phases;
        }

        private static float[] edges(float low, float high) {
            float[] values = new float[BoxEdgingMesh.REPEAT + 1];
            for (int i = 1; i < values.length - 1; i++) {
                values[i] = MathHelper.lerp((float) i / BoxEdgingMesh.REPEAT, low, high);
            }
            values[0] = Math.nextUp(low);
            values[values.length - 1] = Math.nextDown(high);
            return values;
        }

        private List<BakedQuad> bake(List<BoxEdgingMesh.Face> faces, boolean item) {
            List<BakedQuad> quads = new ArrayList<>(faces.size());
            for (BoxEdgingMesh.Face face : faces) {
                boolean phased = useSheet && !item && !face.sprig();
                Sprite sprite = face.sprig() ? sprigs : phased ? canopy : leaves;
                TopiaryMesh.Vec normal = face.normal();
                int tint = item ? Math.round((face.a().tone() + face.b().tone() + face.c().tone() + face.d().tone()) * 63.75f) : -1;
                TopiaryMesh.Vertex a = phased ? originUv(face, face.a()) : face.a();
                TopiaryMesh.Vertex b = phased ? originUv(face, face.b()) : face.b();
                TopiaryMesh.Vertex c = phased ? originUv(face, face.c()) : face.c();
                TopiaryMesh.Vertex d = phased ? originUv(face, face.d()) : face.d();
                quads.add(hedgeFace(a, b, c, d, sprite, normal, tint));
                if (face.doubleSided()) {
                    quads.add(hedgeFace(d, c, b, a, sprite, normal.scale(-1), tint));
                }
            }
            return List.copyOf(quads);
        }

        private BakedQuad hedgeFace(TopiaryMesh.Vertex a, TopiaryMesh.Vertex b, TopiaryMesh.Vertex c,
                                    TopiaryMesh.Vertex d, Sprite sprite, TopiaryMesh.Vec normal, int tint) {
            BakedQuad face = TopiaryModels.bakeFace(a, b, c, d, sprite, normal, 0, 0, 0, 1, tint);
            // Items receive the same colour from their tint provider. For blocks, convert the
            // fresh quad's greyscale shades to packed ABGR once, before caching the mesh.
            if (tint < 0) {
                int[] vertices = face.getVertexData();
                for (int i = 3; i < vertices.length; i += 8) {
                    int rgb = foliage.rgb(vertices[i] & 255);
                    vertices[i] = Integer.reverseBytes(rgb << 8 | 255);
                }
            }
            return face;
        }

        private static TopiaryMesh.Vertex originUv(BoxEdgingMesh.Face face, TopiaryMesh.Vertex vertex) {
            return new TopiaryMesh.Vertex(vertex.position(), BoxEdgingMesh.textureU(face, vertex, 0, 0, 0),
                BoxEdgingMesh.textureV(face, vertex, 0, 0, 0), vertex.tone());
        }
    }

    record Style(Block block, TopiaryMesh.Species species, SpriteIdentifier leaves, SpriteIdentifier sprigs,
                 SpriteIdentifier repeat) {
    }

    private record PartKey(int profile, boolean tall, int layers, int roundedBase, int roundedTop, HedgeSlope bend) {
    }

    private record Parts(Mesh body, Mesh roof, Mesh bottom, Mesh upperWalls, Mesh lowerWalls, List<PortMeshes> ports) {
    }

    private record PortMeshes(Mesh raised, Mesh full, Mesh upper, Mesh lower) {
    }

    private record AccentMeshes(Mesh walls, Mesh roof) {
    }

    private record AccentKey(int profile, boolean tall, int layers, int roundedBase, int roundedTop, int links,
                             BoxEdgingMesh.Profile covering, int phase, HedgeSlope bend) {
    }

    private record VanillaFaces(List<BakedQuad> body, List<BakedQuad> roof, List<BakedQuad> bottom,
                                List<List<BakedQuad>> ends) {
    }

    private record Contact(BoxEdgingMesh.Profile owned, BoxEdgingMesh.Profile neighbor, boolean top, int layers, HedgeSlope bend) {
    }
}
