package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

final class LawnSlopeSurface {
    static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    // Leave a real 1/256-block turf skin above the underside throughout a one-layer grade.
    private static final float THIN_LAYER_DROP_SCALE = (LawnSlope.STEP_HEIGHT - 1.0f / 256.0f) / LawnSlope.STEP_HEIGHT;
    private static final float[] EDGE_BREAKS = {0.0f, LawnSlope.INSET, 1.0f - LawnSlope.INSET, 1.0f};
    // Corner order follows an upward-facing quad.
    private static final int[] CORNER_BITS = {LawnSlope.NW, LawnSlope.SW, LawnSlope.SE, LawnSlope.NE};
    private static final int[] CORNER_EDGES = {LawnSlope.NORTH | LawnSlope.WEST, LawnSlope.SOUTH | LawnSlope.WEST,
        LawnSlope.SOUTH | LawnSlope.EAST, LawnSlope.NORTH | LawnSlope.EAST};
    // Three positions per side/tip, shared by every height, facing, tile and render thread.
    // Only encountered profiles allocate patches. No world or atlas references are retained.
    private static final int[] TRITS = tritIndices();
    private static final AtomicReferenceArray<TurfPatch[]> TURF = new AtomicReferenceArray<>(6561);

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

    static float dropScale(float height) {
        return height == LawnSlope.STEP_HEIGHT ? THIN_LAYER_DROP_SCALE : 1.0f;
    }

    static boolean variesFromFlat(int mask, Direction side) {
        int touchingCorners = switch (side) {
            case NORTH -> LawnSlope.NW | LawnSlope.NE;
            case EAST -> LawnSlope.NE | LawnSlope.SE;
            case SOUTH -> LawnSlope.SE | LawnSlope.SW;
            case WEST -> LawnSlope.SW | LawnSlope.NW;
            default -> 0;
        };
        return ((mask | (mask >>> 8)) & (sideBit(side) | touchingCorners)) != 0;
    }

    static void emitTop(QuadEmitter emitter, BakedQuad source, RenderMaterial material,
                        int mask, float height, TopUv uv) {
        float scale = dropScale(height);
        for (TurfPatch patch : patches(mask)) {
            Normal normal = scale == 1.0f ? patch.normal() : patch.thinLayerNormal();
            emitter.fromVanilla(source, material, null);
            emitter.nominalFace(Direction.UP);
            for (int vertex = 0; vertex < 4; vertex++) {
                Point point = patch.points()[vertex];
                emitter.pos(vertex, point.x(), height + point.offset(scale), point.z());
                emitter.uv(vertex, uv.u(point.x(), point.z()), uv.v(point.x(), point.z()));
                emitter.normal(vertex, normal.x(), normal.y(), normal.z());
            }
            emitter.emit();
        }
    }

