package com.oliver.botanikos;

import com.google.common.cache.CacheBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.oliver.botanikos.BoxEdgingFootprint.*;

/** Foliage profiles and the exposed faces at a sharp height change. */
final class BoxEdgingMesh {
    static final int NO_CONTACT = -1;
    static final int REPEAT = 6;
    static final int PROJECTIONS = HedgeUv.BASE_PROJECTIONS * 9;
    private static final int CURVE_STEPS = 14;
    private static final float EPSILON = 0.000001f;
    private static final int SHOOT_DENSITY = 4;
    private static final float LINK_OVERHANG = 0.085f;
    private static final Map<GeometryKey, Geometry> GEOMETRIES = CacheBuilder.newBuilder()
        .maximumSize(384).<GeometryKey, Geometry>build().asMap();

    // Hedge-only colours keep the shared topiary leaves and sprigs unchanged.
    enum Foliage {
        BUXUS(5f / 64, .71f, .78f, .69f),
        YEW(7f / 64, .41f, .59f, .56f);

        final float radius, mid;
        private final float red, green, blue;

        Foliage(float radius, float red, float green, float blue) {
            this.radius = radius;
            // The midpoint of the two facets must stay outside the middle shell.
            this.mid = radius * (1 - (float) Math.sqrt(0.5));
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        static Foliage of(TopiaryMesh.Species species) {
            return species == TopiaryMesh.Species.YEW ? YEW : BUXUS;
        }

        int rgb(int shade) {
            return Math.round(red * shade) << 16 | Math.round(green * shade) << 8 | Math.round(blue * shade);
        }

        float inset(float t) {
            return t < .5f ? 2 * t * mid : mid + (2 * t - 1) * (radius - mid);
        }
    }

    private enum Layer {
        OUTER(0, 1.0f),
        MIDDLE(0.035f, 0.76f),
        INNER(0.068f, 0.61f);

        final float inset;
        final float light;

        Layer(float inset, float light) {
            this.inset = inset;
            this.light = light;
        }
    }

    private BoxEdgingMesh() {
    }

    static int profileKey(int mask, boolean xAxis) {
        return mask;
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile) {
        return build(mask, xAxis, tall, shorterNeighbors, aboveProfile, belowProfile, 0);
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile, int belowShorterNeighbors) {
        return build(mask, xAxis, tall, shorterNeighbors, aboveProfile, belowProfile, belowShorterNeighbors, 8);
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile, int belowShorterNeighbors, int layers) {
        return build(mask, xAxis, tall, shorterNeighbors, aboveProfile, belowProfile, belowShorterNeighbors, layers,
            0, 0, 0);
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile, int belowShorterNeighbors, int layers,
                            int worldX, int worldY, int worldZ) {
        return build(mask, xAxis, tall, shorterNeighbors, aboveProfile, belowProfile, belowShorterNeighbors, layers,
            worldX, worldY, worldZ, TopiaryMesh.Species.BUXUS);
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile, int belowShorterNeighbors, int layers,
                            int worldX, int worldY, int worldZ, TopiaryMesh.Species species) {
        return build(mask, xAxis, tall, shorterNeighbors, aboveProfile, belowProfile, belowShorterNeighbors,
            layers, worldX, worldY, worldZ, species, 0);
    }

    static List<Face> build(int mask, boolean xAxis, boolean tall, int shorterNeighbors,
                            int aboveProfile, int belowProfile, int belowShorterNeighbors, int layers,
                            int worldX, int worldY, int worldZ, TopiaryMesh.Species species, long slope) {
        int key = profileKey(mask, xAxis);
        int visible = tall ? stepProfile(key, belowProfile, belowShorterNeighbors) : key;
        int upper = tall && aboveProfile != NO_CONTACT ? stepProfile(aboveProfile, key, shorterNeighbors) : NO_CONTACT;
        int lower = tall ? belowProfile : NO_CONTACT;
        int roundedBase = tall ? belowShorterNeighbors & ~key : 0;
        int roundedTop = tall ? roundedBase | shorterNeighbors : 0;
        Profile covering = upper == NO_CONTACT ? null : new Profile(upper, shorterNeighbors & ~aboveProfile);
        Foliage foliage = Foliage.of(species);
        Geometry geometry = geometry(visible, tall, roundedBase, roundedTop, foliage);
        List<Face> faces = new ArrayList<>(geometry.body);
        if (upper != NO_CONTACT) {
            faces.addAll(geometry.upperWalls);
        }
        if (lower != NO_CONTACT) {
            faces.addAll(geometry.lowerWalls);
        }
        int borrowed = visible & ~key;
        for (int side = 0; side < geometry.ports.size(); side++) {
            int bit = 1 << side;
            Port port = geometry.ports.get(side);
            if ((borrowed & bit) != 0) {
                faces.addAll(port.full);
                faces.addAll(port.lower);
            } else if ((shorterNeighbors & bit) != 0) {
                faces.addAll(port.raised);
            } else {
                continue;
            }
            if (upper != NO_CONTACT) {
                faces.addAll(port.upper);
            }
        }
        faces.addAll(covering == null ? geometry.roof : contact(new Profile(visible, roundedTop), covering, true, foliage));
        faces.addAll(lower == NO_CONTACT ? geometry.bottom
            : contact(new Profile(visible, roundedBase), new Profile(lower, belowShorterNeighbors), false, foliage));
        Accents accents = accents(visible, tall, roundedBase, roundedTop, key, covering,
            phaseIndex(worldX, worldY, worldZ), species);
        faces.addAll(accents.walls);
        faces.addAll(accents.roof);
        return HedgeUv.split(seat(faces, layers, HedgeSlope.of(key, slope, lower, lower < 0 ? 0 : slope, false)));
    }

    static int phaseIndex(int x, int y, int z) {
        return (Math.floorMod(z, REPEAT) * REPEAT + Math.floorMod(y, REPEAT)) * REPEAT + Math.floorMod(x, REPEAT);
    }

    static float textureU(Face face, TopiaryMesh.Vertex vertex, int x, int y, int z) {
        return face.sprig ? vertex.u() : (tileU(face.projection, x, y, z) + vertex.u()) / REPEAT;
    }

