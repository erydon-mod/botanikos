package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.Sprite;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import org.joml.Vector4f;

/** Applies Complementary's leaf lighting to quads identified by their stitched sprite. */
public final class ComplementaryFoliageLighting {
    public static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("botanikos.foliageLighting", "true"));
    private static final Identifier BUXUS_CROWN = sprite("topiary_buxus");
    private static final Identifier YEW_CROWN = sprite("topiary_yew");
    public static final List<Identifier> SPRITES = foliageSprites();
    private static final String VERTEX_VARYING = "flat out vec2 midCoord;";
    private static final String FRAGMENT_VARYING = "flat in vec2 midCoord;";
    private static final String VERTEX_MIDPOINT = "midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;";
    private static final String FRAGMENT_LIGHTING = "DoLighting(color, shadowMult, playerPos, viewPos,";
    private static final Pattern LEAF_SHADOW_OVERRIDE = Pattern.compile("if \\(subsurfaceMode == 2\\)(\\s*\\{\\s*"
        + Pattern.quote("bias *= vec3(0.0, 0.0, -0.5);") + "\\s*"
        + Pattern.quote("bias.z += 0.25 * signMidCoordPos.x * NdotE;") + "\\s*\\})");
    // r5.11 passes the normalised view vector before lViewPos. Keep the pack's call verbatim.
    private static final Pattern LIGHTING_CALL = Pattern.compile(Pattern.quote(FRAGMENT_LIGHTING)
        + "\\s*(?:nViewPos,\\s*)?lViewPos, geoNormal, normalM, dither,\\s*"
        + "worldGeoNormal, lmCoordM, noSmoothLighting, noDirectionalShading, noVanillaAO,\\s*"
        + "centerShadowBias, subsurfaceMode, smoothnessG, highlightMult, emission\\);");

    private ComplementaryFoliageLighting() {
    }

    private static List<Identifier> foliageSprites() {
        List<Identifier> sprites = new ArrayList<>(List.of(
            BUXUS_CROWN, sprite("topiary_buxus_sprig"),
            YEW_CROWN, sprite("topiary_yew_sprig"),
            sprite("box_edging_repeat"), sprite("yew_hedge_repeat"),
            sprite("wisteria_leaves"), sprite("wisteria_spray"), sprite("wisteria_flowers"), sprite("wisteria_flowers_white"),
            sprite("mowed_lawn_fronds"), sprite("mowed_lawn_blades"), sprite("mowed_lawn_blades_profile")
        ));
        for (int page = 0; page < OrnamentalGrassMesh.PAGE_COUNT; page++) {
            sprites.add(new Identifier("botanikos", OrnamentalGrassMesh.pagePath(page)));
        }
        return List.copyOf(sprites);
    }

    private static Identifier sprite(String name) {
        return new Identifier("botanikos", "block/" + name);
    }

    public static String uniformName(int index) {
        return "botanikosFoliageSprite" + index;
    }

    public static Vector4f bounds(Identifier id) {
        Sprite sprite = MinecraftClient.getInstance().getSpriteAtlas(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE).apply(id);
        return sprite.getContents().getId().equals(id)
            ? new Vector4f(sprite.getMinU(), sprite.getMinV(), sprite.getMaxU(), sprite.getMaxV())
            : new Vector4f(1.0f, 1.0f, 0.0f, 0.0f);
    }

    public static Sources adaptProgram(String name, String vertex, String fragment) {
        // Older packs use terrain for both passes. Iris prefers the separate cutout program when present.
        if (!ENABLED || !("gbuffers_terrain".equals(name) || "gbuffers_terrain_cutout".equals(name))) {
            return null;
        }
        return adapt(vertex, fragment);
    }

    public static Sources adapt(String vertex, String fragment) {
        if (vertex == null || fragment == null || !hasOne(vertex, VERTEX_VARYING) || !hasOne(vertex, VERTEX_MIDPOINT)
            || !hasOne(fragment, FRAGMENT_VARYING) || !hasOne(fragment, FRAGMENT_LIGHTING)
            || vertex.contains("botanikosFoliage") || fragment.contains("botanikosFoliage")
            || !fragment.contains("int subsurfaceMode = 0;") || !fragment.contains("subsurfaceMode = 2;")
            || !LIGHTING_CALL.matcher(fragment).find()) {
            return null;
        }

        StringBuilder declarations = new StringBuilder("\nflat out int botanikosFoliage;\n");
        for (int index = 0; index < SPRITES.size(); index++) {
            declarations.append("uniform vec4 ").append(uniformName(index)).append(";\n");
        }
        declarations.append("""
            bool botanikosInsideSprite(vec2 point, vec4 bounds) {
                return all(greaterThan(point, bounds.xy)) && all(lessThan(point, bounds.zw));
            }
            """);
        // Complementary shifts the shadow lookup sideways across each leaf cube. On a clipped
        // crown that ramp restarts at every narrow facet, leaving alternating dark and light ribs.
        // Retain the pack's surface-normal bias on the shells, while keeping its leaf lighting.
        var shadow = LEAF_SHADOW_OVERRIDE.matcher(fragment);
        boolean adjustCrowns = shadow.find() && shadow.start() > fragment.indexOf(FRAGMENT_VARYING) && !shadow.find();
        StringJoiner crowns = new StringJoiner(" ||\n        ");
        StringJoiner foliage = new StringJoiner(" ||\n        ");
        for (int index = 0; index < SPRITES.size(); index++) {
            Identifier id = SPRITES.get(index);
            boolean crown = adjustCrowns && (BUXUS_CROWN.equals(id) || YEW_CROWN.equals(id));
            (crown ? crowns : foliage).add("botanikosInsideSprite(midCoord, " + uniformName(index) + ")");
        }
        String select = "\n    botanikosFoliage = " + (adjustCrowns ? "(\n        " + crowns + ") ? 2 : " : "")
            + "int(\n        " + foliage + ");";
        if (adjustCrowns) {
            fragment = shadow.replaceFirst("if (subsurfaceMode == 2 && botanikosFoliage != 2)$1");
        }

        return new Sources(vertex.replace(VERTEX_VARYING, VERTEX_VARYING + declarations)
            .replace(VERTEX_MIDPOINT, VERTEX_MIDPOINT + select),
            fragment.replace(FRAGMENT_VARYING, FRAGMENT_VARYING + "\nflat in int botanikosFoliage;")
                .replace(FRAGMENT_LIGHTING, "if (botanikosFoliage != 0) subsurfaceMode = 2;\n    " + FRAGMENT_LIGHTING));
    }

    private static boolean hasOne(String source, String part) {
        int index = source.indexOf(part);
        return index >= 0 && source.indexOf(part, index + part.length()) < 0;
    }

    public record Sources(String vertex, String fragment) {
    }
}
