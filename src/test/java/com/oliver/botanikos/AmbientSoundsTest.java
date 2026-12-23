package com.oliver.botanikos;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Keep the optional client resources in sync with the registry, including old topiary blocks. */
public final class AmbientSoundsTest {
    public static void main(String[] args) throws IOException {
        var groups = new HashMap<Identifier, String>();
        for (String group : List.of("grass_block", "grass", "leave")) {
            String path = "/assets/ambientsounds/basic/blockgroups/" + group + ".json";
            try (var stream = AmbientSoundsTest.class.getResourceAsStream(path)) {
                if (stream == null) throw new AssertionError("Missing " + path);
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
                for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                    // Unfiltered IDs cover every size, growth mode, direction and layer.
                    Identifier id = new Identifier(entry.getAsString());
                    if (groups.put(id, group) != null) throw new AssertionError("Duplicate AmbientSounds entry " + id);
                }
            }
        }

        int blocks = 0, states = 0;
        for (Identifier id : Registries.BLOCK.getIds()) {
            if (!id.getNamespace().equals("botanikos")) continue;
            Block block = Registries.BLOCK.get(id);
            String expected = expectedGroup(block);
            String actual = groups.remove(id);
            if (!expected.equals(actual)) {
                throw new AssertionError(id + " should be in " + expected + ", found " + actual);
            }
            blocks++;
            states += block.getStateManager().getStates().size();
        }
        if (!groups.isEmpty()) throw new AssertionError("Unknown AmbientSounds entries " + groups);
        System.out.println("AmbientSounds groups cover " + blocks + " Botanikos blocks and " + states + " states.");
    }

    private static String expectedGroup(Block block) {
        if (block instanceof MowedLawnBlock) return "grass_block";
        if (block instanceof OrnamentalGrassBlock) return "grass";
        if (block instanceof BoxEdgingBlock || block instanceof TopiaryBlock || block instanceof WisteriaBlock) {
            return "leave";
        }
        throw new AssertionError("Choose an AmbientSounds group for " + Registries.BLOCK.getId(block));
    }
}
