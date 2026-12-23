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
        if (below < 0 || belowShorter == 0) return profile;
        if ((profile | below) <= 15) return profile | below;
        // Only the low neighbours need to carry a rounded shoulder up a tier.
        // A new, nearer branch upstairs takes precedence over that shoulder.
        int result = profile;
        for (int bits = belowShorter & ~profile; bits != 0; bits &= bits - 1) {
            HedgeDirection cap = HedgeDirection.ALL[Integer.numberOfTrailingZeros(bits)];
            boolean room = true;
            for (int arms = profile; arms != 0; arms &= arms - 1) {
                HedgeDirection arm = HedgeDirection.ALL[Integer.numberOfTrailingZeros(arms)];
                // The inside edges must meet before the rounded end begins.
                float dot = arm.ux * cap.ux + arm.uz * cap.uz;
                float roomAlong = Math.min(cap.length - HALF_WIDTH, arm.length);
                if (HALF_WIDTH * HALF_WIDTH * (1 + dot) >= roomAlong * roomAlong * (1 - dot)) {
                    room = false;
                    break;
                }
            }
            if (room) result |= cap.bit;
        }
        return result;
    }

    static boolean contains(int mask, boolean xAxis, float x, float z, float halfWidth) {
        if (x < 0.0f || x > 1.0f || z < 0.0f || z > 1.0f) {
            return false;
        }
        if (mask == 0) {
            return distanceSquared(x - 0.5f, z - 0.5f) <= halfWidth * halfWidth;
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
        if (mask > 15) {
            float dx = x - .5f, dz = z - .5f;
            if (distanceSquared(dx, dz) <= halfWidth * halfWidth) return true;
            for (int arms = mask; arms != 0; arms &= arms - 1) {
                HedgeDirection arm = HedgeDirection.ALL[Integer.numberOfTrailingZeros(arms)];
                float along = dx * arm.ux + dz * arm.uz;
                if (along < 0 || along > arm.length) continue;
                float across = dz * arm.ux - dx * arm.uz;
                if (Math.abs(across) <= halfWidth && ((roundedPorts & arm.bit) == 0
                        || insideCap(arm.length - along, across + .5f, halfWidth))) return true;
            }
            return false;
        }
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
