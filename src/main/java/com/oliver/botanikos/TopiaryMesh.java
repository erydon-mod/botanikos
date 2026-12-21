package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/** Builds the shared foliage shells once per size, clipped to their owning cells. */
final class TopiaryMesh {
    private static final float GOLDEN_ANGLE = (float) (Math.PI * (3.0 - Math.sqrt(5.0)));
    private static final float FULL_TURN = (float) (2.0 * Math.PI);
    private record Shape(TopiaryForm form, int size) {}
    private static final Map<Shape, List<List<Face>>> OUTER_SHELLS_AND_STEMS = new ConcurrentHashMap<>();

    enum Species { BUXUS, YEW }

    private enum Surface {
        OUTER(0, 1.0f, false),
        UNDERLEAVES(1, 0.88f, false),
        MIDDLE(2, 0.76f, false, 8, 48),
        DEEP(3, 0.61f, true),
        INNER(4, 0.51f, false),
        SMALL_MIDDLE(1, 0.76f, false, 20, 11),
        SMALL_DEEP(2, 0.61f, true, 37, 26),
        SMALL_INNER(3, 0.51f, true, 15, 43),
        SPRIG(-1, 1.0f, true),
        STEM(-2, 1.0f, false);

        final int shell;
        final float light;
        final boolean doubleSided;
        final float offsetU, offsetV;

        Surface(int shell, float light, boolean doubleSided) {
            this(shell, light, doubleSided, 0, 0);
        }

        Surface(int shell, float light, boolean doubleSided, int texelsU, int texelsV) {
            this.shell = shell;
            this.light = light;
            this.doubleSided = doubleSided;
            this.offsetU = texelsU / 64.0f;
            this.offsetV = texelsV / 64.0f;
        }
    }

    private TopiaryMesh() {
    }

    static List<List<Face>> build(int size, Species species, TopiaryForm form) {
        Shape shape = new Shape(form, size);
        List<List<Face>> exterior = OUTER_SHELLS_AND_STEMS.computeIfAbsent(shape, TopiaryMesh::buildExterior);
        List<List<Face>> parts = new ArrayList<>(exterior.size());
        for (List<Face> part : exterior) {
            parts.add(new ArrayList<>(part));
        }
        Crown crown = Crown.forShape(shape);
        addInnerShells(parts, size, crown, species);
        switch (species) {
            case BUXUS -> addBuxusLeaves(parts, size, crown);
            case YEW -> addYewSprigs(parts, size, crown);
        }
        return parts.stream().map(List::copyOf).toList();
    }

    private static List<List<Face>> buildExterior(Shape shape) {
        int size = shape.size;
        List<List<Face>> parts = new ArrayList<>(size * size * size);
        for (int part = 0; part < size * size * size; part++) {
            parts.add(new ArrayList<>());
        }
        Crown crown = Crown.forShape(shape);
        addShell(parts, size, crown, 4 * size + 4, Surface.OUTER, 0);
        addStem(parts, size, crown);
        return parts.stream().map(List::copyOf).toList();
    }

    private static void addInnerShells(List<List<Face>> parts, int size, Crown crown, Species species) {
        boolean denseBox = species == Species.BUXUS;
        float middleInset = denseBox ? Math.min(0.059f, crown.radius * 0.117f) : Math.min(0.086f, crown.radius * 0.178f);
        float deepInset = denseBox ? Math.min(0.126f, crown.radius * 0.229f) : Math.min(0.181f, crown.radius * 0.34f);
        // Keep a backing layer immediately behind the narrow shoulders and the turned-under rim.
        float spacing = crown.form == TopiaryForm.BALL ? 1.0f : denseBox ? 0.70f : 0.40f;
        float innerInset = deepInset + (denseBox ? 0.097f : 0.116f);
        if (size == 1) {
            addShell(parts, size, crown, 6, Surface.SMALL_MIDDLE, middleInset * spacing);
            addShell(parts, size, crown, 4, Surface.SMALL_DEEP, deepInset * spacing);
            if (!denseBox && crown.form != TopiaryForm.BALL) {
                addShell(parts, size, crown, 4, Surface.SMALL_INNER, innerInset * spacing);
            }
            return;
        }

        // Three close leaf layers including the exterior. Turn the cutouts on each layer
        // and shift only the middle one, so the atlas needs far fewer extra seam cuts.
        addShell(parts, size, crown, 8, Surface.UNDERLEAVES, middleInset * spacing * 0.4f);
        addShell(parts, size, crown, 8, Surface.MIDDLE, middleInset * spacing);
        // The two darker backing shells only need one set of reverse faces between them.
        addShell(parts, size, crown, 2 * size, Surface.DEEP, deepInset * spacing);
        addShell(parts, size, crown, 4, Surface.INNER, innerInset * spacing);
    }

