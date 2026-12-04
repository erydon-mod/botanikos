package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

final class LawnSlopeSurface {
    static final int MASK_COUNT = 256;
    static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final float[] EDGE_BREAKS = {0.0f, LawnSlope.INSET, 1.0f - LawnSlope.INSET, 1.0f};
    // Corner order follows an upward-facing quad.
    private static final int[] CORNER_BITS = {LawnSlope.NW, LawnSlope.SW, LawnSlope.SE, LawnSlope.NE};
    private static final int[] CORNER_EDGES = {LawnSlope.NORTH | LawnSlope.WEST, LawnSlope.SOUTH | LawnSlope.WEST,
        LawnSlope.SOUTH | LawnSlope.EAST, LawnSlope.NORTH | LawnSlope.EAST};
    private static final List<List<TurfPatch>> TURF = buildTurf();

    private LawnSlopeSurface() {
    }

    static int sideBit(Direction side) {
        return switch (side) {
            case NORTH -> LawnSlope.NORTH;
            case EAST -> LawnSlope.EAST;
            case SOUTH -> LawnSlope.SOUTH;
            case WEST -> LawnSlope.WEST;
            default -> 0;
        };
    }

    static boolean hasGeometry(int mask) {
        return !TURF.get(mask).isEmpty();
    }

    static boolean cutsUnderside(int mask, float height) {
        if (height != LawnSlope.STEP_HEIGHT) {
            return false;
        }
        for (int edges : CORNER_EDGES) {
            if ((mask & edges) == edges) {
                return true;
            }
        }
        return false;
    }

    static boolean variesFromFlat(int mask, Direction side) {
        int touchingCorners = switch (side) {
            case NORTH -> LawnSlope.NW | LawnSlope.NE;
            case EAST -> LawnSlope.NE | LawnSlope.SE;
            case SOUTH -> LawnSlope.SE | LawnSlope.SW;
            case WEST -> LawnSlope.SW | LawnSlope.NW;
            default -> 0;
        };
        int affectingEdges = 15 & ~sideBit(side.getOpposite());
        return (mask & (affectingEdges | touchingCorners)) != 0;
    }

    static void emitTop(QuadEmitter emitter, BakedQuad source, RenderMaterial material,
                        int mask, float height, TopUv uv) {
        for (TurfPatch patch : TURF.get(mask)) {
            if (!patch.hasThickness(height)) {
                continue;
            }
            emitter.fromVanilla(source, material, null);
            emitter.nominalFace(Direction.UP);
            for (int vertex = 0; vertex < 4; vertex++) {
                Point point = patch.points().get(vertex);
                emitter.pos(vertex, point.x(), height - point.drop(), point.z());
                emitter.uv(vertex, uv.u(point.x(), point.z()), uv.v(point.x(), point.z()));
                emitter.normal(vertex, patch.normalX(), patch.normalY(), patch.normalZ());
            }
            emitter.emit();
        }
    }

    static void emitBottom(QuadEmitter emitter, BakedQuad source, RenderMaterial material, int mask, float height) {
        emitter.fromVanilla(source, material, Direction.DOWN);
        float[] uv = new float[8];
        for (int vertex = 0; vertex < 4; vertex++) {
            int corner = (emitter.x(vertex) > 0.5f ? 1 : 0) | (emitter.z(vertex) > 0.5f ? 2 : 0);
            uv[corner * 2] = emitter.u(vertex);
            uv[corner * 2 + 1] = emitter.v(vertex);
        }
        for (TurfPatch patch : TURF.get(mask)) {
            if (!patch.hasThickness(height)) {
                continue;
            }
            emitter.fromVanilla(source, material, Direction.DOWN);
            emitter.nominalFace(Direction.DOWN);
            for (int vertex = 0; vertex < 4; vertex++) {
                // Swap each adjacent pair to reverse winding and keep any repeated triangle corner last.
                Point point = patch.points().get(vertex ^ 1);
                emitter.pos(vertex, point.x(), 0.0f, point.z());
                emitter.uv(vertex, bottomUv(uv, 0, point), bottomUv(uv, 1, point));
                emitter.normal(vertex, 0.0f, -1.0f, 0.0f);
            }
            emitter.emit();
        }
    }

    private static float bottomUv(float[] uv, int coordinate, Point point) {
        float north = MathHelper.lerp(point.x(), uv[coordinate], uv[coordinate + 2]);
        float south = MathHelper.lerp(point.x(), uv[coordinate + 4], uv[coordinate + 6]);
        return MathHelper.lerp(point.z(), north, south);
    }