    static float textureV(Face face, TopiaryMesh.Vertex vertex, int x, int y, int z) {
        return face.sprig ? vertex.v() : (tileV(face.projection, x, y, z) + vertex.v()) / REPEAT;
    }

    static int tileU(int projection, int x, int y, int z) {
        int axis = projection % 9;
        int u = axis < 6 ? x : z;
        int v = axis < 3 ? z : -y - wallPage(projection) - 1;
        return Math.floorMod(switch (axis % 3) {
            case 1 -> -v - 1;
            case 2 -> v;
            default -> u;
        } + HedgeUv.shiftU(projection), REPEAT);
    }

    static int tileV(int projection, int x, int y, int z) {
        int axis = projection % 9;
        int u = axis < 6 ? x : z;
        int v = axis < 3 ? z : -y - wallPage(projection) - 1;
        return Math.floorMod(switch (axis % 3) {
            case 1 -> u;
            case 2 -> -u - 1;
            default -> v;
        } + HedgeUv.shiftV(projection), REPEAT);
    }

    static Geometry geometry(int key, boolean tall, int roundedBase, int roundedTop, Foliage foliage) {
        GeometryKey shape = new GeometryKey(key, tall, roundedBase & key, roundedTop & key, foliage);
        return GEOMETRIES.computeIfAbsent(shape, BoxEdgingMesh::createGeometry);
    }

    static List<Face> contact(Profile owned, Profile neighbour, boolean top, Foliage foliage) {
        if (owned.equals(neighbour)) {
            return List.of();
        }
        List<Face> cap = new ArrayList<>();
        if (top) closeSteps(cap, owned.key & ~owned.rounded & ~neighbour.key, 1, foliage);
        for (Layer layer : Layer.values()) {
            float y = top ? 1 - layer.inset : layer.inset;
            emitCap(cap, difference(footprint(owned, layer), footprint(neighbour, layer)), y, top, layer);
        }
        return List.copyOf(cap);
    }

    // A vanilla fallback model has no access to the block above, so keep full-height
    // walls on tall pieces even when the engine culls the top of a stack.
    static List<Face> flatRoof(int key) {
        List<Face> roof = new ArrayList<>();
        for (Layer layer : Layer.values()) {
            emitCap(roof, footprint(key, layer), 1 - layer.inset, true, layer);
        }
        return roof;
    }

