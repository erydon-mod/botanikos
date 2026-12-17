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

    public static void main(String[] args) {
        verify("gbuffers_terrain", LEGACY);
        verify("gbuffers_terrain", CURRENT);
        verify("gbuffers_terrain_cutout", CURRENT);

        String name = "gbuffers_terrain_cutout";
        String fragment = FRAGMENT + CURRENT;
        check(adaptProgram("shadow", VERTEX, fragment) == null, "Unrelated pass");
        check(adaptProgram(name, null, fragment) == null, "Missing stage");
        check(adaptProgram(name, VERTEX, fragment + LEGACY) == null, "Ambiguous call");
        check(adaptProgram(name, VERTEX, fragment.replace("nViewPos", "unknown")) == null, "Unknown signature");
        check(adaptProgram(name, VERTEX, fragment.replace("subsurfaceMode = 2;", "")) == null, "Missing leaf mode");
        check(adaptProgram(name, VERTEX.replace("mc_midTexCoord", "unknown"), fragment) == null, "Missing midpoint");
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