    static void emitSide(QuadEmitter emitter, BakedQuad source, RenderMaterial material, Direction side,
                         float height, int mask, float neighborHeight, int neighborMask, float offset) {
        emitter.fromVanilla(source, material, null);
        boolean alongX = side.getAxis() == Direction.Axis.Z;
        float u0 = 0.0f;
        float u1 = 0.0f;
        float vBottom = 0.0f;
        float vTop = 0.0f;
        for (int vertex = 0; vertex < 4; vertex++) {
            float along = alongX ? emitter.x(vertex) : emitter.z(vertex);
            if (along < 0.5f) {
                u0 = emitter.u(vertex);
            } else {
                u1 = emitter.u(vertex);
            }
            if (emitter.y(vertex) < height * 0.5f) {
                vBottom = emitter.v(vertex);
            } else {
                vTop = emitter.v(vertex);
            }
        }

        for (int segment = 0; segment < EDGE_BREAKS.length - 1; segment++) {
            float start = EDGE_BREAKS[segment];
            float end = EDGE_BREAKS[segment + 1];
            float upperStart = height - edgeDrop(mask, side, start);
            float upperEnd = height - edgeDrop(mask, side, end);
            float lowerStart = Math.max(0.0f, neighborHeight - edgeDrop(neighborMask, side.getOpposite(), start));
            float lowerEnd = Math.max(0.0f, neighborHeight - edgeDrop(neighborMask, side.getOpposite(), end));
            float startThickness = upperStart - lowerStart;
            float endThickness = upperEnd - lowerEnd;
            if (startThickness <= 0.0f && endThickness <= 0.0f) {
                continue;
            }
            if (startThickness < 0.0f || endThickness < 0.0f) {
                float crossing = startThickness / (startThickness - endThickness);
                float along = MathHelper.lerp(crossing, start, end);
                float crossingY = MathHelper.lerp(crossing, upperStart, upperEnd);
                if (startThickness < 0.0f) {
                    start = along;
                    upperStart = lowerStart = crossingY;
                } else {
                    end = along;
                    upperEnd = lowerEnd = crossingY;
                }
            }

            float uStart = MathHelper.lerp(start, u0, u1);
            float uEnd = MathHelper.lerp(end, u0, u1);
            float vStart = upperStart == 0.0f ? vTop : MathHelper.lerp(lowerStart / upperStart, vBottom, vTop);
            float vEnd = upperEnd == 0.0f ? vTop : MathHelper.lerp(lowerEnd / upperEnd, vBottom, vTop);
            emitter.fromVanilla(source, material, null);
            emitter.nominalFace(side);
            int first = side == Direction.NORTH || side == Direction.EAST ? 1 : 0;
            int second = 1 - first;
            sideVertex(emitter, first, side, start, lowerStart, offset, uStart, vStart);
            sideVertex(emitter, second, side, end, lowerEnd, offset, uEnd, vEnd);
            sideVertex(emitter, 3 - first, side, start, upperStart, offset, uStart, vTop);
            sideVertex(emitter, 3 - second, side, end, upperEnd, offset, uEnd, vTop);
            emitter.emit();
        }
    }

    private static void sideVertex(QuadEmitter emitter, int vertex, Direction side, float along,
                                   float height, float offset, float u, float v) {
        float x = switch (side) {
            case NORTH, SOUTH -> along;
            case EAST -> 1.0f + offset;
            case WEST -> -offset;
            default -> throw new IllegalArgumentException("Expected a horizontal side");
        };
        float z = switch (side) {
            case EAST, WEST -> along;
            case SOUTH -> 1.0f + offset;
            case NORTH -> -offset;
            default -> throw new IllegalArgumentException("Expected a horizontal side");
        };
        emitter.pos(vertex, x, height, z);
        emitter.uv(vertex, u, v);
        emitter.normal(vertex, side.getOffsetX(), 0.0f, side.getOffsetZ());
    }

    private static float edgeDrop(int mask, Direction side, float along) {
        return switch (side) {
            case NORTH -> LawnSlope.drop(mask, along, 0.0f);
            case EAST -> LawnSlope.drop(mask, 1.0f, along);
            case SOUTH -> LawnSlope.drop(mask, along, 1.0f);
            case WEST -> LawnSlope.drop(mask, 0.0f, along);
            default -> 0.0f;
        };
    }

    private static List<List<TurfPatch>> buildTurf() {
        List<List<TurfPatch>> allMasks = new ArrayList<>(MASK_COUNT);
        for (int mask = 0; mask < MASK_COUNT; mask++) {
            allMasks.add(validMask(mask) ? bakeTurf(mask) : List.of());
        }
        return List.copyOf(allMasks);
    }

