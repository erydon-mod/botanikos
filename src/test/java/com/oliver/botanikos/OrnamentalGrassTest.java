package com.oliver.botanikos;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.render.block.BlockModels;
import net.minecraft.client.render.model.json.ModelVariantMap;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

public final class OrnamentalGrassTest {
    public static void main(String[] args) throws Exception {
        for (OrnamentalGrass grass : OrnamentalGrass.values()) {
            checkDimensions(grass);
            checkVariation(grass);
            checkModels(grass);
        }
        OrnamentalGrassMeshTest.verify();
    }

    private static void checkDimensions(OrnamentalGrass grass) {
        for (int size = 1; size <= 3; size++) {
            check(grass.height(size) * 64 == 32 + size * 64, "Wrong 64x height for " + grass);
            float ratio = grass.width(size) / grass.height(size);
            check(ratio > 0 && Math.abs(ratio - grass.width(2) / 2.5f) < 1e-6, "Width changed proportion for " + grass);
        }
    }

    private static void checkVariation(OrnamentalGrass grass) {
        // A reference row from Synapheia's staggered_random selection with three models per pool.
        int[] row = {4, 0, 4, 1, 4, 1, 3, 2, 3, 0, 5, 1, 5, 0, 5, 1};
        for (int i = 0; i < row.length; i++) {
            check(grass.variant(i - 8, 66, -17) == row[i], "Changed Synapheia pattern for " + grass);
        }
        for (int x = -32; x <= 32; x++) {
            for (int z = -32; z <= 32; z++) {
                int v = grass.variant(x, -1, z);
                check(v >= 0 && v < 6 && v == grass.variant(x, -1, z), "Unstable grass variant");
                check(v != grass.variant(x + 1, -1, z) && v != grass.variant(x, 0, z)
                    && v != grass.variant(x, -1, z + 1), "Adjacent grass variants repeated");
            }
        }
    }

    private static void checkModels(OrnamentalGrass grass) throws IOException {
        var block = Botanikos.grass(grass);
        Identifier id = new Identifier("botanikos", grass.path());
        check(Registries.BLOCK.get(id) == block && Registries.ITEM.get(id) == block.asItem(), "Missing " + id);
        check(block.getDefaultState().get(OrnamentalGrassBlock.SIZE) == 2, "Expected a medium " + id);
        var context = new ModelVariantMap.DeserializationContext();
        context.setStateFactory(block.getStateManager());
        String path = "/assets/botanikos/blockstates/" + grass.path() + ".json";
        try (var stream = OrnamentalGrassTest.class.getResourceAsStream(path)) {
            check(stream != null, "Missing " + path);
            var models = ModelVariantMap.fromJson(context, new InputStreamReader(stream, StandardCharsets.UTF_8));
            // Distinct single-model weights keep Minecraft from skipping redraws on size or layer changes.
            check(models.getAllModels().size() == 24, "Merged size or layer states for " + id);
            var fallback = new Identifier("botanikos", "block/" + grass.path());
            for (var state : block.getStateManager().getStates()) {
                var model = models.getVariant(BlockModels.getModelId(state).getVariant());
                check(model != null && model.getVariants().size() == 1
                    && model.getVariants().get(0).getLocation().equals(fallback), "Wrong model for " + state);
            }
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
