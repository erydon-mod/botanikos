package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import static com.oliver.botanikos.BoxEdgingFootprint.*;

/** Cell-local foliage geometry. Ports are open ends, except for the exposed upper half of a height change. */
final class BoxEdgingMesh {
    static final int NO_CONTACT = -1;
    static final int REPEAT = 6;
    static final int PROJECTIONS = 18;
    private static final int X_STADIUM = 16;
    private static final int CURVE_STEPS = 14;
    private static final int END_STEPS = 10;
    private static final int FILLET_STEPS = 4;
    private static final float EPSILON = 0.000001f;
    private static final int[] SIDES = {NORTH, EAST, SOUTH, WEST};
    private static final Map<Integer, Geometry> GEOMETRIES = new ConcurrentHashMap<>();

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
        return mask == 0 && xAxis ? X_STADIUM : mask;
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
        int key = profileKey(mask, xAxis);
        Geometry geometry = geometry(key, tall, shorterNeighbors);
        List<Face> faces = new ArrayList<>(geometry.body);
        boolean upperJoin = tall && aboveProfile != NO_CONTACT;
        if (upperJoin) {
            faces.addAll(geometry.upperWalls);
        }
        if (tall && belowProfile != NO_CONTACT) {
            faces.addAll(geometry.lowerWalls);
        }
        faces.addAll(contact(key, tall, shorterNeighbors, aboveProfile, 0, true));
        faces.addAll(contact(key, tall, 0, belowProfile, belowShorterNeighbors, false));
        return seat(faces, layers, tall);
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
        int v = axis < 3 ? z : -y - (projection < 9 ? 1 : 0);
        return Math.floorMod(switch (axis % 3) {
            case 1 -> -v - 1;
            case 2 -> v;
            default -> u;
        }, REPEAT);
    }

    static int tileV(int projection, int x, int y, int z) {
        int axis = projection % 9;
        int u = axis < 6 ? x : z;
        int v = axis < 3 ? z : -y - (projection < 9 ? 1 : 0);
        return Math.floorMod(switch (axis % 3) {
            case 1 -> u;
            case 2 -> -u - 1;
            default -> v;
        }, REPEAT);
    }

    static Geometry geometry(int key, boolean tall) {
        return geometry(key, tall, 0);
    }

    static Geometry geometry(int key, boolean tall, int shorter) {
        int rounded = tall ? shorter & key & 15 : 0;
        int index = key * 32 + (tall ? 16 : 0) + rounded;
        return GEOMETRIES.computeIfAbsent(index, id -> createGeometry(key, tall, rounded));
    }

    static List<Face> contact(int key, boolean tall, int neighbor, boolean top) {
        return contact(key, tall, 0, neighbor, 0, top);
    }

    static List<Face> contact(int key, boolean tall, int shorter, int neighbor, int neighborShorter, boolean top) {
        Geometry geometry = geometry(key, tall, shorter);
        if (neighbor == NO_CONTACT) {
            return top ? geometry.roof : geometry.bottom;
        }
        if (key == neighbor && shorter == 0 && neighborShorter == 0) {
            return List.of();
        }
        float height = tall ? 1.0f : 0.5f;
        List<Face> cap = new ArrayList<>();
        for (Layer layer : Layer.values()) {
            List<List<Point>> owned = top ? roundedRoof(key, layer, shorter) : footprint(key, layer);
            List<List<Point>> covered = top ? footprint(neighbor, layer) : roundedRoof(neighbor, layer, neighborShorter);
            float y = top ? height - layer.inset : layer.inset;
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
                emitCap(cap, exposed, y, top, layer);
            }
        }
        if (top) {
            List<List<Point>> blocker = footprint(neighbor, Layer.OUTER);
            for (Accent accent : geometry.roofAccents) {
                if (!containsPoint(blocker, accent.root)) {
                    cap.addAll(accent.faces);
                }
            }
        }
        return List.copyOf(cap);
    }

    private static Geometry createGeometry(int key, boolean tall, int shorter) {
        float height = tall ? 1.0f : 0.5f;
        List<Face> body = new ArrayList<>();
        List<Face> roof = new ArrayList<>();
        List<Face> bottom = new ArrayList<>();
        List<Face> upperWalls = new ArrayList<>();
        List<Face> lowerWalls = new ArrayList<>();
        List<List<Face>> raised = new ArrayList<>(4);
        List<List<Face>> upperEnds = new ArrayList<>(4);
        for (int side = 0; side < 4; side++) {
            raised.add(new ArrayList<>());
            upperEnds.add(new ArrayList<>());
        }
        for (Layer layer : Layer.values()) {
            List<List<Point>> original = footprint(key, layer);
            List<List<Point>> patches = shorter == 0 ? original : subdividePorts(original, shorter);
            emitCap(roof, roundedRoof(patches, layer, shorter), height - layer.inset, true, layer);
            emitCap(bottom, original, layer.inset, false, layer);
            for (Edge edge : outline(patches)) {
                int port = edge.port();
                boolean roundedEnd = (shorter & port) != 0;
                Edge crownEdge = roundEdge(edge, layer, shorter, 1);
                if ((key & port) == 0) {
                    if (edge.equals(crownEdge)) {
                        emitWall(body, edge, layer.inset, height - layer.inset, layer);
                    } else {
                        emitWall(body, edge, layer.inset, 0.5f - layer.inset, layer);
                        emitFillet(body, edge, layer, shorter);
                    }
                    if (tall && layer.inset > 0) {
                        emitWall(upperWalls, crownEdge, height - layer.inset, height, layer);
                        emitWall(lowerWalls, edge, 0, layer.inset, layer);
                    }
                } else if (roundedEnd) {
                    emitFillet(body, edge, layer, shorter);
                    if (layer.inset > 0) {
                        emitWall(upperWalls, crownEdge, height - layer.inset, height, layer);
                    }
                } else if (tall) {
                    int side = Integer.numberOfTrailingZeros(port);
                    emitWall(raised.get(side), edge, 0.5f - layer.inset,
                        height - layer.inset, layer);
                    if (layer.inset > 0) {
                        emitWall(upperEnds.get(side), edge, height - layer.inset, height, layer);
                    }
                }
            }
        }
        List<List<Point>> outer = footprint(key, Layer.OUTER);
        List<Face> sideAccents = new ArrayList<>();
        List<Accent> roofAccents = addAccents(sideAccents, outer, key, height);
        if (shorter != 0) {
            sideAccents.replaceAll(face -> roundAccent(face, shorter));
            roofAccents = roofAccents.stream().map(accent -> new Accent(
                roundPoint(accent.root, Layer.OUTER, shorter, 1),
                accent.faces.stream().map(face -> roundAccent(face, shorter)).toList())).toList();
        }
        body.addAll(sideAccents);
        for (Accent accent : roofAccents) {
            roof.addAll(accent.faces);
        }
        return new Geometry(List.copyOf(body), List.copyOf(roof), List.copyOf(bottom), List.copyOf(upperWalls),
            List.copyOf(lowerWalls), raised.stream().map(List::copyOf).toList(),
            upperEnds.stream().map(List::copyOf).toList(), roofAccents);
    }

    private static List<List<Point>> roundedRoof(int key, Layer layer, int shorter) {
        List<List<Point>> original = footprint(key, layer);
        return shorter == 0 ? original : roundedRoof(subdividePorts(original, shorter), layer, shorter);
    }

    private static List<List<Point>> roundedRoof(List<List<Point>> patches, Layer layer, int shorter) {
        if (shorter == 0) {
            return patches;
        }
        return patches.stream().map(patch -> patch.stream()
            .map(p -> roundPoint(p, layer, shorter, 1)).toList()).filter(patch -> area(patch) > EPSILON).toList();
    }

    private static List<List<Point>> subdividePorts(List<List<Point>> patches, int shorter) {
        List<List<Point>> result = new ArrayList<>();
        for (List<Point> patch : patches) {
            List<Point> perimeter = new ArrayList<>();
            float x = 0;
            float z = 0;
            for (int i = 0; i < patch.size(); i++) {
                Point a = patch.get(i);
                Point b = patch.get((i + 1) % patch.size());
                x += a.x;
                z += a.z;
                perimeter.add(a);
                if ((new Edge(a, b).port() & shorter) != 0) {
                    for (int j = 1; j < END_STEPS; j++) {
                        perimeter.add(a.mix(b, (float) j / END_STEPS));
                    }
                }
            }
            if (perimeter.size() == patch.size()) {
                result.add(patch);
                continue;
            }
            Point center = new Point(x / patch.size(), z / patch.size());
            for (int i = 0; i < perimeter.size(); i++) {
                result.add(List.of(center, perimeter.get(i), perimeter.get((i + 1) % perimeter.size())));
            }
        }
        return result;
    }

    private static void emitFillet(List<Face> faces, Edge edge, Layer layer, int shorter) {
        Edge lower = edge;
        float start = 0.5f - layer.inset;
        for (int step = 1; step <= FILLET_STEPS; step++) {
            float fraction = (float) step / FILLET_STEPS;
            Edge upper = roundEdge(edge, layer, shorter, fraction);
            emitWall(faces, lower, upper, edge, start + (step - 1) * (0.5f / FILLET_STEPS), start + fraction * 0.5f, layer);
            lower = upper;
        }
    }

    private static Edge roundEdge(Edge edge, Layer layer, int shorter, float height) {
        return shorter == 0 ? edge : new Edge(roundPoint(edge.a, layer, shorter, height),
            roundPoint(edge.b, layer, shorter, height));
    }

    private static Point roundPoint(Point p, Layer layer, int shorter, float height) {
        float easing = height * height * (3 - 2 * height);
        float crossX = retreat(p.x, layer);
        float crossZ = retreat(p.z, layer);
        float dz = ((shorter & NORTH) != 0 ? nearEnd(p.z) * crossX : 0)
            - ((shorter & SOUTH) != 0 ? nearEnd(1 - p.z) * crossX : 0);
        float dx = ((shorter & WEST) != 0 ? nearEnd(p.x) * crossZ : 0)
            - ((shorter & EAST) != 0 ? nearEnd(1 - p.x) * crossZ : 0);
        return new Point(p.x + easing * dx, p.z + easing * dz);
    }

    private static float nearEnd(float distance) {
        return Math.max(0, 1 - distance * 4);
    }

    private static float retreat(float across, Layer layer) {
        float width = HALF_WIDTH - layer.inset;
        float offset = across - 0.5f;
        return Math.min(0.242f, HALF_WIDTH - (float) Math.sqrt(Math.max(0, width * width - offset * offset)));
    }

    private static Face roundAccent(Face face, int shorter) {
        return new Face(roundAccent(face.a, shorter), roundAccent(face.b, shorter), roundAccent(face.c, shorter),
            roundAccent(face.d, shorter), face.sprig, face.doubleSided, face.projection);
    }

    private static TopiaryMesh.Vertex roundAccent(TopiaryMesh.Vertex vertex, int shorter) {
        TopiaryMesh.Vec p = vertex.position();
        Point rounded = roundPoint(new Point(p.x(), p.z()), Layer.OUTER, shorter,
            Math.max(0, Math.min(1, 2 * p.y() - 1)));
        return new TopiaryMesh.Vertex(rounded.at(p.y()), vertex.u(), vertex.v(), vertex.tone());
    }

    static List<Face> seat(List<Face> faces, int layers, boolean tall) {
        if (layers == 8) {
            return List.copyOf(faces);
        }
        float offset = (layers - 8) * 0.125f;
        List<Face> result = new ArrayList<>(faces.size());
        for (Face face : faces) {
            List<TopiaryMesh.Vertex> vertices = List.of(seat(face.a, offset, tall), seat(face.b, offset, tall),
                seat(face.c, offset, tall), seat(face.d, offset, tall));
            if (face.sprig || face.projection < 3) {
                emitPolygon(result, vertices, face.sprig, face.doubleSided, face.projection);
            } else {
                seatWall(result, vertices, face);
            }
        }
        return List.copyOf(result);
    }

    private static TopiaryMesh.Vertex seat(TopiaryMesh.Vertex vertex, float offset, boolean tall) {
        TopiaryMesh.Vec p = vertex.position();
        float y = p.y() + (tall && p.y() > 0.5f ? offset * (2 - 2 * p.y()) : offset);
        return new TopiaryMesh.Vertex(p.withComponent(1, y), vertex.u(), vertex.v(), vertex.tone());
    }

    private static void seatWall(List<Face> faces, List<TopiaryMesh.Vertex> vertices, Face face) {
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (TopiaryMesh.Vertex vertex : vertices) {
            low = Math.min(low, vertex.position().y());
            high = Math.max(high, vertex.position().y());
        }
        if (low < 0 && high > 0 && vertices.size() == 4) {
            seatWall(faces, List.of(vertices.get(0), vertices.get(1), vertices.get(2)), face);
            seatWall(faces, List.of(vertices.get(0), vertices.get(2), vertices.get(3)), face);
        } else if (low < 0 && high > 0) {
            seatWallPage(faces, clipCard(vertices, 1, 0, false), face, true);
            seatWallPage(faces, clipCard(vertices, 1, 0, true), face, false);
        } else {
            seatWallPage(faces, vertices, face, high <= 0);
        }
    }

    private static void seatWallPage(List<Face> faces, List<TopiaryMesh.Vertex> vertices, Face face, boolean below) {
        Layer layer = Layer.values()[face.projection % 3];
        List<TopiaryMesh.Vertex> projected = new ArrayList<>(vertices.size());
        for (TopiaryMesh.Vertex vertex : vertices) {
            float u = switch (layer) {
                case OUTER -> vertex.u();
                case MIDDLE -> vertex.v();
                case INNER -> 1 - vertex.v();
            };
            float v = (below ? 0 : 1) - vertex.position().y();
            projected.add(texture(vertex.position(), u, v, vertex.tone(), layer));
        }
        emitPolygon(faces, projected, false, face.doubleSided, face.projection + (below ? 9 : 0));
    }

    private static List<List<Point>> footprint(int key, Layer layer) {
        int mask = key & 15;
        float width = HALF_WIDTH - layer.inset;
        float low = 0.5f - width;
        float high = 0.5f + width;
        int count = Integer.bitCount(mask);
        List<List<Point>> patches = new ArrayList<>();
        if (count == 0) {
            addCappedRun(patches, width, 0.25f, 0.75f, true);
            return rotate(patches, key == X_STADIUM ? 1 : 0);
        }
        if (count == 1) {
            addCappedRun(patches, width, 0, 0.5f, false);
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

    private static List<Point> rectangle(float x0, float z0, float x1, float z1) {
        return List.of(new Point(x0, z0), new Point(x1, z0), new Point(x1, z1), new Point(x0, z1));
    }

    private static void addCappedRun(List<List<Point>> patches, float width, float north, float south, boolean bothCaps) {
        float low = 0.5f - width;
        float high = 0.5f + width;
        // Halves meet the radial edges of the fans exactly, leaving no mismatched interior edges.
        patches.add(rectangle(low, north, 0.5f, south));
        patches.add(rectangle(0.5f, north, high, south));
        addCapFan(patches, south, width, false);
        if (bothCaps) {
            addCapFan(patches, north, width, true);
        }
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

    private static List<Edge> outline(List<List<Point>> patches) {
        Map<Edge, Edge> boundaries = new LinkedHashMap<>();
        for (List<Point> patch : patches) {
            for (int i = 0; i < patch.size(); i++) {
                Edge edge = new Edge(patch.get(i), patch.get((i + 1) % patch.size()));
                if (boundaries.remove(new Edge(edge.b, edge.a)) == null) {
                    boundaries.put(edge, edge);
                }
            }
        }
        return List.copyOf(boundaries.values());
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
                result.add(previous.mix(next, previousDistance / (previousDistance - distance)));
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

    private static List<Accent> addAccents(List<Face> body, List<List<Point>> outer, int key, float height) {
        Random random = new Random(0xB02683F1L + key * 31L + Math.round(height * 2));
        List<Edge> walls = outline(outer).stream().filter(edge -> (key & edge.port()) == 0).toList();
        float length = 0;
        for (Edge wall : walls) {
            length += wall.length();
        }
        int wallShoots = Math.round(length * height * 13.0f);
        Edge wall = walls.get(0);
        int wallIndex = 0;
        float offset = 0;
        for (int i = 0; i < wallShoots; i++) {
            float distance = (i + 0.15f + 0.7f * random.nextFloat()) * length / wallShoots;
            while (wallIndex < walls.size() - 1 && distance > offset + wall.length()) {
                offset += wall.length();
                wall = walls.get(++wallIndex);
            }
            Point point = wall.a.mix(wall.b, (distance - offset) / wall.length());
            float y = 0.075f + random.nextFloat() * (height - 0.13f);
            addPair(body, point.at(y), wall.outward(), 0.82f, random);
        }
        float roofArea = 0;
        for (List<Point> patch : outer) {
            roofArea += area(patch);
        }
        int roofShoots = Math.round(roofArea * 21.0f);
        List<Accent> roof = new ArrayList<>(roofShoots);
        for (int i = 0; i < roofShoots; i++) {
            Point point;
            do {
                point = new Point(random.nextFloat(), random.nextFloat());
            } while (!containsPoint(outer, point));
            List<Face> leaves = new ArrayList<>();
            addPair(leaves, point.at(height), new TopiaryMesh.Vec(0, 1, 0), 0.96f, random);
            roof.add(new Accent(point, List.copyOf(leaves)));
        }
        return List.copyOf(roof);
    }

    private static void addPair(List<Face> faces, TopiaryMesh.Vec root, TopiaryMesh.Vec normal,
                                float light, Random random) {
        TopiaryMesh.Vec tangent = normal.y() > 0.5f ? new TopiaryMesh.Vec(1, 0, 0) :
            new TopiaryMesh.Vec(-normal.z(), 0, normal.x());
        TopiaryMesh.Vec cross = normal.cross(tangent);
        double turn = Math.PI * 2 * random.nextFloat();
        TopiaryMesh.Vec across = tangent.scale((float) Math.cos(turn)).plus(cross.scale((float) Math.sin(turn)));
        TopiaryMesh.Vec stem = normal.cross(across);
        for (int side = -1; side <= 1; side += 2) {
            TopiaryMesh.Vec growth = across.scale(side).plus(stem.scale(0.18f + 0.34f * random.nextFloat())).normalized();
            TopiaryMesh.Vec socket = root.minus(normal.scale(0.011f)).plus(growth.scale(0.007f));
            TopiaryMesh.Vec tip = root.plus(growth.scale(0.108f + 0.055f * random.nextFloat()))
                .plus(normal.scale(0.025f + 0.017f * random.nextFloat()));
            TopiaryMesh.Vec blade = tip.minus(socket).normalized();
            TopiaryMesh.Vec width = normal.cross(blade).normalized();
            double roll = (random.nextFloat() - 0.5f) * 1.25;
            TopiaryMesh.Vec spread = width.scale((float) Math.cos(roll))
                .plus(blade.cross(width).scale((float) Math.sin(roll))).scale(0.038f + 0.014f * random.nextFloat());
            int tile = random.nextInt(4);
            float u = (tile % 2) * 0.5f;
            float v = (tile / 2) * 0.5f;
            float lowU = u + 0.5f / 64.0f;
            float highU = u + 31.5f / 64.0f;
            float lowV = v + 0.5f / 64.0f;
            float highV = v + 31.5f / 64.0f;
            float tone = light * (0.94f + 0.06f * random.nextFloat());
            List<TopiaryMesh.Vertex> card = List.of(
                new TopiaryMesh.Vertex(socket.minus(spread), lowU, highV, tone * 0.91f),
                new TopiaryMesh.Vertex(socket.plus(spread), highU, highV, tone * 0.91f),
                new TopiaryMesh.Vertex(tip.plus(spread), highU, lowV, tone),
                new TopiaryMesh.Vertex(tip.minus(spread), lowU, lowV, tone)
            );
            card = clipCard(clipCard(card, 0, 0, true), 0, 1, false);
            card = clipCard(clipCard(card, 2, 0, true), 2, 1, false);
            emitPolygon(faces, clipCard(card, 1, 0, true), true, true, -1);
        }
    }

    private static List<TopiaryMesh.Vertex> clipCard(List<TopiaryMesh.Vertex> input, int axis, float plane,
                                                     boolean keepHigher) {
        if (input.isEmpty()) {
            return input;
        }
        List<TopiaryMesh.Vertex> output = new ArrayList<>(input.size() + 1);
        TopiaryMesh.Vertex previous = input.get(input.size() - 1);
        float last = previous.position().component(axis) - plane;
        for (TopiaryMesh.Vertex vertex : input) {
            float distance = vertex.position().component(axis) - plane;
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
        emitWall(faces, edge, edge, edge, y0, y1, layer);
    }

    private static void emitWall(List<Face> faces, Edge lower, Edge upper, Edge reference,
                                 float y0, float y1, Layer layer) {
        TopiaryMesh.Vec normal = reference.outward();
        boolean alongX = Math.abs(normal.z()) >= Math.abs(normal.x());
        float tone = (0.80f - 0.035f * normal.x() - 0.024f * normal.z()) * layer.light;
        faces.add(new Face(texture(lower.a.at(y0), alongX ? lower.a.x : lower.a.z, 1 - y0, tone, layer),
            texture(upper.a.at(y1), alongX ? upper.a.x : upper.a.z, 1 - y1, tone, layer),
            texture(upper.b.at(y1), alongX ? upper.b.x : upper.b.z, 1 - y1, tone, layer),
            texture(lower.b.at(y0), alongX ? lower.b.x : lower.b.z, 1 - y0, tone, layer), false, layer == Layer.INNER,
            (alongX ? 3 : 6) + layer.ordinal()));
    }

    private static TopiaryMesh.Vertex texture(TopiaryMesh.Vec position, float u, float v, float tone, Layer layer) {
        return switch (layer) {
            case OUTER -> new TopiaryMesh.Vertex(position, u, v, tone);
            case MIDDLE -> new TopiaryMesh.Vertex(position, 1 - v, u, tone);
            case INNER -> new TopiaryMesh.Vertex(position, v, 1 - u, tone);
        };
    }

    private static void emitPolygon(List<Face> faces, List<TopiaryMesh.Vertex> vertices, boolean sprig, boolean doubleSided,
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
                    List<List<Face>> raisedEnds, List<List<Face>> upperEnds, List<Accent> roofAccents) {
    }

    private record Point(float x, float z) {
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

        int port() {
            if (a.z == 0 && b.z == 0) return NORTH;
            if (a.x == 1 && b.x == 1) return EAST;
            if (a.z == 1 && b.z == 1) return SOUTH;
            if (a.x == 0 && b.x == 0) return WEST;
            return 0;
        }
    }

    private record Accent(Point root, List<Face> faces) {
    }
}