    private static boolean validMask(int mask) {
        for (int corner = 0; corner < CORNER_BITS.length; corner++) {
            if ((mask & CORNER_BITS[corner]) != 0 && (mask & CORNER_EDGES[corner]) != 0) {
                return false;
            }
        }
        return true;
    }

    private static List<TurfPatch> bakeTurf(int mask) {
        float[] xs = cuts((mask & (LawnSlope.WEST | LawnSlope.NW | LawnSlope.SW)) != 0,
            (mask & (LawnSlope.EAST | LawnSlope.NE | LawnSlope.SE)) != 0);
        float[] zs = cuts((mask & (LawnSlope.NORTH | LawnSlope.NW | LawnSlope.NE)) != 0,
            (mask & (LawnSlope.SOUTH | LawnSlope.SW | LawnSlope.SE)) != 0);
        Point[][] points = new Point[xs.length][zs.length];
        for (int x = 0; x < xs.length; x++) {
            for (int z = 0; z < zs.length; z++) {
                points[x][z] = new Point(xs[x], zs[z], LawnSlope.drop(mask, xs[x], zs[z]));
            }
        }
        List<TurfPatch> patches = new ArrayList<>();
        for (int x = 0; x < xs.length - 1; x++) {
            for (int z = 0; z < zs.length - 1; z++) {
                Point[] cell = {points[x][z], points[x][z + 1], points[x + 1][z + 1], points[x + 1][z]};
                int corner = cutCorner(mask, xs[x], xs[x + 1], zs[z], zs[z + 1]);
                if (corner < 0) {
                    patches.add(patch(cell[0], cell[1], cell[2], cell[3]));
                } else {
                    Point tip = cell[corner];
                    Point next = cell[(corner + 1) & 3];
                    Point far = cell[(corner + 2) & 3];
                    Point previous = cell[(corner + 3) & 3];
                    patches.add(patch(tip, next, previous, previous));
                    patches.add(patch(far, previous, next, next));
                }
            }
        }
        return List.copyOf(patches);
    }

    private static float[] cuts(boolean low, boolean high) {
        if (low) {
            return high ? EDGE_BREAKS : new float[] {0, LawnSlope.INSET, 1};
        }
        return high ? new float[] {0, 1.0f - LawnSlope.INSET, 1} : new float[] {0, 1};
    }

    private static int cutCorner(int mask, float x0, float x1, float z0, float z1) {
        int corner;
        if (x1 == LawnSlope.INSET && z1 == LawnSlope.INSET) {
            corner = 0;
        } else if (x1 == LawnSlope.INSET && z0 == 1.0f - LawnSlope.INSET) {
            corner = 1;
        } else if (x0 == 1.0f - LawnSlope.INSET && z0 == 1.0f - LawnSlope.INSET) {
            corner = 2;
        } else if (x0 == 1.0f - LawnSlope.INSET && z1 == LawnSlope.INSET) {
            corner = 3;
        } else {
            return -1;
        }
        int edges = CORNER_EDGES[corner];
        return (mask & CORNER_BITS[corner]) != 0 || (mask & edges) == edges ? corner : -1;
    }

    private static TurfPatch patch(Point a, Point b, Point c, Point d) {
        float abX = b.x() - a.x();
        float abY = a.drop() - b.drop();
        float abZ = b.z() - a.z();
        float acX = c.x() - a.x();
        float acY = a.drop() - c.drop();
        float acZ = c.z() - a.z();
        float nx = abY * acZ - abZ * acY;
        float ny = abZ * acX - abX * acZ;
        float nz = abX * acY - abY * acX;
        float scale = 1.0f / MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
        float minimumDrop = Math.min(Math.min(a.drop(), b.drop()), Math.min(c.drop(), d.drop()));
        return new TurfPatch(List.of(a, b, c, d), nx * scale, ny * scale, nz * scale, minimumDrop);
    }

    record TopUv(boolean swapAxes, float uNear, float uFar, float vNear, float vFar) {
        float u(float x, float z) {
            return MathHelper.lerp(swapAxes ? z : x, uNear, uFar);
        }

        float v(float x, float z) {
            return MathHelper.lerp(swapAxes ? x : z, vNear, vFar);
        }
    }

    private record Point(float x, float z, float drop) {
    }

    private record TurfPatch(List<Point> points, float normalX, float normalY, float normalZ, float minimumDrop) {
        boolean hasThickness(float height) {
            return height > minimumDrop;
        }
    }

}
