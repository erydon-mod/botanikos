package com.oliver.botanikos;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.EncodingFormat;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.model.ModelRotation;
import net.minecraft.client.render.model.json.JsonUnbakedModel;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.fluid.FluidState;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;

/** Opt-in CPU comparison. Bake the actual block models, then count their output without drawing it. */
public final class LawnBenchmark implements BlockRenderView {
    private static final int WIDTH = 12; // two repeats of the artwork in each direction
    private static final int AREA = WIDTH * WIDTH;
    private static final int FULL = 9; // distinguish Lawn from an eight-layer Lawn Layer
    private static final int PASSES = 55;
    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private final LawnSurfaceModel[] models = new LawnSurfaceModel[AREA];
    private final BlockState[] terrain = new BlockState[AREA];
    private final BlockPos[] positions = new BlockPos[AREA];
    private final int[] culling = new int[AREA];
    private final Counter counter = new Counter();
    private final Random random = Random.create(42);
    private final Supplier<Random> randoms = () -> random;
    private final String name;
    private int reads;

    public static void main(String[] args) throws IOException {
        RendererAccess.INSTANCE.registerRenderer(IndigoRenderer.INSTANCE);
        var id = new Identifier("botanikos", "benchmark");
        try (var contents = new SpriteContents(id, new SpriteDimensions(64, 64),
                new NativeImage(64, 64, false), AnimationResourceMetadata.EMPTY)) {
            Sprite sprite = new Sprite(id, contents, 1024, 1024, 512, 512) {};
            var models = new LawnSurfaceModel[FACING.length][FULL + 1];
            for (int turn = 0; turn < FACING.length; turn++) {
                Mesh[] meshes = LawnFronds.bake(IndigoRenderer.INSTANCE, sprite, FACING[turn]);
                for (int h = 1; h <= FULL; h++) {
                    String path = "/assets/botanikos/models/block/mowed_lawn" + (h == FULL ? "" : "_layer_" + h) + ".json";
                    try (var reader = new InputStreamReader(LawnBenchmark.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
                        var baked = JsonUnbakedModel.deserialize(reader).bake(null, key -> sprite, ModelRotation.get(0, turn * 90), id);
                        models[turn][h] = new LawnSurfaceModel(baked, FACING[turn], sprite, m -> m, meshes, Math.min(8, h) / 8f);
                    }
                }
            }
            var scenes = new LawnBenchmark[] {
                new LawnBenchmark("Flat full", models, FULL, FULL, 1, false),
                new LawnBenchmark("Flat layer", models, 4, 4, 1, false),
                new LawnBenchmark("Full to 8", models, FULL, 8, 1, false),
                new LawnBenchmark("Full to 7", models, FULL, 7, 1, false),
                new LawnBenchmark("Full to 6", models, FULL, 6, 1, false),
                new LawnBenchmark("7 to 3", models, 7, 3, 1, false),
                new LawnBenchmark("3x3 corners", models, 6, 4, 3, true),
                new LawnBenchmark("6-wide strips", models, FULL, 6, 6, false)
            };
            double[][] times = new double[scenes.length][9];
            for (int pass = -5; pass < times[0].length; pass++) {
                for (int i = 0; i < scenes.length; i++) {
                    double elapsed = scenes[i].run();
                    if (pass >= 0) times[i][pass] = elapsed;
                }
            }
            System.out.println("Median model emission per block. Fixed light and precalculated culling. Excludes GPU and shaders.");
            System.out.println("Scene           ns/block   reads    quads   fronds   checksum");
            for (int i = 0; i < scenes.length; i++) {
                Arrays.sort(times[i]);
                var scene = scenes[i];
                double blocks = AREA * PASSES;
                System.out.printf(Locale.ROOT, "%-15s %8.0f  %6.2f  %7.2f  %7.2f   %08x%n", scene.name,
                    times[i][times[i].length / 2], scene.reads / blocks, scene.counter.quads / blocks,
                    scene.counter.fronds / blocks, scene.counter.checksum);
            }
        }
    }

    private LawnBenchmark(String name, LawnSurfaceModel[][] library, int high, int low, int width, boolean corners) {
        this.name = name;
        for (int i = 0; i < AREA; i++) {
            int x = i % WIDTH, z = i / WIDTH;
            int turn = z / 3;
            int h = ((x / width + (corners ? z / width : 0)) & 1) == 0 ? high : low;
            BlockState state = h == FULL ? Botanikos.MOWED_LAWN.getDefaultState()
                : Botanikos.MOWED_LAWN_LAYER.getDefaultState().with(Properties.LAYERS, h);
            terrain[i] = state.with(Properties.HORIZONTAL_FACING, FACING[turn]);
            positions[i] = new BlockPos(x, 0, z);
            models[i] = library[turn][h];
        }
        for (int i = 0; i < AREA; i++) {
            for (Direction side : Direction.values()) {
                if (!Block.shouldDrawSide(terrain[i], this, positions[i], side, positions[i].offset(side))) {
                    culling[i] |= 1 << side.ordinal();
                }
            }
        }
    }

    private double run() {
        reads = counter.quads = counter.fronds = counter.checksum = 0;
        long start = System.nanoTime();
        for (int pass = 0; pass < PASSES; pass++) {
            for (int i = 0; i < AREA; i++) {
                counter.hidden = culling[i];
                models[i].emitBlockQuads(this, terrain[i], positions[i], randoms, counter);
            }
        }
        return (System.nanoTime() - start) / (double) (AREA * PASSES);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        reads++;
        if (pos.getY() < 0) return Blocks.DIRT.getDefaultState();
        if (pos.getY() > 0) return Blocks.AIR.getDefaultState();
        return terrain[Math.floorMod(pos.getZ(), WIDTH) * WIDTH + Math.floorMod(pos.getX(), WIDTH)];
    }

    public int getHeight() { return 384; }
    public int getBottomY() { return -64; }
    public float getBrightness(Direction side, boolean shaded) { return 1; }
    public int getLightLevel(LightType type, BlockPos pos) { return type == LightType.SKY ? 15 : 0; }
    public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    public int getColor(BlockPos pos, ColorResolver resolver) { throw new UnsupportedOperationException(); }
    public LightingProvider getLightingProvider() { throw new UnsupportedOperationException(); }

    // Indigo copies baked meshes straight into its own emitter type.
    @SuppressWarnings("removal")
    private static final class Counter extends MutableQuadViewImpl implements RenderContext {
        private int hidden, quads, fronds, checksum;
        private QuadTransform transform;

        Counter() {
            data = new int[EncodingFormat.TOTAL_STRIDE];
            clear();
        }

        @Override
        public void emitDirectly() {
            if (transform != null && !transform.transform(this)) return;
            if (isFaceCulled(cullFace())) return;
            quads++;
            if (colorIndex() == 2) fronds++;
            checksum = checksum * 31 + Float.floatToIntBits(y(0)) + Float.floatToIntBits(x(2))
                + Float.floatToIntBits(z(3)) + lightmap(0) + Float.floatToIntBits(u(1)) + Float.floatToIntBits(normalY(0));
        }

        public QuadEmitter getEmitter() { clear(); return this; }
        public boolean isFaceCulled(Direction side) { return side != null && (hidden & (1 << side.ordinal())) != 0; }
        public boolean hasTransform() { return transform != null; }
        public void pushTransform(QuadTransform next) {
            if (hasTransform()) throw new IllegalStateException("Unexpected nested model transform");
            transform = next;
        }
        public void popTransform() { transform = null; }
        public BakedModelConsumer bakedModelConsumer() { throw new UnsupportedOperationException(); }
    }
}