    private static void addShell(List<List<Face>> parts, int size, Crown crown,
                                 int detail, Surface surface, float inset) {
        if (crown.form == TopiaryForm.BALL) {
            for (int axis = 0; axis < 3; axis++) {
                addBallPanel(parts, size, crown, detail, axis, -1, surface, inset);
                addBallPanel(parts, size, crown, detail, axis, 1, surface, inset);
            }
        } else {
            addRevolvedShell(parts, size, crown, detail, surface, inset);
        }
    }

    private static void addRevolvedShell(List<List<Face>> parts, int size, Crown crown,
                                          int detail, Surface surface, float inset) {
        int sectors = 2 * detail + 8;
        int rows = detail + (surface == Surface.OUTER ? 8 : 4);
        float bottom = crown.clearance + inset;
        float height = 2 * (crown.verticalRadius - inset);
        Vertex foot = new Vertex(new Vec(crown.center, bottom, crown.center), 0, 0, 0.765f * surface.light);
        Vertex tip = new Vertex(new Vec(crown.center, bottom + height, crown.center), 0, 0, 0.975f * surface.light);
        Vertex[] previous = null;
        for (int row = 0; row < rows; row++) {
            // Concentrate rings around the rounded foot and cap, leaving the long sides economical.
            float h = (float) (0.5 - 0.5 * Math.cos(Math.PI * row / rows));
            float radius = (crown.radius - inset) * crown.form.profile(h);
            Vertex[] ring = new Vertex[sectors];
            for (int i = 0; i < sectors; i++) {
                float angle = FULL_TURN * i / sectors;
                Vec ray = new Vec((float) Math.cos(angle), 0, (float) Math.sin(angle));
                Vec point = ray.scale(radius).offset(crown.center, bottom + height * h, crown.center);
                ring[i] = new Vertex(point, 0, 0, tone(crown.normal(ray, h)) * surface.light);
            }
            for (int i = 0; i < sectors; i++) {
                int j = (i + 1) % sectors;
                if (previous == null) {
                    split(parts, size, List.of(foot, ring[i], ring[j]), 1, surface);
                } else {
                    // Project onto the best facing plane to retain the 64-pixel leaf scale.
                    Vec normal = ring[i].position.minus(previous[i].position)
                        .cross(previous[j].position.minus(previous[i].position));
                    float x = Math.abs(normal.x), y = Math.abs(normal.y), z = Math.abs(normal.z);
                    int axis = y >= x && y >= z ? 1 : x >= z ? 0 : 2;
                    int projection = shellProjection(axis, normal.component(axis));
                    split(parts, size, List.of(previous[i], ring[i], ring[j], previous[j]), projection, surface);
                }
                if (row == rows - 1) {
                    split(parts, size, List.of(ring[i], tip, ring[j]), 1, surface);
                }
            }
            previous = ring;
        }
    }

