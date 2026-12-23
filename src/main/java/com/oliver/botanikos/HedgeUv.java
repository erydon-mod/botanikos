package com.oliver.botanikos;

import com.oliver.botanikos.BoxEdgingMesh.Face;
import com.oliver.botanikos.TopiaryMesh.Vertex;

import java.util.ArrayList;
import java.util.List;

/** Keep overhanging hedge faces within a single atlas tile after the layer's UV rotation. */
final class HedgeUv {
    static final int BASE_PROJECTIONS = 27;

    private HedgeUv() {
    }

    static int shiftU(int projection) {
        return signed(projection / BASE_PROJECTIONS % 3);
    }

    static int shiftV(int projection) {
        return signed(projection / (3 * BASE_PROJECTIONS));
    }

    private static int signed(int digit) {
        return digit == 2 ? -1 : digit;
    }

    static List<Face> split(List<Face> faces) {
        List<Face> result = null;
        for (int i = 0; i < faces.size(); i++) {
            Face face = faces.get(i);
            if (face.sprig() || local(face.a()) && local(face.b()) && local(face.c()) && local(face.d())) {
                if (result != null) {
                    result.add(face);
                }
                continue;
            }
            if (result == null) {
                result = new ArrayList<>(faces.size());
                result.addAll(faces.subList(0, i));
            }
            List<Vertex> polygon = face.c().equals(face.d()) ? List.of(face.a(), face.b(), face.c())
                : List.of(face.a(), face.b(), face.c(), face.d());
            splitAxis(result, face, polygon, 3, 0);
        }
        return result == null ? faces : List.copyOf(result);
    }

    private static boolean local(Vertex vertex) {
        return vertex.u() >= 0 && vertex.u() <= 1 && vertex.v() >= 0 && vertex.v() <= 1;
    }

    private static void splitAxis(List<Face> result, Face face, List<Vertex> polygon, int axis, int du) {
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (Vertex vertex : polygon) {
            low = Math.min(low, vertex.component(axis));
            high = Math.max(high, vertex.component(axis));
        }
        // A face touching a seam without crossing it belongs to just one tile.
        int first = low < 0 ? -1 : low >= 1 && high > 1 ? 1 : 0;
        int last = high > 1 ? 1 : high <= 0 && low < 0 ? -1 : 0;
        for (int tile = first; tile <= last; tile++) {
            List<Vertex> piece = polygon;
            if (tile > first) {
                piece = BoxEdgingMesh.clipCard(piece, axis, tile, true);
            }
            if (tile < last) {
                piece = BoxEdgingMesh.clipCard(piece, axis, tile + 1, false);
            }
            if (piece.size() < 3) {
                continue;
            }
            if (axis == 3) {
                splitAxis(result, face, piece, 4, tile);
            } else {
                emit(result, face, piece, du, tile);
            }
        }
    }

    private static void emit(List<Face> result, Face face, List<Vertex> piece, int du, int dv) {
        int projection = face.projection();
        if (du != 0 || dv != 0) {
            List<Vertex> local = new ArrayList<>(piece.size());
            for (Vertex vertex : piece) {
                local.add(new Vertex(vertex.position(), vertex.u() - du, vertex.v() - dv, vertex.tone()));
            }
            piece = local;
            projection += BASE_PROJECTIONS * (Math.floorMod(du, 3) + 3 * Math.floorMod(dv, 3));
        }
        BoxEdgingMesh.emitPolygon(result, piece, false, face.doubleSided(), projection);
    }
}
