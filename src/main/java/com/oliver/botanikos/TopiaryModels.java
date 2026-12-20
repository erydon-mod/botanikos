package com.oliver.botanikos;

import com.google.common.base.Suppliers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.ModelOverrideList;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.registry.Registries;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

final class TopiaryModels {
    private static final String NAMESPACE = "botanikos";
    private static final Map<String, Variant> VARIANTS = variants();
    private static final SpriteIdentifier STEM = sprite("topiary_stem");

    private TopiaryModels() {
    }

    static void register() {
        Block[] blocks = VARIANTS.keySet().stream()
            .map(path -> Registries.BLOCK.get(new Identifier(NAMESPACE, path)))
            .toArray(Block[]::new);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(), blocks);
        ColorProviderRegistry.ITEM.register((stack, shade) -> shade * 0x00010101, blocks);

        ModelLoadingPlugin.register(context -> {
            Map<MeshKey, List<List<TopiaryMesh.Face>>> meshes = new ConcurrentHashMap<>();
            context.modifyModelAfterBake().register((original, bake) -> {
                if (original == null || !(bake.id() instanceof ModelIdentifier id) || !id.getNamespace().equals(NAMESPACE)) {
                    return original;
                }
                Variant variant = VARIANTS.get(id.getPath());
                if (variant == null) {
                    return original;
                }
                boolean inventory = id.getVariant().equals("inventory");
                String state = id.getVariant();
                boolean canonical = variant.legacySize == 0;
                int size = canonical ? (inventory ? 1 : value(state, "size")) : variant.legacySize;
                int layers = canonical && !inventory ? value(state, "layers") : 8;
                int part = canonical || inventory ? -1 : value(state, "part");
                Sprite leaves = bake.textureGetter().apply(variant.leaves);
                Sprite sprigs = bake.textureGetter().apply(variant.sprigs);
                Sprite stem = bake.textureGetter().apply(STEM);
                // Only bake the vertical offsets that are actually rendered.
                Supplier<List<BakedQuad>> quads = Suppliers.memoize(() -> {
                    List<List<TopiaryMesh.Face>> mesh = meshes.computeIfAbsent(new MeshKey(size, variant.species, variant.form),
                        key -> TopiaryMesh.build(key.size, key.species, key.form));
                    return assemble(mesh, size, layers, part, canonical, inventory, leaves, sprigs, stem);
                });
                return new Model(quads, leaves, original.getTransformation(), original.getOverrides(),
                    original.isSideLit());
            });
        });
    }

    private static int value(String variant, String key) {
        int start = variant.indexOf(key + "=") + key.length() + 1;
        int end = variant.indexOf(',', start);
        return Integer.parseInt(variant, start, end < 0 ? variant.length() : end, 10);
    }

    private static List<BakedQuad> assemble(List<List<TopiaryMesh.Face>> mesh, int size, int layers, int part,
                                             boolean canonical, boolean inventory, Sprite leaves, Sprite sprigs, Sprite stem) {
        List<BakedQuad> quads = new ArrayList<>();
        int partCount = mesh.size();
        if (!canonical && !inventory && part < partCount) {
            bakeFaces(quads, mesh.get(part), leaves, sprigs, stem, 0, 0, 0, 1.0f, false);
            return List.copyOf(quads);
        }
        int corner = part - partCount;
        float x = 0;
        float y = 0;
        float z = 0;
        float scale = 1;
        if (inventory) {
            scale = 1.0f / size;
        } else if (canonical) {
            x = TopiaryDimensions.anchorHorizontalOffset(size);
            y = TopiaryDimensions.anchorVerticalOffset(layers);
            z = x;
        } else {
            x = size == 3 ? -1 : -(corner % 2);
            z = size == 3 ? -1 : -(corner / 2);
        }
        for (int cell = 0; cell < partCount; cell++) {
            bakeFaces(quads, mesh.get(cell), leaves, sprigs, stem, cell % size + x,
                cell / (size * size) + y, cell / size % size + z, scale, inventory);
        }
        return List.copyOf(quads);
    }

    private static Map<String, Variant> variants() {
        Map<String, Variant> variants = new HashMap<>();
        for (TopiaryMesh.Species species : TopiaryMesh.Species.values()) {
            String name = species.name().toLowerCase(Locale.ROOT);
            SpriteIdentifier leaves = sprite("topiary_" + name);
            SpriteIdentifier sprigs = sprite("topiary_" + name + "_sprig");
            for (TopiaryForm form : TopiaryForm.values()) {
                String base = form.blockPath(name);
                variants.put(base, new Variant(0, species, form, leaves, sprigs));
                if (form == TopiaryForm.BALL) {
                    variants.put(base + "_medium", new Variant(2, species, form, leaves, sprigs));
                    variants.put(base + "_large", new Variant(3, species, form, leaves, sprigs));
                }
            }
        }
        return Map.copyOf(variants);
    }

    private static SpriteIdentifier sprite(String path) {
        return new SpriteIdentifier(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, new Identifier(NAMESPACE, "block/" + path));
    }

    private static void bakeFaces(List<BakedQuad> quads, List<TopiaryMesh.Face> faces, Sprite leaves, Sprite sprigs, Sprite stem,
                                  float offsetX, float offsetY, float offsetZ, float scale, boolean inventory) {
        for (TopiaryMesh.Face face : faces) {
            TopiaryMesh.Vec normal = face.normal();
            Sprite sprite = face.stem() ? stem : face.sprig() ? sprigs : leaves;
            int tint = inventory ? Math.round((face.a().tone() + face.b().tone() + face.c().tone() + face.d().tone()) * 63.75f) : -1;
            quads.add(bakeFace(face.a(), face.b(), face.c(), face.d(), sprite, normal, offsetX, offsetY, offsetZ, scale, tint));
            if (face.doubleSided()) {
                quads.add(bakeFace(face.d(), face.c(), face.b(), face.a(), sprite, normal.scale(-1),
                    offsetX, offsetY, offsetZ, scale, tint));
            }
        }
    }

    static BakedQuad bakeFace(TopiaryMesh.Vertex a, TopiaryMesh.Vertex b, TopiaryMesh.Vertex c, TopiaryMesh.Vertex d,
                              Sprite sprite, TopiaryMesh.Vec normal, float x, float y, float z, float scale, int tint) {
        int[] data = new int[32];
        int packedNormal = packNormal(normal.x()) | packNormal(normal.y()) << 8 | packNormal(normal.z()) << 16;
        boolean vertexShade = tint < 0;
        bakeVertex(data, 0, a, sprite, packedNormal, x, y, z, scale, vertexShade);
        bakeVertex(data, 8, b, sprite, packedNormal, x, y, z, scale, vertexShade);
        bakeVertex(data, 16, c, sprite, packedNormal, x, y, z, scale, vertexShade);
        bakeVertex(data, 24, d, sprite, packedNormal, x, y, z, scale, vertexShade);
        Direction face = Direction.getFacing(normal.x(), normal.y(), normal.z());
        return new BakedQuad(data, tint, face, sprite, false);
    }

    private static int packNormal(float component) {
        return Math.round(component * 127) & 255;
    }

    private static void bakeVertex(int[] data, int index, TopiaryMesh.Vertex vertex, Sprite sprite, int normal,
                                    float x, float y, float z, float scale, boolean vertexShade) {
        TopiaryMesh.Vec position = vertex.position();
        data[index] = Float.floatToRawIntBits((x + position.x()) * scale);
        data[index + 1] = Float.floatToRawIntBits((y + position.y()) * scale);
        data[index + 2] = Float.floatToRawIntBits((z + position.z()) * scale);
        int shade = vertexShade ? Math.round(vertex.tone() * 255) : 255;
        data[index + 3] = 0xFF000000 | shade * 0x00010101;
        data[index + 4] = Float.floatToRawIntBits(atlasUv(vertex.u(), sprite.getMinU(), sprite.getMaxU()));
        data[index + 5] = Float.floatToRawIntBits(atlasUv(vertex.v(), sprite.getMinV(), sprite.getMaxV()));
        data[index + 7] = normal;
    }

    private static float atlasUv(float fraction, float low, float high) {
        return MathHelper.clamp(MathHelper.lerp(fraction, low, high), Math.nextUp(low), Math.nextDown(high));
    }

    private record Variant(int legacySize, TopiaryMesh.Species species, TopiaryForm form, SpriteIdentifier leaves, SpriteIdentifier sprigs) {
    }

    private record MeshKey(int size, TopiaryMesh.Species species, TopiaryForm form) {
    }

    private record Model(Supplier<List<BakedQuad>> quads, Sprite getParticleSprite, ModelTransformation getTransformation,
                         ModelOverrideList getOverrides, boolean isSideLit) implements BakedModel {
        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, Random random) {
            return side == null ? quads.get() : List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean hasDepth() {
            return true;
        }

        @Override
        public boolean isBuiltin() {
            return false;
        }
    }
}