    private static void addBallPanel(List<List<Face>> parts, int size, Crown crown,
                                 int divisions, int axis, int side, Surface surface, float inset) {
        int projection = axis == 1 && surface != Surface.DEEP ? axis : shellProjection(axis, side);
        Vertex[][] points = new Vertex[divisions + 1][divisions + 1];
        for (int row = 0; row <= divisions; row++) {
            float across = -1.0f + 2.0f * row / divisions;
            for (int column = 0; column <= divisions; column++) {
                float down = -1.0f + 2.0f * column / divisions;
                Vec cube = switch (axis) {
                    case 0 -> new Vec(side, across, down);
                    case 1 -> new Vec(down, side, across);
                    default -> new Vec(across, down, side);
                };
                Vec direction = cube.normalized();
                // Small irregularities keep the openings from revealing a perfectly concentric inner edge.
                float variation = surface == Surface.OUTER ? 0.0f : 0.014f
                    * (float) (Math.sin(direction.x * 8 + direction.z * 4 + surface.shell * 2)
                        * Math.cos(direction.y * 7 - direction.z * 5));
                Vec position = crown.point(direction, inset - variation);
                points[row][column] = new Vertex(position, 0, 0, tone(direction) * surface.light);
            }
        }
        for (int row = 0; row < divisions; row++) {
            for (int column = 0; column < divisions; column++) {
                Vertex a = points[row][column];
                Vertex b = points[row + 1][column];
                Vertex c = points[row + 1][column + 1];
                Vertex d = points[row][column + 1];
                if (side < 0) {
                    Vertex swap = b;
                    b = d;
                    d = swap;
                }
                split(parts, size, List.of(a, b, c, d), projection, surface);
            }
        }
    }

    // Keep the texture travelling around the crown in one direction. Mirroring it at
    // the diagonal where the X and Z projections meet makes a vertical row of chevrons.
    private static int shellProjection(int axis, float side) {
        boolean reverse = axis == 2 ? side > 0 : side < 0;
        return reverse ? axis + 3 : axis;
    }

    private static void addYewSprigs(List<List<Face>> parts, int size, Crown crown) {
        Scatter scatter = new Scatter(crown);
        int count = Math.round(scatter.area() * 27.0f);
        Random random = new Random(0xB027C2C5L + size);
        for (int index = 0; index < count; index++) {
            Shoot site = scatter.at(index, count, random);
            Vec outward = site.normal;
            Vec across = new Vec(-outward.z, 0, outward.x).normalized();
            Vec uphill = across.cross(outward);
            float trim = 1;
            if (crown.form != TopiaryForm.BALL) {
                float h = Math.abs(site.position.y - crown.verticalCenter) / crown.verticalRadius;
                trim = Math.min(1, 0.55f + crown.radius) * (1 - 0.42f * h * h);
            }
            float tilt = (random.nextFloat() - 0.5f) * 0.85f;
            Vec spread = across.scale((float) Math.cos(tilt)).plus(uphill.scale((float) Math.sin(tilt)))
                .scale((0.10f + 0.021f * random.nextFloat()) * trim);
            Vec root = site.position.minus(outward.scale(0.019f));
            float reach = (0.18f + 0.032f * random.nextFloat()) * trim;
            Vec tip = site.tip(crown, uphill, reach, (0.043f + 0.022f * random.nextFloat()) * trim);
            addFoliageCard(parts, size, crown, root, tip, spread, random.nextInt(4), tone(outward));
        }
    }

    private static void addBuxusLeaves(List<List<Face>> parts, int size, Crown crown) {
        Scatter scatter = new Scatter(crown);
        int pairs = Math.round(scatter.area() * 31.0f);
        Random random = new Random(0xB017B0A5L + size);
        for (int index = 0; index < pairs; index++) {
            Shoot site = scatter.at(index, pairs, random);
            Vec outward = site.normal;
            Vec across = new Vec(-outward.z, 0, outward.x).normalized();
            Vec uphill = across.cross(outward);
            float spin = random.nextFloat() * FULL_TURN;
            Vec pairAxis = across.scale((float) Math.cos(spin)).plus(uphill.scale((float) Math.sin(spin)));
            Vec shoot = outward.cross(pairAxis);
            Vec socket = site.position.minus(outward.scale(0.012f));
            for (int side = -1; side <= 1; side += 2) {
                // Each leaf has its own pitch and roll. Only the narrow petioles meet at the node.
                Vec growth = pairAxis.scale(side).plus(shoot.scale(0.19f + 0.39f * random.nextFloat())).normalized();
                float reach = 0.076f + 0.031f * random.nextFloat();
                Vec tip = site.tip(crown, growth, reach, 0.018f + 0.016f * random.nextFloat());
                Vec root = socket.plus(growth.scale(0.006f));
                Vec blade = tip.minus(root).normalized();
                Vec width = outward.cross(blade).normalized();
                float roll = (random.nextFloat() - 0.5f) * 1.38f;
                Vec spread = width.scale((float) Math.cos(roll)).plus(blade.cross(width).scale((float) Math.sin(roll)))
                    .scale(0.027f + 0.010f * random.nextFloat());
                float light = tone(outward) * (0.94f + 0.08f * random.nextFloat());
                addFoliageCard(parts, size, crown, root, tip, spread, random.nextInt(4), light);
            }
        }
    }