    private static Geometry createGeometry(GeometryKey shape) {
        int key = shape.key;
        boolean tall = shape.tall;
        float height = tall ? 1.0f : 0.5f;
        Profile lower = new Profile(key, shape.roundedBase);
        Profile upper = new Profile(key, shape.roundedTop);
        boolean changed = !lower.equals(upper);
        List<Face> body = new ArrayList<>();
        List<Face> roof = new ArrayList<>();
        List<Face> bottom = new ArrayList<>();
        List<Face> upperWalls = new ArrayList<>();
        List<Face> lowerWalls = new ArrayList<>();
        int portCount = Math.max(4, Integer.SIZE - Integer.numberOfLeadingZeros(key));
        List<Port> ports = new ArrayList<>(portCount);
        for (int side = 0; side < portCount; side++) {
            ports.add(new Port(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        }
        for (Layer layer : Layer.values()) {
            List<List<Point>> base = footprint(lower, layer);
            List<List<Point>> crown = changed ? footprint(upper, layer) : base;
            List<Edge> baseEdges = outline(base, key <= 15 && lower.rounded != 0);
            List<Edge> crownEdges = changed ? outline(crown, key <= 15 && upper.rounded != 0) : baseEdges;
            float wallTop = height - (layer == Layer.OUTER ? shape.foliage.radius : layer.inset);
            if (layer == Layer.OUTER) {
                roundedRoof(roof, crown, crownEdges, upper, height, shape.foliage);
                if (changed) closeSteps(body, upper.rounded & ~lower.rounded, 0.5f, shape.foliage);
            } else {
                emitCap(roof, crown, height - layer.inset, true, layer);
            }
            emitCap(bottom, base, layer.inset, false, layer);
            float step = 0.5f - layer.inset;
            if (changed) {
                addBand(body, ports, baseEdges, key, layer.inset, step, layer);
                addBand(body, ports, crownEdges, key, step, wallTop, layer);
                emitCap(body, difference(base, crown), step, true, layer);
            } else {
                addBand(body, ports, baseEdges, key, layer.inset, wallTop, layer);
            }
            if (tall) {
                for (Edge edge : crownEdges) {
                    int port = edge.port(key);
                    if (port != 0) {
                        emitWall(ports.get(Integer.numberOfTrailingZeros(port)).raised, edge, step, wallTop, layer);
                    }
                }
                extendWalls(upperWalls, ports, crownEdges, key, wallTop, height, true, layer);
                if (layer.inset > 0) {
                    extendWalls(lowerWalls, ports, baseEdges, key, 0, layer.inset, false, layer);
                }
            }
        }
        return new Geometry(List.copyOf(body), List.copyOf(roof), List.copyOf(bottom), List.copyOf(upperWalls),
            List.copyOf(lowerWalls), ports.stream().map(Port::freeze).toList());
    }

    private static void addBand(List<Face> body, List<Port> ports, List<Edge> edges, int key,
                                float bottom, float top, Layer layer) {
        for (Edge edge : edges) {
            int port = edge.port(key);
            if (port == 0) {
                emitWall(body, edge, bottom, top, layer);
            } else {
                emitWall(ports.get(Integer.numberOfTrailingZeros(port)).full, edge, bottom, top, layer);
            }
        }
    }

    private static void extendWalls(List<Face> walls, List<Port> ports, List<Edge> edges, int key,
                                    float bottom, float top, boolean upper, Layer layer) {
        for (Edge edge : edges) {
            int side = edge.port(key);
            if (side == 0) {
                emitWall(walls, edge, bottom, top, layer);
            } else {
                Port port = ports.get(Integer.numberOfTrailingZeros(side));
                emitWall(upper ? port.upper : port.lower, edge, bottom, top, layer);
            }
        }
    }

    private static List<List<Point>> difference(List<List<Point>> owned, List<List<Point>> covered) {
        List<List<Point>> result = new ArrayList<>();
        for (List<Point> patch : owned) {
            List<List<Point>> exposed = List.of(patch);
            for (List<Point> occluder : covered) {
                List<List<Point>> next = new ArrayList<>();
                for (List<Point> visible : exposed) {
                    subtract(visible, occluder, next);
                }
                exposed = next;
                if (exposed.isEmpty()) {
                    break;
                }
            }
            result.addAll(exposed);
        }
        return result;
    }

    private static int wallPage(int projection) {
        projection %= HedgeUv.BASE_PROJECTIONS;
        return projection < 9 ? 0 : projection < 18 ? -1 : 1;
    }

    static List<Face> seat(List<Face> faces, int layers, HedgeSlope slope) {
        if (layers == 8 && slope == HedgeSlope.FLAT) {
            return List.copyOf(faces);
        }
        float offset = (layers - 8) * 0.125f;
        List<Face> result = new ArrayList<>(faces.size());
        for (Face face : faces) {
            List<TopiaryMesh.Vertex> vertices = List.of(seat(face.a, offset, slope), seat(face.b, offset, slope),
                seat(face.c, offset, slope), seat(face.d, offset, slope));
            if (face.sprig || face.projection < 3) {
                emitPolygon(result, vertices, face.sprig, face.doubleSided, face.projection);
            } else {
                seatWall(result, vertices, face);
            }
        }
        return List.copyOf(result);
    }

    private static TopiaryMesh.Vertex seat(TopiaryMesh.Vertex vertex, float offset, HedgeSlope slope) {
        TopiaryMesh.Vec p = vertex.position();
        float y = slope.height(p.x(), p.y(), p.z(), offset);
        return new TopiaryMesh.Vertex(p.withComponent(1, y), vertex.u(), vertex.v(), vertex.tone());
    }

    private static void seatWall(List<Face> faces, List<TopiaryMesh.Vertex> vertices, Face face) {
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (TopiaryMesh.Vertex vertex : vertices) {
            low = Math.min(low, vertex.position().y());
            high = Math.max(high, vertex.position().y());
        }
        // Only split where the projected wall crosses a tile. A rise from 8/8 to 1/8
        // can put the top just inside the next tile even when the base is level.
        if (low < 0 && high > 0) {
            seatWallPage(faces, clipCard(vertices, 1, 0, false), face, -1);
            vertices = clipCard(vertices, 1, 0, true);
        }
        if (low < 1 && high > 1) {
            seatWallPage(faces, clipCard(vertices, 1, 1, true), face, 1);
            vertices = clipCard(vertices, 1, 1, false);
        }
        seatWallPage(faces, vertices, face, high <= 0 ? -1 : low >= 1 ? 1 : 0);
    }

    private static void seatWallPage(List<Face> faces, List<TopiaryMesh.Vertex> vertices, Face face, int page) {
        Layer layer = Layer.values()[face.projection % 3];
        List<TopiaryMesh.Vertex> projected = new ArrayList<>(vertices.size());
        for (TopiaryMesh.Vertex vertex : vertices) {
            float u = switch (layer) {
                case OUTER -> vertex.u();
                case MIDDLE -> vertex.v();
                case INNER -> 1 - vertex.v();
            };
            float v = (page + 1) - vertex.position().y();
            projected.add(texture(vertex.position(), u, v, vertex.tone(), layer));
        }
        int projection = face.projection + (page < 0 ? 9 : page > 0 ? 18 : 0);
        // Clipping a corner off a wall leaves a convex pentagon. Keep the first
        // four vertices as a quad instead of spending a quad on every triangle.
        if (projected.size() == 5) {
            emitPolygon(faces, projected.subList(0, 4), false, face.doubleSided, projection);
            emitPolygon(faces, List.of(projected.get(0), projected.get(3), projected.get(4)),
                false, face.doubleSided, projection);
        } else {
            emitPolygon(faces, projected, false, face.doubleSided, projection);
        }
    }

    private static List<List<Point>> footprint(int mask, Layer layer) {
        float width = HALF_WIDTH - layer.inset;
        if (mask > 15) return HedgeDiagonal.patches(mask, 0, width);
        float low = 0.5f - width;
        float high = 0.5f + width;
        int count = Integer.bitCount(mask);
        List<List<Point>> patches = new ArrayList<>();
        if (count == 0) {
            addCapFan(patches, 0.5f, width, true);
            addCapFan(patches, 0.5f, width, false);
            return patches;
        }
        if (count == 1) {
            addCappedRun(patches, width);
            return rotate(patches, Integer.numberOfTrailingZeros(mask));
        }
        if (count == 2 && mask != (NORTH | SOUTH) && mask != (EAST | WEST)) {
            int turns = switch (mask) {
                case NORTH | EAST -> 0;
                case EAST | SOUTH -> 1;
                case SOUTH | WEST -> 2;
                default -> 3;
            };
            Point[] inner = elbowArc(low);
            Point[] outer = elbowArc(high);
            for (int i = 0; i < CURVE_STEPS; i++) {
                patches.add(List.of(inner[i], inner[i + 1], outer[i + 1], outer[i]));
            }
            return rotate(patches, turns);
        }
        if (mask == (NORTH | SOUTH)) {
            return List.of(rectangle(low, 0, high, 1));
        }
        if (mask == (EAST | WEST)) {
            return List.of(rectangle(0, low, 1, high));
        }
        patches.add(rectangle(low, low, high, high));
        if ((mask & NORTH) != 0) patches.add(rectangle(low, 0, high, low));
        if ((mask & EAST) != 0) patches.add(rectangle(high, low, 1, high));
        if ((mask & SOUTH) != 0) patches.add(rectangle(low, high, high, 1));
        if ((mask & WEST) != 0) patches.add(rectangle(0, low, low, high));
        return patches;
    }

    private static List<List<Point>> footprint(Profile profile, Layer layer) {
        if (profile.key > 15) return HedgeDiagonal.patches(profile.key, profile.rounded, HALF_WIDTH - layer.inset);
        List<List<Point>> patches = footprint(profile.key, layer);
        float radius = HALF_WIDTH - layer.inset;
        for (int side = 0; side < 4; side++) {
            if ((profile.rounded & (1 << side)) == 0) {
                continue;
            }
            Edge trimLine = new Edge(new Point(0, HALF_WIDTH).rotate(side), new Point(1, HALF_WIDTH).rotate(side));
            List<Point> arc = new ArrayList<>(CURVE_STEPS + 1);
            for (int i = 0; i <= CURVE_STEPS; i++) {
                double angle = Math.PI * i / CURVE_STEPS;
                Point point = new Point(0.5f - radius * (float) Math.cos(angle),
                    HALF_WIDTH - radius * (float) Math.sin(angle));
                arc.add(point.rotate(side));
            }
            List<List<Point>> clipped = new ArrayList<>();
            for (List<Point> patch : patches) {
                keepPolygon(clipped, clip(patch, trimLine, true));
                List<Point> end = clip(patch, trimLine, false);
                for (int i = 0; i < CURVE_STEPS && !end.isEmpty(); i++) {
                    end = clip(end, new Edge(arc.get(i), arc.get(i + 1)), true);
                }
                keepPolygon(clipped, end);
            }
            patches = clipped;
        }
        return patches;
    }

    private static void keepPolygon(List<List<Point>> patches, List<Point> polygon) {
        List<Point> clean = new ArrayList<>(polygon.size());
        for (Point point : polygon) {
            Point next = new Point(Math.round(point.x * 1_000_000) * EPSILON, Math.round(point.z * 1_000_000) * EPSILON);
            if (clean.isEmpty() || !clean.get(clean.size() - 1).equals(next)) {
                clean.add(next);
            }
        }
        if (clean.size() > 1 && clean.get(0).equals(clean.get(clean.size() - 1))) {
            clean.remove(clean.size() - 1);
        }
        if (clean.size() >= 3 && area(clean) > EPSILON) {
            patches.add(clean);
        }
    }

    private static List<Point> rectangle(float x0, float z0, float x1, float z1) {
        return List.of(new Point(x0, z0), new Point(x1, z0), new Point(x1, z1), new Point(x0, z1));
    }

    private static void addCappedRun(List<List<Point>> patches, float width) {
        float low = 0.5f - width;
        float high = 0.5f + width;
        // Halves meet the radial edges of the fans exactly, leaving no mismatched interior edges.
        patches.add(rectangle(low, 0, 0.5f, 0.5f));
        patches.add(rectangle(0.5f, 0, high, 0.5f));
        addCapFan(patches, 0.5f, width, false);
    }

    private static void addCapFan(List<List<Point>> patches, float z, float width, boolean north) {
        Point center = new Point(0.5f, z);
        float sign = north ? -1 : 1;
        Point last = new Point(0.5f + sign * width, z);
        for (int i = 1; i <= CURVE_STEPS; i++) {
            double angle = Math.PI * i / CURVE_STEPS;
            Point next = i == CURVE_STEPS ? new Point(0.5f - sign * width, z)
                : new Point(0.5f + sign * width * (float) Math.cos(angle), z + sign * width * (float) Math.sin(angle));
            patches.add(List.of(center, last, next));
            last = next;
        }
    }

    private static Point[] elbowArc(float radius) {
        Point[] points = new Point[CURVE_STEPS + 1];
        points[0] = new Point(1 - radius, 0);
        for (int i = 1; i < CURVE_STEPS; i++) {
            double angle = Math.PI * 0.5 * i / CURVE_STEPS;
            points[i] = new Point(1 - radius * (float) Math.cos(angle), radius * (float) Math.sin(angle));
        }
        points[CURVE_STEPS] = new Point(1, radius);
        return points;
    }

    private static List<List<Point>> rotate(List<List<Point>> patches, int turns) {
        if (turns == 0) {
            return patches;
        }
        return patches.stream().map(patch -> patch.stream().map(p -> p.rotate(turns)).toList()).toList();
    }

    private static List<Edge> outline(List<List<Point>> patches, boolean trimmed) {
        List<Edge> edges = new ArrayList<>();
        for (List<Point> patch : patches) {
            for (int i = 0; i < patch.size(); i++) {
                edges.add(new Edge(patch.get(i), patch.get((i + 1) % patch.size())));
            }
        }
        Map<Edge, Edge> boundaries = new LinkedHashMap<>();
        for (Edge edge : edges) {
            if (!trimmed) {
                mergeEdge(boundaries, edge);
                continue;
            }
            // Clipped polygons may share just part of an edge. Match both subdivisions before drawing walls.
            List<Point> split = new ArrayList<>();
            split.add(edge.a);
            split.add(edge.b);
            float length = edge.length();
            float end = length * length;
            float tolerance = length * EPSILON * 3;
            float dx = edge.b.x - edge.a.x;
            float dz = edge.b.z - edge.a.z;
            for (Edge other : edges) {
                Point point = other.a;
                float along = dx * (point.x - edge.a.x) + dz * (point.z - edge.a.z);
                if (along > tolerance && along < end - tolerance && Math.abs(edge.distance(point)) < tolerance) {
                    split.add(point);
                }
            }
            split.sort((a, b) -> Float.compare(dx * a.x + dz * a.z, dx * b.x + dz * b.z));
            Point last = split.get(0);
            for (int i = 1; i < split.size(); i++) {
                Point point = split.get(i);
                if (!last.equals(point)) {
                    mergeEdge(boundaries, new Edge(last, point));
                }
                last = point;
            }
        }
        return List.copyOf(boundaries.values());
    }

    private static void mergeEdge(Map<Edge, Edge> boundaries, Edge edge) {
        if (boundaries.remove(new Edge(edge.b, edge.a)) == null) {
            boundaries.put(edge, edge);
        }
    }

    private static void subtract(List<Point> polygon, List<Point> blocked, List<List<Point>> result) {
        List<Point> overlap = polygon;
        for (int i = 0; i < blocked.size() && !overlap.isEmpty(); i++) {
            overlap = clip(overlap, new Edge(blocked.get(i), blocked.get((i + 1) % blocked.size())), true);
        }
        if (overlap.size() < 3 || area(overlap) <= EPSILON) {
            result.add(polygon);
            return;
        }
        for (int i = 0; i < blocked.size() && !polygon.isEmpty(); i++) {
            Edge divider = new Edge(blocked.get(i), blocked.get((i + 1) % blocked.size()));
            List<Point> exposed = clip(polygon, divider, false);
            if (exposed.size() >= 3 && area(exposed) > EPSILON) {
                result.add(exposed);
            }
            polygon = clip(polygon, divider, true);
        }
    }

    private static List<Point> clip(List<Point> polygon, Edge divider, boolean inside) {
        List<Point> result = new ArrayList<>(polygon.size() + 1);
        Point previous = polygon.get(polygon.size() - 1);
        float previousDistance = divider.distance(previous);
        for (Point next : polygon) {
            float distance = divider.distance(next);
            if ((distance < -EPSILON && previousDistance > EPSILON)
                || (distance > EPSILON && previousDistance < -EPSILON)) {
                // Both windings of a shared cut must yield the exact same point.
                // A rounding difference here creates a spurious wall through the rim.
                result.add(previousDistance > 0
                    ? previous.mix(next, previousDistance / (previousDistance - distance))
                    : next.mix(previous, distance / (distance - previousDistance)));
            }
            if (inside ? distance >= -EPSILON : distance <= EPSILON) {
                result.add(next);
            }
            previous = next;
            previousDistance = distance;
        }
        return result;
    }

    private static float area(List<Point> points) {
        float sum = 0;
        for (int i = 0; i < points.size(); i++) {
            Point a = points.get(i);
            Point b = points.get((i + 1) % points.size());
            sum += a.x * b.z - a.z * b.x;
        }
        return 0.5f * sum;
    }

    private static boolean containsPoint(List<List<Point>> patches, Point point) {
        for (List<Point> patch : patches) {
            boolean inside = true;
            for (int i = 0; i < patch.size(); i++) {
                if (new Edge(patch.get(i), patch.get((i + 1) % patch.size())).distance(point) < -EPSILON) {
                    inside = false;
                    break;
                }
            }
            if (inside) {
                return true;
            }
        }
        return false;
    }

    static Accents accents(int key, boolean tall, int roundedBase, int roundedTop, int links, Profile covering,
                          int phase, TopiaryMesh.Species species) {
        float height = tall ? 1 : 0.5f;
        Profile lower = new Profile(key, roundedBase);
        Profile upper = new Profile(key, roundedTop);
        List<List<Point>> outer = footprint(upper, Layer.OUTER);
        List<Face> walls = new ArrayList<>();
        long seed = 0xB02683F1L + key * 31L + Math.round(height * 2) + phase * 0x9E3779B9L;
        Random wallsRandom = new Random(seed);
        int highLinks = key > 15 ? key : links & ~upper.rounded;
        List<Edge> edges = exposedEdges(outer, upper, highLinks);
        if (!lower.equals(upper)) {
            List<List<Point>> base = footprint(lower, Layer.OUTER);
            int lowLinks = key > 15 ? key : links & ~lower.rounded;
            addEdgeAccents(walls, exposedEdges(base, lower, lowLinks), lower, 0, 0.5f, lowLinks, wallsRandom, species, 0, false);
        }
        addEdgeAccents(walls, edges, upper, lower.equals(upper) ? 0 : 0.5f, height, highLinks, wallsRandom,
            species, 0, covering == null);
        if (upper.equals(covering)) {
            return new Accents(List.copyOf(walls), List.of());
        }
        List<Face> roof = new ArrayList<>();
        List<List<Point>> blocker = covering == null ? List.of() : footprint(covering, Layer.OUTER);
        Random random = new Random(seed ^ 0x41A03D79);
        float roofArea = 0;
        float minX = 0, minZ = 0, maxX = 1, maxZ = 1;
        for (List<Point> patch : outer) {
            roofArea += area(patch);
            if (key > 15) {
                for (Point p : patch) {
                    minX = Math.min(minX, p.x);
                    minZ = Math.min(minZ, p.z);
                    maxX = Math.max(maxX, p.x);
                    maxZ = Math.max(maxZ, p.z);
                }
            }
        }
        int roofShoots = SHOOT_DENSITY * Math.round(roofArea * 21.0f);
        // Keep the same number of shoots. Train some around the rim and keep
        // the remaining roots on the smaller flat top. Stacked contacts stay flat.
        Foliage foliage = Foliage.of(species);
        int rimShoots = covering == null ? Math.round(roofShoots * (foliage == Foliage.YEW ? .65f : .5f)) : 0;
        for (int i = 0; i < roofShoots - rimShoots; i++) {
            Point point;
            do {
                point = new Point(minX + (maxX - minX) * random.nextFloat(), minZ + (maxZ - minZ) * random.nextFloat());
            } while (!containsPoint(outer, point));
            long shootSeed = random.nextLong();
            if (!containsPoint(blocker, point)) {
                if (rimShoots > 0) point = point.mix(spine(point, upper), foliage.radius / HALF_WIDTH);
                addShoot(roof, point.at(height), new TopiaryMesh.Vec(0, 1, 0), 0.96f, 1.0f, highLinks,
                    new Random(shootSeed), species);
            }
        }
        if (rimShoots > 0) {
            addEdgeAccents(roof, edges, upper, height - foliage.radius, height, highLinks, random, species, rimShoots, true);
        }
        return new Accents(List.copyOf(walls), List.copyOf(roof));
    }

    private static List<Edge> exposedEdges(List<List<Point>> profile, Profile shape, int links) {
        return outline(profile, shape.key <= 15 && shape.rounded != 0).stream()
            .filter(edge -> (links & edge.port(shape.key)) == 0).toList();
    }

    private static void addEdgeAccents(List<Face> body, List<Edge> walls, Profile shape, float bottom, float top,
                                       int links, Random random, TopiaryMesh.Species species, int rimShoots, boolean exposedTop) {
        float length = 0;
        for (Edge wall : walls) {
            length += wall.length();
        }
        int shoots = rimShoots > 0 ? rimShoots : SHOOT_DENSITY * Math.round(length * (top - bottom) * 13.0f);
        if (shoots == 0) {
            return;
        }
        Foliage foliage = Foliage.of(species);
        // Keep the side sprays rooted below the wider yew curve. The full wall
        // remains available where the next section sits directly on top.
        float wallRange = top - bottom - (exposedTop && foliage == Foliage.YEW ? .075f + foliage.radius : .13f);
        Edge wall = walls.get(0);
        int wallIndex = 0;
        float offset = 0;
        for (int i = 0; i < shoots; i++) {
            float distance = (i + 0.15f + 0.7f * random.nextFloat()) * length / shoots;
            while (wallIndex < walls.size() - 1 && distance > offset + wall.length()) {
                offset += wall.length();
                wall = walls.get(++wallIndex);
            }
            Point root = wall.a.mix(wall.b, (distance - offset) / wall.length());
            boolean cap = (shape.rounded & NORTH) != 0 && root.z < HALF_WIDTH
                || (shape.rounded & EAST) != 0 && 1 - root.x < HALF_WIDTH
                || (shape.rounded & SOUTH) != 0 && 1 - root.z < HALF_WIDTH
                || (shape.rounded & WEST) != 0 && root.x < HALF_WIDTH;
            if (rimShoots > 0) {
                float t = .12f + .76f * random.nextFloat();
                float y = top - foliage.inset(1 - t);
                Point p = root.mix(spine(root, shape), foliage.inset(t) / HALF_WIDTH);
                var normal = wall.outward().scale(1 - t).offset(0, t, 0).normalized();
                addShoot(body, p.at(y), normal, .82f + .14f * t, cap ? .70f : .9f, links, random, species);
            } else {
                float y = bottom + 0.075f + random.nextFloat() * wallRange;
                addShoot(body, root.at(y), wall.outward(), 0.82f, cap ? 0.70f : 1.0f, links, random, species);
            }
        }
    }

    private static void addShoot(List<Face> faces, TopiaryMesh.Vec root, TopiaryMesh.Vec normal,
                                 float light, float scale, int links, Random random, TopiaryMesh.Species species) {
        TopiaryMesh.Vec tangent = normal.y() == 1 ? new TopiaryMesh.Vec(1, 0, 0) :
            new TopiaryMesh.Vec(-normal.z(), 0, normal.x()).normalized();
        TopiaryMesh.Vec cross = normal.cross(tangent);
        double turn = Math.PI * 2 * random.nextFloat();
        TopiaryMesh.Vec across = tangent.scale((float) Math.cos(turn)).plus(cross.scale((float) Math.sin(turn)));
        if (species == TopiaryMesh.Species.YEW) {
            addYewSpray(faces, root, normal, across, light, scale, links, random);
            return;
        }
        TopiaryMesh.Vec stem = normal.cross(across);
        for (int side = -1; side <= 1; side += 2) {
            TopiaryMesh.Vec growth = across.scale(side).plus(stem.scale(0.18f + 0.34f * random.nextFloat())).normalized();
            TopiaryMesh.Vec socket = root.minus(normal.scale(0.011f * scale)).plus(growth.scale(0.007f * scale));
            TopiaryMesh.Vec tip = root.plus(growth.scale((0.108f + 0.055f * random.nextFloat()) * scale))
                .plus(normal.scale((0.025f + 0.017f * random.nextFloat()) * scale));
            TopiaryMesh.Vec blade = tip.minus(socket).normalized();
            TopiaryMesh.Vec width = normal.cross(blade).normalized();
            double roll = (random.nextFloat() - 0.5f) * 1.25;
            TopiaryMesh.Vec spread = width.scale((float) Math.cos(roll))
                .plus(blade.cross(width).scale((float) Math.sin(roll))).scale((0.038f + 0.014f * random.nextFloat()) * scale);
            int tile = random.nextInt(4);
            float tone = light * (0.94f + 0.06f * random.nextFloat());
            addCard(faces, socket, tip, spread, tile, tone, links);
        }
    }

    private static void addYewSpray(List<Face> faces, TopiaryMesh.Vec root, TopiaryMesh.Vec normal,
                                    TopiaryMesh.Vec growth, float light, float scale, int links, Random random) {
        TopiaryMesh.Vec socket = root.minus(normal.scale(0.015f * scale));
        TopiaryMesh.Vec tip = root.plus(growth.scale((0.142f + 0.037f * random.nextFloat()) * scale))
            .plus(normal.scale((0.036f + 0.022f * random.nextFloat()) * scale));
        TopiaryMesh.Vec blade = tip.minus(socket).normalized();
        TopiaryMesh.Vec width = normal.cross(blade).normalized();
        double roll = (random.nextFloat() - 0.5f) * 0.95f;
        TopiaryMesh.Vec spread = width.scale((float) Math.cos(roll))
            .plus(blade.cross(width).scale((float) Math.sin(roll))).scale((0.067f + 0.018f * random.nextFloat()) * scale);
        int tile = random.nextInt(4);
        float tone = light * (0.92f + 0.11f * random.nextFloat());
        addCard(faces, socket, tip, spread, tile, tone, links);
    }

    private static void addCard(List<Face> faces, TopiaryMesh.Vec socket, TopiaryMesh.Vec tip, TopiaryMesh.Vec spread,
                                int tile, float tone, int links) {
        float u = (tile % 2) * 0.5f;
        float v = (tile / 2) * 0.5f;
        float lowU = u + 0.5f / 64.0f;
        float highU = u + 31.5f / 64.0f;
        float lowV = v + 0.5f / 64.0f;
        float highV = v + 31.5f / 64.0f;
        List<TopiaryMesh.Vertex> card = List.of(
            new TopiaryMesh.Vertex(socket.minus(spread), lowU, highV, tone * 0.91f),
            new TopiaryMesh.Vertex(socket.plus(spread), highU, highV, tone * 0.91f),
            new TopiaryMesh.Vertex(tip.plus(spread), highU, lowV, tone),
            new TopiaryMesh.Vertex(tip.minus(spread), lowU, lowV, tone)
        );
        if (links <= 15) {
            card = clipCard(clipCard(card, 0, (links & WEST) != 0 ? -LINK_OVERHANG : 0, true),
                0, (links & EAST) != 0 ? 1 + LINK_OVERHANG : 1, false);
            card = clipCard(clipCard(card, 2, (links & NORTH) != 0 ? -LINK_OVERHANG : 0, true),
                2, (links & SOUTH) != 0 ? 1 + LINK_OVERHANG : 1, false);
        }
        emitPolygon(faces, clipCard(card, 1, 0, true), true, true, -1);
    }

    static List<TopiaryMesh.Vertex> clipCard(List<TopiaryMesh.Vertex> input, int axis, float plane,
                                                     boolean keepHigher) {
        if (input.isEmpty()) {
            return input;
        }
        List<TopiaryMesh.Vertex> output = new ArrayList<>(input.size() + 1);
        TopiaryMesh.Vertex previous = input.get(input.size() - 1);
        float last = previous.component(axis) - plane;
        for (TopiaryMesh.Vertex vertex : input) {
            float distance = vertex.component(axis) - plane;
            if (distance * last < 0) {
                output.add(previous.interpolate(vertex, last / (last - distance), axis, plane));
            }
            if (keepHigher ? distance >= 0 : distance <= 0) {
                output.add(vertex);
            }
            previous = vertex;
            last = distance;
        }
        return output;
    }

    // Pull the outline towards the centreline. This also moves the subdivisions
    // of trimmed ends together without pinching the inside of a tight turn.
    private static Point spine(Point p, Profile shape) {
        int key = shape.key;
        if (key > 15) return HedgeDiagonal.spine(p, key, shape.rounded);
        boolean ns = (key & (NORTH | SOUTH)) != 0, ew = (key & (EAST | WEST)) != 0;
        float x = .5f, z = .5f;
        if (ns && ew && Integer.bitCount(key) == 2) {
            float cx = (key & EAST) != 0 ? 1 : 0, cz = (key & SOUTH) != 0 ? 1 : 0;
            float scale = .5f / (float) Math.hypot(p.x - cx, p.z - cz);
            x = cx + (p.x - cx) * scale;
            z = cz + (p.z - cz) * scale;
        } else if (ns && ew) {
            // Junction arms contract across their width, never along an open join.
            if (p.x < .25f || p.x > .75f) x = p.x < .25f ? 2 * p.x : 2 * p.x - 1;
            if (p.z < .25f || p.z > .75f) z = p.z < .25f ? 2 * p.z : 2 * p.z - 1;
        } else if (ns) {
            z = (key & (p.z < .5f ? NORTH : SOUTH)) == 0 ? .5f : p.z;
        } else if (ew) {
            x = (key & (p.x < .5f ? WEST : EAST)) == 0 ? .5f : p.x;
        }
        if ((shape.rounded & NORTH) != 0) z = Math.max(.25f, z);
        if ((shape.rounded & EAST) != 0) x = Math.min(.75f, x);
        if ((shape.rounded & SOUTH) != 0) z = Math.min(.75f, z);
        if ((shape.rounded & WEST) != 0) x = Math.max(.25f, x);
        return new Point(x, z);
    }

    private static void roundedRoof(List<Face> roof, List<List<Point>> patches, List<Edge> edges,
                                    Profile shape, float height, Foliage rim) {
        for (Edge edge : edges) {
            if (edge.port(shape.key) != 0) continue;
            Point a = edge.a, b = edge.b;
            Point ca = spine(a, shape), cb = spine(b, shape);
            Point ma = a.mix(ca, rim.mid / HALF_WIDTH), mb = b.mix(cb, rim.mid / HALF_WIDTH);
            Point ta = a.mix(ca, rim.radius / HALF_WIDTH), tb = b.mix(cb, rim.radius / HALF_WIDTH);
            TopiaryMesh.Vec n = edge.outward();
            float side = wallTone(n), mid = (side + 0.97f) * .5f;
            boolean alongX = projectsAlongX(n);
            // Use the same world-space projections as the wall and top respectively.
            roof.add(new Face(rimWall(a, height - rim.radius, side, alongX),
                rimWall(ma, height - rim.mid, mid, alongX), rimWall(mb, height - rim.mid, mid, alongX),
                rimWall(b, height - rim.radius, side, alongX), false, false, alongX ? 3 : 6));
            roof.add(new Face(rimTop(ma, height - rim.mid, mid), rimTop(ta, height, 0.97f),
                rimTop(tb, height, 0.97f), rimTop(mb, height - rim.mid, mid), false, false, 0));
        }
        for (List<Point> patch : patches) {
            List<TopiaryMesh.Vertex> vertices = new ArrayList<>(patch.size());
            for (int i = patch.size() - 1; i >= 0; i--) {
                Point p = patch.get(i);
                vertices.add(rimTop(p.mix(spine(p, shape), rim.radius / HALF_WIDTH), height, .97f));
            }
            emitPolygon(roof, vertices, false, false, 0);
        }
    }

    private static TopiaryMesh.Vertex rimTop(Point p, float y, float tone) {
        return new TopiaryMesh.Vertex(p.at(y), p.x, p.z, tone);
    }

    private static TopiaryMesh.Vertex rimWall(Point p, float y, float tone, boolean alongX) {
        return new TopiaryMesh.Vertex(p.at(y), alongX ? p.x : p.z, 1 - y, tone);
    }

    // At a change in height the taller wall shows through just above the ends of
    // the two curved shoulders. Fill those two slivers without closing a level join.
    private static void closeSteps(List<Face> faces, int mask, float height, Foliage rim) {
        for (HedgeDirection arm : HedgeDirection.ALL) {
            if ((mask & arm.bit) == 0) continue;
            boolean alongX = Math.abs(arm.dx) <= Math.abs(arm.dz);
            for (int sign = -1; sign <= 1; sign += 2) {
                float across = -sign * HALF_WIDTH;
                Point corner = HedgeDiagonal.end(arm, across);
                Point middle = HedgeDiagonal.end(arm, across + sign * rim.mid);
                Point end = HedgeDiagonal.end(arm, across + sign * rim.radius);
                var low = rimWall(corner, height - rim.radius, .80f, alongX);
                var top = rimWall(end, height, .80f, alongX);
                var high = rimWall(corner, height, .80f, alongX);
                var mid = rimWall(middle, height - rim.mid, .80f, alongX);
                // The outline is concave. Do not let the renderer choose the diagonal.
                int projection = alongX ? 3 : 6;
                faces.add(new Face(high, sign > 0 ? top : low, mid, mid, false, false, projection));
                var last = sign > 0 ? low : top;
                faces.add(new Face(high, mid, last, last, false, false, projection));
            }
        }
    }

    private static float wallTone(TopiaryMesh.Vec normal) {
        return 0.80f - 0.035f * normal.x() - 0.024f * normal.z();
    }

    private static boolean projectsAlongX(TopiaryMesh.Vec normal) {
        // Both halves of a 45° side must pick the same texture axis despite rounding.
        return Math.abs(normal.z()) + EPSILON >= Math.abs(normal.x());
    }

    private static void emitCap(List<Face> faces, List<List<Point>> patches, float y, boolean top, Layer layer) {
        for (List<Point> patch : patches) {
            List<TopiaryMesh.Vertex> vertices = new ArrayList<>(patch.size());
            for (Point point : patch) {
                vertices.add(texture(point.at(y), point.x, point.z, (top ? 0.97f : 0.69f) * layer.light, layer));
            }
            if (top) {
                Collections.reverse(vertices);
            }
            emitPolygon(faces, vertices, false, layer == Layer.INNER, layer.ordinal());
        }
    }

    private static void emitWall(List<Face> faces, Edge edge, float y0, float y1, Layer layer) {
        TopiaryMesh.Vec normal = edge.outward();
        boolean alongX = projectsAlongX(normal);
        float u0 = alongX ? edge.a.x : edge.a.z;
        float u1 = alongX ? edge.b.x : edge.b.z;
        float tone = wallTone(normal) * layer.light;
        faces.add(new Face(texture(edge.a.at(y0), u0, 1 - y0, tone, layer),
            texture(edge.a.at(y1), u0, 1 - y1, tone, layer),
            texture(edge.b.at(y1), u1, 1 - y1, tone, layer),
            texture(edge.b.at(y0), u1, 1 - y0, tone, layer), false, layer == Layer.INNER,
            (alongX ? 3 : 6) + layer.ordinal()));
    }

    private static TopiaryMesh.Vertex texture(TopiaryMesh.Vec position, float u, float v, float tone, Layer layer) {
        return switch (layer) {
            case OUTER -> new TopiaryMesh.Vertex(position, u, v, tone);
            case MIDDLE -> new TopiaryMesh.Vertex(position, 1 - v, u, tone);
            case INNER -> new TopiaryMesh.Vertex(position, v, 1 - u, tone);
        };
    }

    static void emitPolygon(List<Face> faces, List<TopiaryMesh.Vertex> vertices, boolean sprig, boolean doubleSided,
                                    int projection) {
        if (vertices.size() < 3) {
            return;
        }
        TopiaryMesh.Vertex first = vertices.get(0);
        if (vertices.size() == 4) {
            Face face = new Face(first, vertices.get(1), vertices.get(2), vertices.get(3), sprig, doubleSided, projection);
            if (face.normalVector().dot(face.normalVector()) > 0) {
                faces.add(face);
            }
            return;
        }
        for (int i = 1; i + 1 < vertices.size(); i++) {
            Face face = new Face(first, vertices.get(i), vertices.get(i + 1), vertices.get(i + 1), sprig, doubleSided, projection);
            if (face.normalVector().dot(face.normalVector()) > 0) {
                faces.add(face);
            }
        }
    }

    record Face(TopiaryMesh.Vertex a, TopiaryMesh.Vertex b, TopiaryMesh.Vertex c, TopiaryMesh.Vertex d,
                boolean sprig, boolean doubleSided, int projection) {
        TopiaryMesh.Vec normal() {
            return normalVector().normalized();
        }

        private TopiaryMesh.Vec normalVector() {
            return c.position().minus(a.position()).cross(d.position().minus(b.position()));
        }
    }

    record Geometry(List<Face> body, List<Face> roof, List<Face> bottom, List<Face> upperWalls, List<Face> lowerWalls,
                    List<Port> ports) {
    }

    record Profile(int key, int rounded) {
        Profile {
            rounded &= key;
        }
    }

    private record GeometryKey(int key, boolean tall, int roundedBase, int roundedTop, Foliage foliage) {
    }

    record Accents(List<Face> walls, List<Face> roof) {
    }

    record Port(List<Face> raised, List<Face> full, List<Face> upper, List<Face> lower) {
        Port freeze() {
            return new Port(List.copyOf(raised), List.copyOf(full), List.copyOf(upper), List.copyOf(lower));
        }
    }

    record Point(float x, float z) {
        Point rotate(int turns) {
            return switch (turns) {
                case 1 -> new Point(1 - z, x);
                case 2 -> new Point(1 - x, 1 - z);
                case 3 -> new Point(z, 1 - x);
                default -> this;
            };
        }

        TopiaryMesh.Vec at(float y) {
            return new TopiaryMesh.Vec(x, y, z);
        }

        Point mix(Point other, float delta) {
            return new Point(x + (other.x - x) * delta, z + (other.z - z) * delta);
        }
    }

    private record Edge(Point a, Point b) {
        float distance(Point p) {
            return (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x);
        }

        float length() {
            return (float) Math.hypot(b.x - a.x, b.z - a.z);
        }

        TopiaryMesh.Vec outward() {
            return new TopiaryMesh.Vec(b.z - a.z, 0, a.x - b.x).normalized();
        }

        int port(int key) {
            if (key > 15) return HedgeDiagonal.port(a, b, key);
            if (a.z == 0 && b.z == 0) return NORTH & key;
            if (a.x == 1 && b.x == 1) return EAST & key;
            if (a.z == 1 && b.z == 1) return SOUTH & key;
            if (a.x == 0 && b.x == 0) return WEST & key;
            return 0;
        }
    }

}
