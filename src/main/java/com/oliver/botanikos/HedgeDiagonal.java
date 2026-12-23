package com.oliver.botanikos;

import com.oliver.botanikos.BoxEdgingMesh.Point;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.oliver.botanikos.BoxEdgingFootprint.HALF_WIDTH;

/** A single continuous outline for a hedge with one or more diagonal arms. */
final class HedgeDiagonal {
    private static final Point CENTRE = new Point(.5f, .5f);
    private static final int HALF_CIRCLE = 14;
    private static final float EPSILON = .000001f;

    private HedgeDiagonal() {
    }

    private static double angle(HedgeDirection arm) {
        return Math.atan2(arm.dz, arm.dx);
    }

    static List<List<Point>> patches(int mask, int rounded, float radius) {
        List<HedgeDirection> arms = new ArrayList<>(Integer.bitCount(mask));
        for (HedgeDirection arm : HedgeDirection.ALL) {
            if ((mask & arm.bit) != 0) arms.add(arm);
        }
        arms.sort(Comparator.comparingDouble(HedgeDiagonal::angle));
        List<Point> ring = new ArrayList<>();
        for (int i = 0; i < arms.size(); i++) {
            HedgeDirection a = arms.get(i), b = arms.get((i + 1) % arms.size());
            if ((rounded & a.bit) == 0) {
                ring.add(end(a, -radius));
                ring.add(end(a, radius));
            } else {
                for (int j = 0; j <= HALF_CIRCLE; j++) {
                    double q = j * Math.PI / HALF_CIRCLE;
                    ring.add(point(a, a.length - HALF_WIDTH + radius * (float) Math.sin(q),
                        -radius * (float) Math.cos(q)));
                }
            }
            double gap = angle(b) - angle(a);
            if (gap <= 0) gap += 2 * Math.PI;
            if (gap < Math.PI - EPSILON) {
                // The two inside edges meet on the bisector. Opposite arms
                // instead share the point exactly abreast of the block centre.
                float scale = radius / (float) Math.sin(gap);
                ring.add(new Point(.5f + (a.ux + b.ux) * scale, .5f + (a.uz + b.uz) * scale));
            } else {
                int steps = (int) Math.ceil((gap - Math.PI) * HALF_CIRCLE / Math.PI);
                ring.add(point(a, 0, radius));
                for (int j = 1; j < steps; j++) {
                    double q = angle(a) + Math.PI / 2 + (gap - Math.PI) * j / steps;
                    ring.add(new Point(.5f + radius * (float) Math.cos(q), .5f + radius * (float) Math.sin(q)));
                }
                if (gap > Math.PI + EPSILON) ring.add(point(b, 0, -radius));
            }
        }
        // A rounded cardinal end can touch the very next mitre. Share the
        // vertex in that case so there is no zero-length wall between them.
        for (int i = ring.size() - 1; i >= 0; i--) {
            Point a = ring.get(i), b = ring.get((i + 1) % ring.size());
            if (Math.abs(a.x() - b.x()) < EPSILON && Math.abs(a.z() - b.z()) < EPSILON) ring.remove(i);
        }
        // Shared radial edges cancel exactly. The remaining edges are the walls
        // and the open joins, and each triangle can also be clipped against a stack.
        List<List<Point>> patches = new ArrayList<>(ring.size());
        Point previous = ring.get(ring.size() - 1);
        for (Point next : ring) {
            patches.add(List.of(CENTRE, previous, next));
            previous = next;
        }
        return patches;
    }

    private static Point point(HedgeDirection arm, float along, float across) {
        return new Point(.5f + arm.ux * along - arm.uz * across, .5f + arm.uz * along + arm.ux * across);
    }

    static Point end(HedgeDirection arm, float across) {
        return new Point(.5f + .5f * arm.dx - arm.uz * across, .5f + .5f * arm.dz + arm.ux * across);
    }

    private static float along(Point p, HedgeDirection arm) {
        return (p.x() - .5f) * arm.ux + (p.z() - .5f) * arm.uz;
    }

    static int port(Point a, Point b, int mask) {
        for (int bits = mask; bits != 0; bits &= bits - 1) {
            HedgeDirection arm = HedgeDirection.ALL[Integer.numberOfTrailingZeros(bits)];
            if (Math.abs(along(a, arm) - arm.length) < EPSILON
                && Math.abs(along(b, arm) - arm.length) < EPSILON) return arm.bit;
        }
        return 0;
    }

    static Point spine(Point p, int mask, int rounded) {
        HedgeDirection nearest = null;
        float best = 0;
        for (int bits = mask; bits != 0; bits &= bits - 1) {
            HedgeDirection arm = HedgeDirection.ALL[Integer.numberOfTrailingZeros(bits)];
            float distance = along(p, arm);
            if (distance > best + EPSILON) {
                nearest = arm;
                best = distance;
            } else if (Math.abs(distance - best) <= EPSILON) {
                nearest = null; // Move a mitred corner inwards on both axes.
            }
        }
        if (nearest == null) return CENTRE;
        float limit = nearest.length - ((nearest.bit & rounded) == 0 ? 0 : HALF_WIDTH);
        return point(nearest, Math.min(best, limit), 0);
    }
}