    private record Shoot(Vec position, Vec normal) {
        Vec tip(Crown crown, Vec growth, float reach, float lift) {
            if (crown.form == TopiaryForm.BALL) {
                return crown.point(normal.plus(growth.scale(reach / crown.radius)).normalized(), -lift);
            }
            return position.plus(growth.scale(reach)).plus(normal.scale(lift));
        }
    }

    // Distribute shoots by surface area, so narrow tips don't get the same
    // number of leaves as the broad base. Built only while baking a mesh.
    private static final class Scatter {
        private static final int BANDS = 64;
        private final Crown crown;
        private final float[] areas = new float[BANDS + 1];
        private int band = 1;

        Scatter(Crown crown) {
            this.crown = crown;
            if (crown.form == TopiaryForm.BALL) {
                areas[BANDS] = 4 * (float) Math.PI * crown.radius * crown.radius;
                return;
            }
            float dy = 2 * crown.verticalRadius / BANDS;
            float last = 0;
            for (int i = 1; i <= BANDS; i++) {
                float radius = crown.radius * crown.form.profile(1 - (float) i / BANDS);
                areas[i] = areas[i - 1] + (float) (Math.PI * (radius + last) * Math.hypot(radius - last, dy));
                last = radius;
            }
        }

        float area() {
            return areas[BANDS];
        }

        Shoot at(int index, int count, Random random) {
            float fraction = (index + 0.25f + random.nextFloat() * 0.5f) / count;
            float angle = index * GOLDEN_ANGLE + (random.nextFloat() - 0.5f) * 0.25f;
            Vec ray = new Vec((float) Math.cos(angle), 0, (float) Math.sin(angle));
            if (crown.form == TopiaryForm.BALL) {
                float y = 1 - 2 * fraction;
                Vec normal = ray.scale((float) Math.sqrt(1 - y * y)).offset(0, y, 0);
                return new Shoot(crown.point(normal, 0), normal);
            }
            float target = fraction * area();
            while (areas[band] < target) {
                band++;
            }
            float t = (target - areas[band - 1]) / (areas[band] - areas[band - 1]);
            float h = 1 - (band - 1 + t) / BANDS;
            Vec point = ray.scale(crown.radius * crown.form.profile(h)).offset(crown.center,
                crown.clearance + 2 * crown.verticalRadius * h, crown.center);
            return new Shoot(point, crown.normal(ray, h));
        }
    }

    private static void addFoliageCard(List<List<Face>> parts, int size, Crown crown, Vec root, Vec tip, Vec spread,
                                       int slot, float light) {
        float u = (slot % 2) * 0.5f;
        float v = (slot / 2) * 0.5f;
        float loU = u + 0.5f / 64.0f;
        float hiU = u + 31.5f / 64.0f;
        float loV = v + 0.5f / 64.0f;
        float hiV = v + 31.5f / 64.0f;
        List<Vertex> card = List.of(
            new Vertex(root.minus(spread), loU, hiV, light * 0.92f),
            new Vertex(root.plus(spread), hiU, hiV, light * 0.92f),
            new Vertex(tip.plus(spread), hiU, loV, light),
            new Vertex(tip.minus(spread), loU, loV, light)
        );
        split(parts, size, clip(card, 1, crown.clearance - 0.023f, true), -1, Surface.SPRIG);
    }

