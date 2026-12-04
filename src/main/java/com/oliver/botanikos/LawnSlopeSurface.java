package com.oliver.botanikos;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

final class LawnSlopeSurface {
    static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final float[] EDGE_BREAKS = {0.0f, LawnSlope.INSET, 1.0f - LawnSlope.INSET, 1.0f};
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

    static boolean variesFromFlat(int mask, Direction side) {
        return (mask & ~sideBit(side.getOpposite())) != 0;
    }

    static void emitTop(QuadEmitter emitter, BakedQuad source, RenderMaterial material,
                        int mask, float height, TopUv uv) {
        for (TurfPatch patch : TURF.get(mask)) {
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
        List<List<TurfPatch>> allMasks = new ArrayList<>(16);
        float drop = LawnSlope.STEP_HEIGHT;
        Point[] outer = {new Point(0, 0, drop), new Point(0, 1, drop), new Point(1, 1, drop), new Point(1, 0, drop)};
        float pitch = drop / LawnSlope.INSET;
        float normalY = 1.0f / MathHelper.sqrt(1.0f + pitch * pitch);
        for (int mask = 0; mask < 16; mask++) {
            float west = (mask & LawnSlope.WEST) != 0 ? LawnSlope.INSET : 0.0f;
            float east = (mask & LawnSlope.EAST) != 0 ? 1.0f - LawnSlope.INSET : 1.0f;
            float north = (mask & LawnSlope.NORTH) != 0 ? LawnSlope.INSET : 0.0f;
            float south = (mask & LawnSlope.SOUTH) != 0 ? 1.0f - LawnSlope.INSET : 1.0f;
            Point[] inner = {
                new Point(west, north, 0), new Point(west, south, 0),
                new Point(east, south, 0), new Point(east, north, 0)
            };
            List<TurfPatch> patches = new ArrayList<>(5);
            for (int edge = 0; edge < SIDES.length; edge++) {
                Direction side = SIDES[edge];
                if ((mask & sideBit(side)) == 0) {
                    continue;
                }
                // Adjacent grades meet along the line from their shared outer corner to the plateau corner.
                int start = 3 - edge;
                int end = (start + 1) % 4;
                patches.add(new TurfPatch(List.of(outer[start], outer[end], inner[end], inner[start]),
                    side.getOffsetX() * pitch * normalY, normalY, side.getOffsetZ() * pitch * normalY));
            }
            patches.add(new TurfPatch(List.of(inner), 0.0f, 1.0f, 0.0f));
            allMasks.add(List.copyOf(patches));
        }
        return List.copyOf(allMasks);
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

    private record TurfPatch(List<Point> points, float normalX, float normalY, float normalZ) {
    }

}
