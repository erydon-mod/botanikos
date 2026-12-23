package com.oliver.botanikos;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** The precomputed cutouts produced by tools/art/ornamental_grasses.cjs. */
final class OrnamentalGrassMesh {
    static final int PAGE_COUNT = 11;
    static final int PAGE_SIZE = 1024;
    private static final int HEADER = 0x424f4701; // BOG, format 1
    private static final int LAYOUTS = 3 * OrnamentalGrass.VARIANTS;
    private final List<List<Face>> layouts;

    private OrnamentalGrassMesh(List<List<Face>> layouts) {
        this.layouts = List.copyOf(layouts);
    }

    static String pagePath(int page) {
        return "block/ornamental_grass/sheet_" + page;
    }

    List<Face> faces(int size, int variant) {
        return layouts.get((size - 1) * OrnamentalGrass.VARIANTS + variant);
    }

    // Coordinates start at the bottom left of a card. Texture V runs down the page.
    record Face(int page, float u0, float v0, float u1, float v1,
                float ox, float oy, float oz, float rx, float ry, float rz, float ux, float uy, float uz) {
        private static float component(int corner, float origin, float right, float up) {
            return origin + (corner == 1 || corner == 2 ? right : 0) + (corner >= 2 ? up : 0);
        }

        float x(int corner) {
            return component(corner, ox, rx, ux);
        }

        float y(int corner) {
            return component(corner, oy, ry, uy);
        }

        float z(int corner) {
            return component(corner, oz, rz, uz);
        }
    }

    static OrnamentalGrassMesh read(InputStream stream) throws IOException {
        DataInputStream data = new DataInputStream(new BufferedInputStream(stream));
        if (data.readInt() != HEADER) {
            throw new IOException("Unknown ornamental grass mesh format");
        }
        List<List<Face>> layouts = new ArrayList<>(LAYOUTS);
        for (int i = 0; i < LAYOUTS; i++) {
            int count = data.readUnsignedShort();
            if (count == 0 || count > 1024) {
                throw new IOException("Invalid ornamental grass face count " + count);
            }
            List<Face> faces = new ArrayList<>(count);
            for (int j = 0; j < count; j++) {
                int page = data.readUnsignedByte();
                int x0 = data.readUnsignedShort(), y0 = data.readUnsignedShort();
                int x1 = data.readUnsignedShort(), y1 = data.readUnsignedShort();
                if (page >= PAGE_COUNT || x0 >= x1 || y0 >= y1 || x1 > PAGE_SIZE || y1 > PAGE_SIZE) {
                    throw new IOException("Invalid ornamental grass texture region");
                }
                float unit = 16f / PAGE_SIZE;
                Face face = new Face(page, x0 * unit, y0 * unit, x1 * unit, y1 * unit,
                    data.readFloat(), data.readFloat(), data.readFloat(),
                    data.readFloat(), data.readFloat(), data.readFloat(),
                    data.readFloat(), data.readFloat(), data.readFloat());
                for (int corner = 0; corner < 4; corner++) {
                    if (!(Math.abs(face.x(corner) - .5f) < 3 && Math.abs(face.z(corner) - .5f) < 3
                        && face.y(corner) >= 0 && face.y(corner) <= 3.5f)) {
                        throw new IOException("Out of bounds ornamental grass vertex");
                    }
                }
                faces.add(face);
            }
            layouts.add(List.copyOf(faces));
        }
        if (data.read() != -1) {
            throw new IOException("Unexpected trailing grass geometry");
        }
        return new OrnamentalGrassMesh(layouts);
    }
}
