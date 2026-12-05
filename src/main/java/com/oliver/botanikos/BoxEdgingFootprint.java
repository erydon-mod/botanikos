package com.oliver.botanikos;

final class BoxEdgingFootprint {
    static final int NORTH = 1;
    static final int EAST = 2;
    static final int SOUTH = 4;
    static final int WEST = 8;
    static final float HALF_WIDTH = 0.25f;

    private BoxEdgingFootprint() {
    }

    static int stepProfile(int profile, int below, int belowShorter) {
        return below >= 0 && belowShorter != 0 ? (profile | below) & 15 : profile;
    }

    static boolean contains(int mask, boolean xAxis, float x, float z, float halfWidth) {
        if (x < 0.0f || x > 1.0f || z < 0.0f || z > 1.0f) {
            return false;
        }
        if (mask == 0) {
            float along = xAxis ? x : z;
            float across = xAxis ? z : x;
            float capCenter = Math.max(0.25f, Math.min(0.75f, along));
            return distanceSquared(along - capCenter, across - 0.5f) <= halfWidth * halfWidth;
        }
        if (Integer.bitCount(mask) == 2 && (mask & (NORTH | SOUTH)) != 0 && (mask & (EAST | WEST)) != 0) {
            float fromCorner = distanceSquared(x - ((mask & EAST) == 0 ? 0.0f : 1.0f),
                z - ((mask & SOUTH) == 0 ? 0.0f : 1.0f));
            float innerRadius = 0.5f - halfWidth;
            float outerRadius = 0.5f + halfWidth;
            return fromCorner >= innerRadius * innerRadius && fromCorner <= outerRadius * outerRadius;
        }

        float dx = x - 0.5f;
        float dz = z - 0.5f;
        return distanceSquared(dx, dz) <= halfWidth * halfWidth
            || Math.abs(dx) <= halfWidth && (mask & (dz < 0.0f ? NORTH : SOUTH)) != 0
            || Math.abs(dz) <= halfWidth && (mask & (dx < 0.0f ? WEST : EAST)) != 0;
    }

    static boolean contains(int mask, boolean xAxis, float x, float z, float halfWidth, int roundedPorts) {
        return contains(mask, xAxis, x, z, halfWidth)
            && ((roundedPorts & NORTH) == 0 || insideCap(z, x, halfWidth))
            && ((roundedPorts & EAST) == 0 || insideCap(1.0f - x, z, halfWidth))
            && ((roundedPorts & SOUTH) == 0 || insideCap(1.0f - z, x, halfWidth))
            && ((roundedPorts & WEST) == 0 || insideCap(x, z, halfWidth));
    }

    private static boolean insideCap(float inward, float across, float halfWidth) {
        return inward >= HALF_WIDTH
            || distanceSquared(inward - HALF_WIDTH, across - 0.5f) <= halfWidth * halfWidth;
    }

    private static float distanceSquared(float x, float z) {
        return x * x + z * z;
    }
}
