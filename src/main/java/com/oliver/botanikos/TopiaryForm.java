package com.oliver.botanikos;

import java.util.Locale;

/** The renderer and the selection outline use the same profile, from the stem up. */
enum TopiaryForm {
    BALL, BEEHIVE, CONE;

    String blockPath(String species) {
        return "topiary_" + name().toLowerCase(Locale.ROOT) + "_" + species;
    }

    float radius(int size) {
        float height = size - TopiaryDimensions.CROWN_TOP_INSET - TopiaryDimensions.crownClearance(size);
        return switch (this) {
            case BALL -> size * 0.5f - TopiaryDimensions.CROWN_SIDE_INSET;
            case BEEHIVE -> height * 0.422f;
            case CONE -> height * 0.300f;
        };
    }

    // Heights and radii are fractions of the crown, independent of the short stem.
    float profile(float h) {
        if (this == BALL) {
            return (float) Math.sqrt(4 * h * (1 - h));
        }
        boolean hive = this == BEEHIVE;
        float waist = hive ? 0.165f : 0.115f;
        if (h < waist) {
            // A quarter ellipse rolls the sides under into the flat underside.
            float t = 1 - h / waist;
            float foot = hive ? 0.54f : 0.60f;
            return foot + (1 - foot) * (float) Math.sqrt(1 - t * t);
        }
        float shoulder = hive ? 0.70f : 0.90f;
        float neck = hive ? 0.775f : 0.255f;
        if (h < shoulder) {
            float t = (h - waist) / (shoulder - waist);
            // A gently curved beehive, or a straight taper eased into the rolled foot.
            float taper = hive ? t * (float) Math.sqrt(t) : (t < 0.10f ? 5 * t * t : t - 0.05f) / 0.95f;
            return 1 - (1 - neck) * taper;
        }
        // Match the slope at the shoulder, then turn smoothly over the crown.
        float t = (h - shoulder) / (1 - shoulder);
        return neck * (float) Math.sqrt((1 - t) * (1 + (hive ? 0.51f : 0.22f) * t));
    }
}
