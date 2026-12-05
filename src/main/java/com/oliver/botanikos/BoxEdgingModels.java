package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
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

final class BoxEdgingModels {
    private static final SpriteIdentifier LEAVES = sprite("topiary_buxus");
    private static final SpriteIdentifier SPRIGS = sprite("topiary_buxus_sprig");
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private BoxEdgingModels() {
    }

    static void register() {
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), Botanikos.BOX_EDGING);
        ColorProviderRegistry.ITEM.register((stack, shade) -> shade * 0x00010101, Botanikos.BOX_EDGING);
        ModelLoadingPlugin.register(context -> {
            AtomicReference<AtlasMeshes> atlas = new AtomicReference<>();
            context.modifyModelAfterBake().register((model, bake) -> {
                if (model == null || !(bake.id() instanceof ModelIdentifier id)
                    || !id.getNamespace().equals(Botanikos.BOX_EDGING_ID.getNamespace())
                    || !id.getPath().equals(Botanikos.BOX_EDGING_ID.getPath())) {
                    return model;
                }
                AtlasMeshes meshes = atlas.updateAndGet(existing -> existing == null
                    ? new AtlasMeshes(bake.textureGetter().apply(LEAVES), bake.textureGetter().apply(SPRIGS))
                    : existing);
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

    private static int neighborProfile(BlockState state) {
        return state.isOf(Botanikos.BOX_EDGING) ? profile(state) : BoxEdgingMesh.NO_CONTACT;
    }

    private static final class EdgingModel extends ForwardingBakedModel {
        private final AtlasMeshes meshes;
        private final List<BakedQuad> inventory;

        EdgingModel(BakedModel model, AtlasMeshes meshes, boolean item) {
            wrapped = model;
            this.meshes = meshes;
            inventory = item ? meshes.bake(BoxEdgingMesh.build(0, true, false, 0, -1, -1), true) : null;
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
            BlockState actual = state == null ? Botanikos.BOX_EDGING.getDefaultState() : state;
            VanillaFaces fallback = meshes.fallback(profile(actual), actual.get(BoxEdgingBlock.TALL));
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
            Parts parts = meshes.parts(key, tall);
            QuadEmitter emitter = context.getEmitter();
            parts.body.outputTo(emitter);
            if (tall) {
                BlockPos.Mutable cursor = new BlockPos.Mutable();
                int links = key & 15;
                int above = neighborProfile(world.getBlockState(cursor.set(pos, Direction.UP)));
                int below = neighborProfile(world.getBlockState(cursor.set(pos, Direction.DOWN)));
                for (int side = 0; side < SIDES.length; side++) {
                    if ((links & (1 << side)) != 0) {
                        BlockState adjacent = world.getBlockState(cursor.set(pos, SIDES[side]));
                        if (adjacent.isOf(Botanikos.BOX_EDGING) && !adjacent.get(BoxEdgingBlock.TALL)) {
                            parts.raisedEnds.get(side).outputTo(emitter);
                            if (above != BoxEdgingMesh.NO_CONTACT) {
                                parts.upperEnds.get(side).outputTo(emitter);
                            }
                        }
                    }
                }
                if (above != BoxEdgingMesh.NO_CONTACT) {
                    parts.upperWalls.outputTo(emitter);
                    meshes.emitContact(emitter, key, above, true);
                } else if (!context.isFaceCulled(Direction.UP)) {
                    parts.roof.outputTo(emitter);
                }
                if (below != BoxEdgingMesh.NO_CONTACT) {
                    parts.lowerWalls.outputTo(emitter);
                    meshes.emitContact(emitter, key, below, false);
                } else if (!context.isFaceCulled(Direction.DOWN)) {
                    parts.bottom.outputTo(emitter);
                }
            } else {
                parts.roof.outputTo(emitter);
                if (!context.isFaceCulled(Direction.DOWN)) {
                    parts.bottom.outputTo(emitter);
                }
            }
        }
    }

    private static final class AtlasMeshes {
        private final Sprite leaves;
        private final Sprite sprigs;
        private final Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        private final RenderMaterial material = renderer == null ? null : renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT_MIPPED).ambientOcclusion(TriState.FALSE).find();
        private final Map<Integer, Parts> parts = new ConcurrentHashMap<>();
        private final Map<Integer, VanillaFaces> fallback = new ConcurrentHashMap<>();
        private final Map<Contact, Mesh> contact = new ConcurrentHashMap<>();

        AtlasMeshes(Sprite leaves, Sprite sprigs) {
            this.leaves = leaves;
            this.sprigs = sprigs;
        }

        Parts parts(int key, boolean tall) {
            return parts.computeIfAbsent(key * 2 + (tall ? 1 : 0), id -> {
                BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(id / 2, (id & 1) != 0);
                return new Parts(mesh(geometry.body()), mesh(geometry.roof()), mesh(geometry.bottom()),
                    mesh(geometry.upperWalls()), mesh(geometry.lowerWalls()),
                    geometry.raisedEnds().stream().map(this::mesh).toList(),
                    geometry.upperEnds().stream().map(this::mesh).toList());
            });
        }

        VanillaFaces fallback(int key, boolean tall) {
            return fallback.computeIfAbsent(key * 2 + (tall ? 1 : 0), id -> {
                BoxEdgingMesh.Geometry geometry = BoxEdgingMesh.geometry(id / 2, (id & 1) != 0);
                List<BakedQuad> quads = new ArrayList<>(bake(geometry.body(), false));
                quads.addAll(bake(geometry.upperWalls(), false));
                quads.addAll(bake(geometry.lowerWalls(), false));
                List<BakedQuad> roof = bake(geometry.roof(), false);
                if (!tall) {
                    quads.addAll(roof);
                    roof = List.of();
                }
                List<List<BakedQuad>> ends = new ArrayList<>(4);
                for (int side = 0; side < SIDES.length; side++) {
                    List<BakedQuad> end = new ArrayList<>(bake(geometry.raisedEnds().get(side), false));
                    end.addAll(bake(geometry.upperEnds().get(side), false));
                    ends.add(List.copyOf(end));
                }
                return new VanillaFaces(List.copyOf(quads), roof, bake(geometry.bottom(), false), List.copyOf(ends));
            });
        }

        void emitContact(QuadEmitter emitter, int key, int neighbor, boolean top) {
            if (key != neighbor) {
                contact.computeIfAbsent(new Contact(key, neighbor, top),
                    pair -> mesh(BoxEdgingMesh.contact(pair.key, true, pair.neighbor, pair.top))).outputTo(emitter);
            }
        }

        private Mesh mesh(List<BoxEdgingMesh.Face> faces) {
            MeshBuilder builder = renderer.meshBuilder();
            QuadEmitter emitter = builder.getEmitter();
            for (BakedQuad quad : bake(faces, false)) {
                emitter.fromVanilla(quad, material, null).emit();
            }
            return builder.build();
        }

        private List<BakedQuad> bake(List<BoxEdgingMesh.Face> faces, boolean item) {
            List<BakedQuad> quads = new ArrayList<>(faces.size());
            for (BoxEdgingMesh.Face face : faces) {
                Sprite sprite = face.sprig() ? sprigs : leaves;
                TopiaryMesh.Vec normal = face.normal();
                int tint = item ? Math.round((face.a().tone() + face.b().tone() + face.c().tone() + face.d().tone()) * 63.75f) : -1;
                quads.add(TopiaryModels.bakeFace(face.a(), face.b(), face.c(), face.d(), sprite, normal, 0, 0, 0, 1.0f, tint));
                if (face.doubleSided()) {
                    quads.add(TopiaryModels.bakeFace(face.d(), face.c(), face.b(), face.a(), sprite, normal.scale(-1),
                        0, 0, 0, 1.0f, tint));
                }
            }
            return List.copyOf(quads);
        }
    }

    private record Parts(Mesh body, Mesh roof, Mesh bottom, Mesh upperWalls, Mesh lowerWalls,
                         List<Mesh> raisedEnds, List<Mesh> upperEnds) {
    }

    private record VanillaFaces(List<BakedQuad> body, List<BakedQuad> roof, List<BakedQuad> bottom,
                                List<List<BakedQuad>> ends) {
    }

    private record Contact(int key, int neighbor, boolean top) {
    }
}
