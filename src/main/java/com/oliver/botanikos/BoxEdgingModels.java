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
import net.fabricmc.fabric.api.util.TriState;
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
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private BoxEdgingModels() {
    }

    static void register() {
        Block[] blocks = {Botanikos.BOX_EDGING, Botanikos.YEW_HEDGE};
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), blocks);
        ColorProviderRegistry.ITEM.register((stack, shade) -> shade * 0x00010101, blocks);
        Map<String, Style> styles = Map.of(
            Botanikos.BOX_EDGING_ID.getPath(), new Style(Botanikos.BOX_EDGING, TopiaryMesh.Species.BUXUS,
                sprite("topiary_buxus"), sprite("topiary_buxus_sprig"), sprite("box_edging_repeat")),
            Botanikos.YEW_HEDGE_ID.getPath(), new Style(Botanikos.YEW_HEDGE, TopiaryMesh.Species.YEW,
                sprite("topiary_yew"), sprite("topiary_yew_sprig"), sprite("yew_hedge_repeat"))
        );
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

    private static int neighborProfile(BlockState state, Block block) {
        return state.isOf(block) ? profile(state) : BoxEdgingMesh.NO_CONTACT;
    }

    private static final class EdgingModel extends ForwardingBakedModel {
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
            return false;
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
            int key = profile(state);
            emitEdging(world, pos, context, key, tall, state.get(BoxEdgingBlock.LAYERS));
        }

        private void emitEdging(BlockRenderView world, BlockPos pos, RenderContext context, int key,
                               boolean tall, int layers) {
            QuadEmitter emitter = context.getEmitter();
            int phaseIndex = BoxEdgingMesh.phaseIndex(pos.getX(), pos.getY(), pos.getZ());
            RenderContext.QuadTransform phase = meshes.phases[phaseIndex];
            if (!tall) {
                Parts parts = meshes.parts(key, false, layers, 0, 0);
                meshes.emit(parts.body, emitter, phase);
                meshes.emit(parts.roof, emitter, phase);
                if (layers < 8 || !context.isFaceCulled(Direction.DOWN)) {
                    meshes.emit(parts.bottom, emitter, phase);
                }
                AccentMeshes accents = meshes.accents(new AccentKey(key, false, layers, 0, 0, key, null, phaseIndex));
                accents.walls.outputTo(emitter);
                accents.roof.outputTo(emitter);
                return;
            }
            BlockPos.Mutable cursor = new BlockPos.Mutable();
            Block block = meshes.style.block;
            int shorter = shorterNeighbors(world, pos.getX(), pos.getY(), pos.getZ(), key, cursor, block);
            int above = neighborProfile(world.getBlockState(cursor.set(pos, Direction.UP)), block);
            int below = neighborProfile(world.getBlockState(cursor.set(pos, Direction.DOWN)), block);
            int belowShorter = below == BoxEdgingMesh.NO_CONTACT ? 0
                : shorterNeighbors(world, pos.getX(), pos.getY() - 1, pos.getZ(), below, cursor, block);
            int visible = BoxEdgingFootprint.stepProfile(key, below, belowShorter);
            int borrowed = visible & ~key & 15;
            int roundedBase = belowShorter & ~key;
            int roundedTop = roundedBase | shorter;
            BoxEdgingMesh.Profile covering = above == BoxEdgingMesh.NO_CONTACT ? null : new BoxEdgingMesh.Profile(
                BoxEdgingFootprint.stepProfile(above, key, shorter), shorter & ~above);
            Parts parts = meshes.parts(visible, true, layers, roundedBase, roundedTop);
            meshes.emit(parts.body, emitter, phase);
            for (int side = 0; side < SIDES.length; side++) {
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
                if (above != BoxEdgingMesh.NO_CONTACT) {
                    meshes.emit(port.upper, emitter, phase);
                }
            }
            boolean roofVisible = covering != null || !context.isFaceCulled(Direction.UP);
            if (covering != null) {
                meshes.emit(parts.upperWalls, emitter, phase);
                meshes.emitContact(emitter, phase, new Contact(new BoxEdgingMesh.Profile(visible, roundedTop),
                    covering, true, layers));
            } else if (roofVisible) {
                meshes.emit(parts.roof, emitter, phase);
            }
            if (below != BoxEdgingMesh.NO_CONTACT) {
                meshes.emit(parts.lowerWalls, emitter, phase);
                meshes.emitContact(emitter, phase, new Contact(new BoxEdgingMesh.Profile(visible, roundedBase),
                    new BoxEdgingMesh.Profile(below, belowShorter), false, layers));
            } else if (layers < 8 || !context.isFaceCulled(Direction.DOWN)) {
                meshes.emit(parts.bottom, emitter, phase);
            }
            AccentMeshes accents = meshes.accents(new AccentKey(visible, true, layers, roundedBase, roundedTop,
                key, covering, phaseIndex));
            accents.walls.outputTo(emitter);
            if (roofVisible) {
                accents.roof.outputTo(emitter);
            }
        }
    }

    private static int shorterNeighbors(BlockRenderView world, int x, int y, int z, int key, BlockPos.Mutable cursor,
                                        Block block) {
        int shorter = 0;
        for (int side = 0; side < SIDES.length; side++) {
            int bit = 1 << side;
            if ((key & bit) != 0) {
                BlockState adjacent = world.getBlockState(cursor.set(x, y, z).move(SIDES[side]));
                if (adjacent.isOf(block) && !adjacent.get(BoxEdgingBlock.TALL)) {
                    shorter |= bit;
                }
            }
        }
        return shorter;
    }

    private static final class AtlasMeshes {
        private final Style style;
        private final Sprite leaves;
        private final Sprite sprigs;
        private final Sprite canopy;
        private final boolean useSheet;
        private final RenderContext.QuadTransform[] phases;
        private final Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        private final RenderMaterial material = renderer == null ? null : renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT_MIPPED).ambientOcclusion(TriState.FALSE).find();
        private final Map<Integer, Parts> parts = new ConcurrentHashMap<>();
        private final Map<Integer, VanillaFaces> fallback = new ConcurrentHashMap<>();
        private final Map<Contact, Mesh> contact = new ConcurrentHashMap<>();
        private final Cache<AccentKey, AccentMeshes> accents = CacheBuilder.newBuilder().maximumSize(192).build();

        AtlasMeshes(Style style, Sprite leaves, Sprite sprigs, Sprite sheet) {
            this.style = style;
            this.leaves = leaves;
            this.sprigs = sprigs;
            useSheet = sheet.getContents().getId().equals(style.repeat.getTextureId());
            canopy = useSheet ? sheet : leaves;
            phases = phases(canopy);
        }

        Parts parts(int key, boolean tall, int layers, int roundedBase, int roundedTop) {
            int index = ((key * 2 + (tall ? 1 : 0)) * 8 + layers - 1) * 256 + (roundedBase & 15) * 16 + (roundedTop & 15);
            Parts existing = parts.get(index);
            if (existing != null) {
                return existing;
            }
            BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(key, tall, roundedBase, roundedTop);
            Parts baked = new Parts(mesh(geometry.body(), layers, tall), mesh(geometry.roof(), layers, tall),
                mesh(geometry.bottom(), layers, tall), mesh(geometry.upperWalls(), layers, tall),
                mesh(geometry.lowerWalls(), layers, tall), geometry.ports().stream()
                .map(port -> new PortMeshes(mesh(port.raised(), layers, tall), mesh(port.full(), layers, tall),
                    mesh(port.upper(), layers, tall), mesh(port.lower(), layers, tall))).toList());
            Parts shared = parts.size() < 384 ? parts.putIfAbsent(index, baked) : null;
            return shared == null ? baked : shared;
        }

        VanillaFaces fallback(int key, boolean tall, int layers) {
            return fallback.computeIfAbsent((key * 2 + (tall ? 1 : 0)) * 8 + layers - 1, id -> {
                BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(key, tall);
                List<BakedQuad> quads = new ArrayList<>(bake(BoxEdgingMesh.seat(geometry.body(), layers, tall), false));
                quads.addAll(bake(BoxEdgingMesh.seat(geometry.upperWalls(), layers, tall), false));
                quads.addAll(bake(BoxEdgingMesh.seat(geometry.lowerWalls(), layers, tall), false));
                BoxEdgingMesh.Accents accents = BoxEdgingMesh.accents(key, tall, 0, 0, key, null, 0, style.species);
                quads.addAll(bake(BoxEdgingMesh.seat(accents.walls(), layers, tall), false));
                List<BakedQuad> roof = new ArrayList<>(bake(BoxEdgingMesh.seat(geometry.roof(), layers, tall), false));
                roof.addAll(bake(BoxEdgingMesh.seat(accents.roof(), layers, tall), false));
                roof = List.copyOf(roof);
                if (!tall) {
                    quads.addAll(roof);
                    roof = List.of();
                }
                List<List<BakedQuad>> ends = new ArrayList<>(4);
                for (BoxEdgingMesh.Port port : geometry.ports()) {
                    List<BakedQuad> end = new ArrayList<>(bake(BoxEdgingMesh.seat(port.raised(), layers, tall), false));
                    end.addAll(bake(BoxEdgingMesh.seat(port.upper(), layers, tall), false));
                    ends.add(List.copyOf(end));
                }
                List<BakedQuad> bottom = bake(BoxEdgingMesh.seat(geometry.bottom(), layers, tall), false);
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
            AccentMeshes baked = new AccentMeshes(mesh(geometry.walls(), key.layers, key.tall),
                mesh(geometry.roof(), key.layers, key.tall));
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
                Mesh existing = contact.get(join);
                if (existing == null) {
                    Mesh baked = mesh(BoxEdgingMesh.contact(join.owned, join.neighbor, join.top), join.layers, true);
                    if (contact.size() < 512) {
                        existing = contact.putIfAbsent(join, baked);
                    }
                    if (existing == null) {
                        existing = baked;
                    }
                }
                emit(existing, emitter, phase);
            }
        }

        private Mesh mesh(List<BoxEdgingMesh.Face> faces, int layers, boolean tall) {
            MeshBuilder builder = renderer.meshBuilder();
            QuadEmitter emitter = builder.getEmitter();
            for (BoxEdgingMesh.Face face : BoxEdgingMesh.seat(faces, layers, tall)) {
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
            emitter.fromVanilla(TopiaryModels.bakeFace(a, b, c, d, sprite, normal, 0, 0, 0, 1, -1), material, null);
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
                quads.add(TopiaryModels.bakeFace(a, b, c, d, sprite, normal, 0, 0, 0, 1.0f, tint));
                if (face.doubleSided()) {
                    quads.add(TopiaryModels.bakeFace(d, c, b, a, sprite, normal.scale(-1),
                        0, 0, 0, 1.0f, tint));
                }
            }
            return List.copyOf(quads);
        }

        private static TopiaryMesh.Vertex originUv(BoxEdgingMesh.Face face, TopiaryMesh.Vertex vertex) {
            return new TopiaryMesh.Vertex(vertex.position(), BoxEdgingMesh.textureU(face, vertex, 0, 0, 0),
                BoxEdgingMesh.textureV(face, vertex, 0, 0, 0), vertex.tone());
        }
    }

    private record Style(Block block, TopiaryMesh.Species species, SpriteIdentifier leaves, SpriteIdentifier sprigs,
                         SpriteIdentifier repeat) {
    }

    private record Parts(Mesh body, Mesh roof, Mesh bottom, Mesh upperWalls, Mesh lowerWalls, List<PortMeshes> ports) {
    }

    private record PortMeshes(Mesh raised, Mesh full, Mesh upper, Mesh lower) {
    }

    private record AccentMeshes(Mesh walls, Mesh roof) {
    }

    private record AccentKey(int profile, boolean tall, int layers, int roundedBase, int roundedTop, int links,
                             BoxEdgingMesh.Profile covering, int phase) {
    }

    private record VanillaFaces(List<BakedQuad> body, List<BakedQuad> roof, List<BakedQuad> bottom,
                                List<List<BakedQuad>> ends) {
    }

    private record Contact(BoxEdgingMesh.Profile owned, BoxEdgingMesh.Profile neighbor, boolean top, int layers) {
    }
}
