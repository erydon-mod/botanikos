package com.oliver.botanikos;

import static com.oliver.botanikos.ComplementaryFoliageLighting.adaptProgram;

/** Minimal inputs for the guards on the two supported terrain lighting calls. */
public final class FoliageLightingTest {
    private static final String VERTEX = """
        flat out vec2 midCoord;
        midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;
        """;
    private static final String FRAGMENT = """
        flat in vec2 midCoord;
        int subsurfaceMode = 0;
        if (leaf) subsurfaceMode = 2;
        """;
    private static final String LEGACY = """
        DoLighting(color, shadowMult, playerPos, viewPos, lViewPos, geoNormal, normalM, dither,
                   worldGeoNormal, lmCoordM, noSmoothLighting, noDirectionalShading, noVanillaAO,
                   centerShadowBias, subsurfaceMode, smoothnessG, highlightMult, emission);
        """;
    private static final String CURRENT = LEGACY.replace("viewPos, lViewPos,", "viewPos, nViewPos,\n    lViewPos,");
    private static final String SHADOW = """
        if (subsurfaceMode == 2) {
            bias *= vec3(0.0, 0.0, -0.5);
            bias.z += 0.25 * signMidCoordPos.x * NdotE;
        }
        """;

    public static void main(String[] args) {
        for (int page = 0; page < OrnamentalGrassMesh.PAGE_COUNT; page++) {
            String path = OrnamentalGrassMesh.pagePath(page);
            check(ComplementaryFoliageLighting.SPRITES.stream().anyMatch(sprite -> sprite.getPath().equals(path)),
                "Missing grass lighting for " + path);
        }
        verify("gbuffers_terrain", LEGACY);
        verify("gbuffers_terrain", CURRENT);
        verify("gbuffers_terrain_cutout", CURRENT);
        verifyCrownShadows("gbuffers_terrain", LEGACY);
        verifyCrownShadows("gbuffers_terrain_cutout", CURRENT);

        String name = "gbuffers_terrain_cutout";
        String fragment = FRAGMENT + CURRENT;
        check(adaptProgram("shadow", VERTEX, fragment) == null, "Unrelated pass");
        check(adaptProgram(name, null, fragment) == null, "Missing stage");
        check(adaptProgram(name, VERTEX, fragment + LEGACY) == null, "Ambiguous call");
        check(adaptProgram(name, VERTEX, fragment.replace("nViewPos", "unknown")) == null, "Unknown signature");
        check(adaptProgram(name, VERTEX, fragment.replace("subsurfaceMode = 2;", "")) == null, "Missing leaf mode");
        check(adaptProgram(name, VERTEX.replace("mc_midTexCoord", "unknown"), fragment) == null, "Missing midpoint");
        for (String unknown : new String[]{SHADOW.replace("0.25", "0.125"), SHADOW + SHADOW}) {
            var result = adaptProgram(name, VERTEX, FRAGMENT + unknown + CURRENT);
            check(result != null && result.fragment().contains(unknown), "Unrecognised shadow code changed");
            check(!result.vertex().contains("? 2 :"), "Unexpected crown override");
        }
    }

    private static void verifyCrownShadows(String name, String call) {
        var result = adaptProgram(name, VERTEX, FRAGMENT + SHADOW + call);
        check(result != null, name);
        String vertex = result.vertex();
        int split = vertex.indexOf("? 2 :");
        check(split > 0, "Missing crown classification");
        for (int i = 0; i < ComplementaryFoliageLighting.SPRITES.size(); i++) {
            var sprite = ComplementaryFoliageLighting.SPRITES.get(i);
            String test = "botanikosInsideSprite(midCoord, " + ComplementaryFoliageLighting.uniformName(i) + ")";
            int index = vertex.indexOf(test);
            check(index >= 0 && index == vertex.lastIndexOf(test), "Expected one sprite test for " + sprite);
            boolean crown = switch (sprite.getPath()) {
                case "block/topiary_buxus", "block/topiary_yew" -> true;
                default -> false;
            };
            check((index < split) == crown, "Wrong shadow treatment for " + sprite);
        }
        check(result.fragment().contains(SHADOW.replace("subsurfaceMode == 2", "subsurfaceMode == 2 && botanikosFoliage != 2")),
            "The leaf shadow override should only be skipped on crowns");
        check(result.fragment().endsWith("if (botanikosFoliage != 0) subsurfaceMode = 2;\n    " + call),
            "Crowns must retain leaf lighting");
    }

    private static void verify(String name, String call) {
        var result = adaptProgram(name, VERTEX, FRAGMENT + call);
        check(result != null, name);
        check(result.vertex().contains("flat out int botanikosFoliage;"), "Vertex output");
        for (int i = 0; i < ComplementaryFoliageLighting.SPRITES.size(); i++) {
            String uniform = ComplementaryFoliageLighting.uniformName(i);
            check(result.vertex().contains("uniform vec4 " + uniform + ";")
                && result.vertex().contains("botanikosInsideSprite(midCoord, " + uniform + ")"), uniform);
        }
        check(result.fragment().contains("flat in int botanikosFoliage;"), "Fragment input");
        check(result.fragment().endsWith("if (botanikosFoliage != 0) subsurfaceMode = 2;\n    " + call),
            "Leaf lighting precedes the unmodified call");
        check(adaptProgram(name, result.vertex(), result.fragment()) == null, "Already applied");
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
