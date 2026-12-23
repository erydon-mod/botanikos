package com.oliver.botanikos;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import javax.imageio.ImageIO;

final class OrnamentalGrassMeshTest {
    static void verify() throws IOException {
        BufferedImage[] pages = new BufferedImage[OrnamentalGrassMesh.PAGE_COUNT];
        for (int page = 0; page < pages.length; page++) {
            String file = "textures/" + OrnamentalGrassMesh.pagePath(page) + ".png";
            try (var stream = resource(file)) {
                BufferedImage sheet = pages[page] = ImageIO.read(stream);
                check(sheet.getWidth() == OrnamentalGrassMesh.PAGE_SIZE && sheet.getHeight() == sheet.getWidth(), file);
            }
        }
        for (var grass : OrnamentalGrass.values()) {
            try (var stream = resource("textures/block/ornamental_grass/" + grass.path() + ".png")) {
                var icon = ImageIO.read(stream);
                check(icon != null && icon.getWidth() == 64 && icon.getHeight() == 64, "Wrong inventory icon for " + grass);
            }
            try (var stream = resource("grass/" + grass.path() + ".bin")) {
                var data = OrnamentalGrassMesh.read(stream);
                int previousCoverage = 0;
                for (int size = 1; size <= 3; size++) {
                    var layouts = new HashSet<>();
                    int coverage = 0;
                    for (int variant = 0; variant < OrnamentalGrass.VARIANTS; variant++) {
                        var faces = data.faces(size, variant);
                        check(layouts.add(faces), "Duplicate layout for " + grass);
                        float high = 0, low = Float.MAX_VALUE;
                        double radius = 0;
                        for (var face : faces) {
                            for (int i = 0; i < 4; i++) {
                                high = Math.max(high, face.y(i));
                                low = Math.min(low, face.y(i));
                                radius = Math.max(radius, Math.hypot(face.x(i) - .5, face.z(i) - .5));
                            }
                            coverage += occupied(pages[face.page()], face);
                        }
                        check(low == 0 && Math.abs(high - grass.height(size)) < 1e-5, "Height mismatch for " + grass);
                        check(Math.abs(2 * radius - grass.width(size)) < .22, "Width mismatch for " + grass);
                    }
                    check(coverage > previousCoverage, "Larger plants should have more foliage for " + grass);
                    previousCoverage = coverage;
                }
                GrassRenderingTest.verify(data, grass);
            }
        }
    }

    private static int occupied(BufferedImage sheet, OrnamentalGrassMesh.Face face) {
        int scale = sheet.getWidth() / 16;
        int visible = 0;
        for (int y = (int) (face.v0() * scale); y < face.v1() * scale; y++) {
            for (int x = (int) (face.u0() * scale); x < face.u1() * scale; x++) {
                int alpha = sheet.getRGB(x, y) >>> 24;
                check(alpha == 0 || alpha == 255, "Grass alpha must be a cutout");
                if (alpha > 0) visible++;
            }
        }
        check(visible > 0, "Invisible card in grass mesh");
        return visible;
    }

    private static InputStream resource(String file) throws IOException {
        var stream = OrnamentalGrassMeshTest.class.getResourceAsStream("/assets/botanikos/" + file);
        if (stream == null) throw new IOException("Missing " + file);
        return stream;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
