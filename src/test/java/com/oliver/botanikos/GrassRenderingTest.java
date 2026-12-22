package com.oliver.botanikos;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.util.Identifier;

/** Exercise the actual Indigo bake using separate atlas regions for every grass sheet. */
final class GrassRenderingTest {
    static void verify(OrnamentalGrassMesh data, OrnamentalGrass grass) {
        if (!RendererAccess.INSTANCE.hasRenderer()) {
            RendererAccess.INSTANCE.registerRenderer(IndigoRenderer.INSTANCE);
        }
        var id = new Identifier("botanikos", "grass_test");
        try (var contents = new SpriteContents(id, new SpriteDimensions(64, 64),
                new NativeImage(64, 64, false), AnimationResourceMetadata.EMPTY)) {
            Sprite[] pages = new Sprite[OrnamentalGrassMesh.PAGE_COUNT];
            for (int i = 0; i < pages.length; i++) {
                pages[i] = new Sprite(id, contents, (pages.length + 2) * 64, 256, (i + 1) * 64, 64) {};
            }
            var atlas = new OrnamentalGrassModels.Atlas(data, pages);
            for (int size = 1; size <= 3; size++) {
                for (int variant = 0; variant < OrnamentalGrass.VARIANTS; variant++) {
                    var faces = data.faces(size, variant);
                    var mesh = atlas.mesh(size, variant);
                    check(mesh == atlas.mesh(size, variant), "Grass mesh was rebuilt");
                    int[] count = {0};
                    mesh.forEach(quad -> {
                        int index = count[0]++;
                        var face = faces.get(index / 2);
                        Sprite page = pages[face.page()];
                        check(quad.cullFace() == null && quad.material().blendMode() == BlendMode.CUTOUT,
                            "Grass cards need uncullable cutout quads");
                        for (int i = 0; i < 4; i++) {
                            int corner = index % 2 == 0 ? i : 3 - i;
                            check(quad.x(i) == face.x(corner) && quad.y(i) == face.y(corner) && quad.z(i) == face.z(corner),
                                "Grass card moved or reversed incorrectly");
                            float u = page.getFrameU(corner == 0 || corner == 3 ? face.u0() : face.u1());
                            float v = page.getFrameV(corner < 2 ? face.v1() : face.v0());
                            check(Math.abs(quad.u(i) - u) < 1e-6f && Math.abs(quad.v(i) - v) < 1e-6f,
                                "Wrong grass sprite, crop or orientation");
                        }
                    });
                    check(count[0] == faces.size() * 2, "Missing back faces");
                }

                var state = Botanikos.grass(grass).getDefaultState().with(OrnamentalGrassBlock.SIZE, size);
                var ground = atlas.fallback(state);
                var low = atlas.fallback(state.with(OrnamentalGrassBlock.LAYERS, 1));
                check(ground.size() == data.faces(size, 0).size() * 2 && low.size() == ground.size(),
                    "Grass preview is incomplete");
                for (int i = 0; i < ground.size(); i++) {
                    float y = Float.intBitsToFloat(ground.get(i).getVertexData()[1]);
                    float lowered = Float.intBitsToFloat(low.get(i).getVertexData()[1]);
                    check(lowered == y - 7f / 8, "Grass preview detached from its layer");
                }
            }
        }
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