    private static void addStem(List<List<Face>> parts, int size, Crown crown) {
        int sides = 8;
        float base = TopiaryDimensions.stemBaseRadius(size);
        float top = TopiaryDimensions.stemTop(size);
        float stemBottom = -TopiaryDimensions.STEM_EXTENSION;
        float[] heights = {stemBottom, 0.0f, crown.clearance * 0.36f, crown.clearance + 0.021f, top};
        float[] radii = {base * 0.94f, base, base * 0.81f, base * 0.66f, base * 0.47f};
        Random random = new Random(0x70F1A2B5L + size);
        Vec[] outward = new Vec[sides + 1];
        float[] shape = new float[sides + 1];
        for (int side = 0; side < sides; side++) {
            float angle = (side + 0.3f * random.nextFloat()) * FULL_TURN / sides;
            outward[side] = new Vec((float) Math.cos(angle), 0, (float) Math.sin(angle));
            shape[side] = 0.88f + 0.24f * random.nextFloat();
        }
        outward[sides] = outward[0];
        shape[sides] = shape[0];
        Vertex[][] rings = new Vertex[heights.length][sides + 1];
        for (int level = 0; level < heights.length; level++) {
            float dx = crown.center;
            float dz = crown.center;
            if (level > 0) {
                dx += (random.nextFloat() - 0.5f) * 0.012f * (level - 1);
                dz += (random.nextFloat() - 0.5f) * 0.014f * (level - 1);
            }
            for (int side = 0; side <= sides; side++) {
                float u = 0.11f + (float) side / sides * (FULL_TURN * base);
                Vec point = outward[side].scale(radii[level] * shape[side]).offset(dx, heights[level], dz);
                rings[level][side] = new Vertex(point, u, 1.0f + stemBottom - heights[level], tone(outward[side]) - 0.04f);
            }
        }
        for (int side = 0; side < sides; side++) {
            for (int level = 0; level + 1 < heights.length; level++) {
                split(parts, size, List.of(rings[level][side], rings[level + 1][side], rings[level + 1][side + 1],
                    rings[level][side + 1]), -1, Surface.STEM);
            }
            Vertex lower = new Vertex(new Vec(crown.center, stemBottom, crown.center), 0.5f, 0.5f, 0.63f);
            Vertex upper = new Vertex(new Vec(crown.center, top, crown.center), 0.5f, 0.5f, 0.83f);
            split(parts, size, List.of(lower, rings[0][side], rings[0][side + 1]), -1, Surface.STEM);
            split(parts, size, List.of(upper, rings[heights.length - 1][side + 1], rings[heights.length - 1][side]),
                -1, Surface.STEM);
        }
    }

    private record Crown(TopiaryForm form, float center, float radius, float clearance, float verticalCenter, float verticalRadius) {
        static Crown forShape(Shape shape) {
            int size = shape.size;
            float clearance = TopiaryDimensions.crownClearance(size);
            float apex = size - TopiaryDimensions.CROWN_TOP_INSET;
            return new Crown(shape.form, size * 0.5f, shape.form.radius(size), clearance, (apex + clearance) * 0.5f,
                (apex - clearance) * 0.5f);
        }

        Vec normal(Vec ray, float h) {
            float lo = Math.max(0, h - 0.001f), hi = Math.min(1, h + 0.001f);
            float dr = radius * (form.profile(hi) - form.profile(lo));
            return ray.scale(2 * verticalRadius * (hi - lo)).offset(0, -dr, 0).normalized();
        }

        Vec point(Vec direction, float inset) {
            float y = verticalCenter + direction.y * (verticalRadius - inset);
            return new Vec(center + direction.x * (radius - inset), y, center + direction.z * (radius - inset));
        }
    }

