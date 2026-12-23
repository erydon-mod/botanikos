package com.oliver.botanikos;

import static com.oliver.botanikos.BoxEdgingFootprint.*;

/** One signed nibble per side, in eighths of a block. A join takes half the rise on each side. */
record HedgeSlope(int mask, long rise, int lowerMask, long lowerRise, boolean stretch) {
    static final HedgeSlope FLAT = new HedgeSlope(0, 0, 0, 0, false);

    static HedgeSlope of(int mask, long rise, int below, long belowRise, boolean stretch) {
        if ((rise | belowRise) == 0 && !stretch) return FLAT;
        return new HedgeSlope(mask, rise, below, belowRise, stretch);
    }

    static int pack(int north, int east, int south, int west) {
        return (north & 15) | (east & 15) << 4 | (south & 15) << 8 | (west & 15) << 12;
    }

    private static int delta(long packed, int side) {
        return (int) (packed << (60 - 4 * side) >> 60);
    }

    float height(float x, float y, float z, float offset) {
        if (this == FLAT) return y + offset;
        float top = tilt(mask, rise, x, z);
        if (y < .5f) {
            // The foot goes into the high bank, never above the low bank. Between stacked
            // pieces follow the rim below, including where a branch ends partway up.
            float foot = lowerMask < 0 ? Math.min(0, top * 2)
                : lowerRise == rise && lowerMask == mask ? top : tilt(lowerMask, lowerRise, x, z);
            return Math.max(-1, y + offset + foot + 2 * y * (top - foot));
        }
        // Older stacks can still have a full-height upper piece on a sunken base.
        return y + (offset + top) * (stretch ? 2 - 2 * y : 1);
    }

    private static float tilt(int mask, long rise, float x, float z) {
        if (rise == 0) return 0;
        if (mask > 15) {
            // Each arm owns half the distance to its neighbour. Measure along
            // its axis, so all points across the open end land at the same Y.
            float best = 0, height = 0;
            for (int arms = mask; arms != 0; arms &= arms - 1) {
                int index = Integer.numberOfTrailingZeros(arms);
                HedgeDirection arm = HedgeDirection.ALL[index];
                float along = (x - .5f) * arm.ux + (z - .5f) * arm.uz;
                if (along > best) {
                    best = along;
                    height = delta(rise, index) * Math.min(1, along / arm.length) / 16;
                }
            }
            return height;
        }
        x = Math.max(0, Math.min(1, x));
        z = Math.max(0, Math.min(1, z));
        int n = delta(rise, 0), e = delta(rise, 1), s = delta(rise, 2), w = delta(rise, 3);
        // Straight runs use one uninterrupted roof quad. Interpolate between its two ends.
        if (mask == (EAST | WEST)) return (w + (e - w) * x) / 16;
        if (mask == (NORTH | SOUTH)) return (n + (s - n) * z) / 16;
        if (Integer.bitCount(mask) == 2) {
            // Across a bend the two radii must reach the same height at either end.
            float dx = (mask & EAST) != 0 ? 1 - x : x;
            float dz = (mask & SOUTH) != 0 ? 1 - z : z;
            return ((n + s) * dx + (w + e) * dz) / (16 * Math.max(.001f, dx + dz));
        }
        // Leave the centre of junctions and the round end of a terminal piece level.
        float scale = Integer.bitCount(mask) == 1 ? 2 : 4;
        return (n * Math.max(0, 1 - scale * z) + e * Math.max(0, 1 - scale * (1 - x))
            + s * Math.max(0, 1 - scale * (1 - z)) + w * Math.max(0, 1 - scale * x)) / 16;
    }
}