    static void emitSide(QuadEmitter emitter, BakedQuad source, RenderMaterial material, Direction side,
                         float height, int mask, float neighborHeight, int neighborMask, float offset) {
        emitter.fromVanilla(source, material, null);
        boolean alongX = side.getAxis() == Direction.Axis.Z;
        float scale = dropScale(height);
        float neighborScale = dropScale(neighborHeight);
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

        // A straight exposed rim needs just one quad, regardless of drop height.
        int stride = levelEdge(mask, side) && levelEdge(neighborMask, side.getOpposite()) ? 3 : 1;
        for (int segment = 0; segment < EDGE_BREAKS.length - 1; segment += stride) {
            float start = EDGE_BREAKS[segment];
            float end = EDGE_BREAKS[segment + stride];
            float upperStart = height + edgeOffset(mask, side, start, scale);
            float upperEnd = height + edgeOffset(mask, side, end, scale);
            float lowerStart = Math.max(0.0f, neighborHeight + edgeOffset(neighborMask, side.getOpposite(), start, neighborScale));
            float lowerEnd = Math.max(0.0f, neighborHeight + edgeOffset(neighborMask, side.getOpposite(), end, neighborScale));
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

    private static boolean levelEdge(int mask, Direction side) {
        if (mask == 0) {
            return true;
        }
        float middle = LawnSlope.offset(mask, sideBit(side), 1);
        return edgeOffset(mask, side, 0, 1) == middle && edgeOffset(mask, side, 1, 1) == middle;
    }

    private static float edgeOffset(int mask, Direction side, float along, float downScale) {
        if (mask == 0) {
            return 0;
        }
        if (along != 0 && along != 1) {
            return LawnSlope.offset(mask, sideBit(side), downScale);
        }
        int bit = switch (side) {
            case NORTH -> along == 0 ? LawnSlope.NW : LawnSlope.NE;
            case EAST -> along == 0 ? LawnSlope.NE : LawnSlope.SE;
            case SOUTH -> along == 0 ? LawnSlope.SW : LawnSlope.SE;
            case WEST -> along == 0 ? LawnSlope.NW : LawnSlope.SW;
            default -> throw new IllegalArgumentException("Expected a horizontal side");
        };
        return LawnSlope.offset(mask, bit, downScale);
    }

    private static int[] tritIndices() {
        int[] indices = new int[256];
        for (int i = 1; i < indices.length; i++) {
            indices[i] = 3 * indices[i >>> 1] + (i & 1);
        }
        return indices;
    }

    private static TurfPatch[] patches(int mask) {
        int index = TRITS[mask & 255] + 2 * TRITS[mask >>> 8];
        TurfPatch[] patches = TURF.get(index);
        if (patches == null) {
            patches = bakeTurf(mask);
            TURF.compareAndSet(index, null, patches);
        }
        return patches;
    }

    private static boolean needsCut(int mask, int edge, int start, int startEdge, int end, int endEdge) {
        return LawnSlope.offset(mask, edge, 1) != 0
            || LawnSlope.offset(mask, start, 1) != LawnSlope.offset(mask, startEdge, 1)
            || LawnSlope.offset(mask, end, 1) != LawnSlope.offset(mask, endEdge, 1);
    }

    private static TurfPatch[] bakeTurf(int mask) {
        float[] xs = cuts(
            needsCut(mask, LawnSlope.WEST, LawnSlope.NW, LawnSlope.NORTH, LawnSlope.SW, LawnSlope.SOUTH),
            needsCut(mask, LawnSlope.EAST, LawnSlope.NE, LawnSlope.NORTH, LawnSlope.SE, LawnSlope.SOUTH));
        float[] zs = cuts(
            needsCut(mask, LawnSlope.NORTH, LawnSlope.NW, LawnSlope.WEST, LawnSlope.NE, LawnSlope.EAST),
            needsCut(mask, LawnSlope.SOUTH, LawnSlope.SW, LawnSlope.WEST, LawnSlope.SE, LawnSlope.EAST));
        Point[][] points = new Point[xs.length][zs.length];
        for (int x = 0; x < xs.length; x++) {
            for (int z = 0; z < zs.length; z++) {
                points[x][z] = new Point(xs[x], zs[z], LawnSlope.offsetAt(mask, xs[x], zs[z], 1));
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
        return patches.toArray(TurfPatch[]::new);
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
        int first = Integer.lowestOneBit(edges);
        // A thin layer scales only its downward bevel. Split opposing ramps too.
        float left = LawnSlope.offset(mask, first, 1);
        float right = LawnSlope.offset(mask, edges ^ first, 1);
        boolean split = (left != 0 && right != 0) || LawnSlope.offset(mask, CORNER_BITS[corner], 1) != left + right;
        return split ? corner : -1;
    }

    private static TurfPatch patch(Point a, Point b, Point c, Point d) {
        return new TurfPatch(new Point[] {a, b, c, d}, normal(a, b, c, 1), normal(a, b, c, THIN_LAYER_DROP_SCALE));
    }

    private static Normal normal(Point a, Point b, Point c, float downScale) {
        float abX = b.x() - a.x();
        float abY = b.offset(downScale) - a.offset(downScale);
        float abZ = b.z() - a.z();
        float acX = c.x() - a.x();
        float acY = c.offset(downScale) - a.offset(downScale);
        float acZ = c.z() - a.z();
        return unitNormal(abY * acZ - abZ * acY, abZ * acX - abX * acZ, abX * acY - abY * acX);
    }

    private static Normal unitNormal(float x, float y, float z) {
        float inverseLength = 1.0f / MathHelper.sqrt(x * x + y * y + z * z);
        return new Normal(x * inverseLength, y * inverseLength, z * inverseLength);
    }

    record TopUv(boolean swapAxes, float uNear, float uFar, float vNear, float vFar) {
        float u(float x, float z) {
            return MathHelper.lerp(swapAxes ? z : x, uNear, uFar);
        }

        float v(float x, float z) {
            return MathHelper.lerp(swapAxes ? x : z, vNear, vFar);
        }
    }

    private record Point(float x, float z, float offset) {
        float offset(float downScale) {
            return offset < 0 ? offset * downScale : offset;
        }
    }

    private record TurfPatch(Point[] points, Normal normal, Normal thinLayerNormal) {
    }

    private record Normal(float x, float y, float z) {
    }

}