    private static void split(List<List<Face>> parts, int size, List<Vertex> vertices, int projection, Surface surface) {
        if (vertices.size() < 3) {
            return;
        }
        int minX = lowerCell(vertices, 0);
        int minY = lowerCell(vertices, 1);
        int minZ = lowerCell(vertices, 2);
        int maxX = upperCell(vertices, 0, size);
        int maxY = upperCell(vertices, 1, size);
        int maxZ = upperCell(vertices, 2, size);
        if (surface != Surface.SPRIG && vertices.size() == 4 && (minX != maxX || minY != maxY || minZ != maxZ)) {
            // Cut the same two rendered triangles where the curved quad crosses a cell plane.
            split(parts, size, List.of(vertices.get(0), vertices.get(1), vertices.get(2)), projection, surface);
            split(parts, size, List.of(vertices.get(0), vertices.get(2), vertices.get(3)), projection, surface);
            return;
        }
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    List<Vertex> polygon = clip(clip(vertices, 0, x, true), 0, x + 1, false);
                    float bottom = y == 0 && surface == Surface.STEM ? -TopiaryDimensions.STEM_EXTENSION : y;
                    polygon = clip(clip(polygon, 1, bottom, true), 1, y + 1, false);
                    polygon = clip(clip(polygon, 2, z, true), 2, z + 1, false);
                    if (polygon.size() < 3) {
                        continue;
                    }
                    List<Face> part = parts.get(x + size * z + size * size * y);
                    List<Vertex> local = new ArrayList<>(polygon.size());
                    for (Vertex vertex : polygon) {
                        local.add(project(vertex, x, y, z, projection, surface));
                    }
                    if (surface.offsetU != 0 || surface.offsetV != 0) {
                        wrapTexture(part, local, surface);
                    } else {
                        triangulate(part, local, surface);
                    }
                }
            }
        }
    }

    private static Vertex project(Vertex vertex, int x, int y, int z, int projection, Surface surface) {
        Vec position = vertex.position.offset(-x, -y, -z);
        int axis = projection >= 3 ? projection - 3 : projection;
        float u = axis == 0 ? position.z : position.x;
        float v = axis == 1 ? position.z : 1.0f - position.y;
        if (projection >= 3) {
            u = 1 - u;
        }
        return switch (surface) {
            case OUTER -> new Vertex(position, u, v, vertex.tone);
            case UNDERLEAVES -> new Vertex(position, 1 - u, 1 - v, vertex.tone);
            case MIDDLE, SMALL_MIDDLE -> new Vertex(position, 1 - v + surface.offsetU, u + surface.offsetV, vertex.tone);
            case DEEP, SMALL_DEEP -> new Vertex(position, v + surface.offsetU, u + surface.offsetV, vertex.tone);
            case INNER, SMALL_INNER -> new Vertex(position, 1 - u + surface.offsetU, v + surface.offsetV, vertex.tone);
            case SPRIG, STEM -> new Vertex(position, vertex.u, vertex.v, vertex.tone);
        };
    }

    private static void wrapTexture(List<Face> part, List<Vertex> vertices, Surface surface) {
        int uPages = texturePages(vertices, 3);
        int vPages = texturePages(vertices, 4);
        if (vertices.size() == 4 && (uPages == 3 || vPages == 3)) {
            // UV splits follow the two existing rendered triangles of a curved quad.
            wrapTexture(part, List.of(vertices.get(0), vertices.get(1), vertices.get(2)), surface);
            wrapTexture(part, List.of(vertices.get(0), vertices.get(2), vertices.get(3)), surface);
            return;
        }
        for (int u = 0; u <= 1; u++) {
            if ((uPages & (1 << u)) == 0) {
                continue;
            }
            List<Vertex> uSlice = uPages == 3 ? clip(vertices, 3, 1.0f, u == 1) : vertices;
            for (int v = 0; v <= 1; v++) {
                if ((vPages & (1 << v)) == 0) {
                    continue;
                }
                List<Vertex> slice = vPages == 3 ? clip(uSlice, 4, 1.0f, v == 1) : uSlice;
                if (slice.size() >= 3) {
                    List<Vertex> local = new ArrayList<>(slice.size());
                    for (Vertex point : slice) {
                        local.add(new Vertex(point.position, point.u - u, point.v - v, point.tone));
                    }
                    triangulate(part, local, surface);
                }
            }
        }
    }

    private static int texturePages(List<Vertex> vertices, int axis) {
        int pages = 0;
        for (Vertex vertex : vertices) {
            float uv = vertex.component(axis);
            if (uv < 1.0f) {
                pages |= 1;
            } else if (uv > 1.0f) {
                pages |= 2;
            }
        }
        return pages == 0 ? 1 : pages;
    }

    private static int lowerCell(List<Vertex> vertices, int axis) {
        float min = Float.POSITIVE_INFINITY;
        for (Vertex vertex : vertices) {
            min = Math.min(min, vertex.position.component(axis));
        }
        return Math.max(0, (int) Math.floor(min));
    }

    private static int upperCell(List<Vertex> vertices, int axis, int size) {
        float max = Float.NEGATIVE_INFINITY;
        for (Vertex vertex : vertices) {
            max = Math.max(max, vertex.position.component(axis));
        }
        return Math.min(size - 1, Math.max(0, (int) Math.ceil(max) - 1));
    }

    private static List<Vertex> clip(List<Vertex> input, int axis, float boundary, boolean keepHigher) {
        if (input.isEmpty()) {
            return input;
        }
        List<Vertex> output = new ArrayList<>(input.size() + 1);
        Vertex previous = input.get(input.size() - 1);
        float previousDistance = previous.component(axis) - boundary;
        for (Vertex vertex : input) {
            float distance = vertex.component(axis) - boundary;
            if (distance * previousDistance < 0) {
                float delta = previousDistance / (previousDistance - distance);
                output.add(previous.interpolate(vertex, delta, axis, boundary));
            }
            if (keepHigher ? distance >= 0 : distance <= 0) {
                output.add(vertex);
            }
            previous = vertex;
            previousDistance = distance;
        }
        return output;
    }

    private static void triangulate(List<Face> part, List<Vertex> vertices, Surface surface) {
        Vertex first = vertices.get(0);
        if (vertices.size() == 4) {
            part.add(new Face(first, vertices.get(1), vertices.get(2), vertices.get(3), surface));
            return;
        }
        for (int i = 1; i + 1 < vertices.size(); i++) {
            Vertex second = vertices.get(i);
            Vertex third = vertices.get(i + 1);
            Vec normal = second.position.minus(first.position).cross(third.position.minus(first.position));
            if (normal.dot(normal) > 0.0f) {
                part.add(new Face(first, second, third, third, surface));
            }
        }
    }

    private static float tone(Vec direction) {
        return 0.87f + 0.105f * direction.y - 0.027f * direction.x - 0.018f * direction.z;
    }

    private static float mix(float a, float b, float delta) {
        return a + (b - a) * delta;
    }

    record Face(Vertex a, Vertex b, Vertex c, Vertex d, Surface surface) {
        boolean sprig() {
            return surface == Surface.SPRIG;
        }

        boolean stem() {
            return surface == Surface.STEM;
        }

        int shell() {
            return surface.shell;
        }

        boolean doubleSided() {
            return surface.doubleSided;
        }

        Vec normal() {
            return c.position.minus(a.position).cross(d.position.minus(b.position)).normalized();
        }
    }

    record Vertex(Vec position, float u, float v, float tone) {
        float component(int axis) {
            return switch (axis) {
                case 3 -> u;
                case 4 -> v;
                default -> position.component(axis);
            };
        }

        Vertex interpolate(Vertex other, float delta, int axis, float boundary) {
            Vec point = position.plus(other.position.minus(position).scale(delta));
            if (axis < 3) {
                point = point.withComponent(axis, boundary);
            }
            return new Vertex(point, axis == 3 ? boundary : mix(u, other.u, delta),
                axis == 4 ? boundary : mix(v, other.v, delta), mix(tone, other.tone, delta));
        }
    }

    record Vec(float x, float y, float z) {
        float component(int axis) {
            return switch (axis) {
                case 0 -> x;
                case 1 -> y;
                default -> z;
            };
        }

        Vec withComponent(int axis, float value) {
            return switch (axis) {
                case 0 -> new Vec(value, y, z);
                case 1 -> new Vec(x, value, z);
                default -> new Vec(x, y, value);
            };
        }

        Vec offset(float dx, float dy, float dz) {
            return new Vec(x + dx, y + dy, z + dz);
        }

        Vec plus(Vec other) {
            return offset(other.x, other.y, other.z);
        }

        Vec minus(Vec other) {
            return offset(-other.x, -other.y, -other.z);
        }

        Vec scale(float multiplier) {
            return new Vec(x * multiplier, y * multiplier, z * multiplier);
        }

        Vec cross(Vec other) {
            return new Vec(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x);
        }

        float dot(Vec other) {
            return x * other.x + y * other.y + z * other.z;
        }

        Vec normalized() {
            return scale(1.0f / (float) Math.sqrt(dot(this)));
        }
    }
}
