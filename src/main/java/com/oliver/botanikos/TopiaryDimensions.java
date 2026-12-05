package com.oliver.botanikos;

final class TopiaryDimensions {
    static final float CROWN_SIDE_INSET = 0.038f;
    static final float CROWN_TOP_INSET = 0.043f;
    static final float STEM_EXTENSION = 0.125f;

    private TopiaryDimensions() {
    }

    static float anchorHorizontalOffset(int size) {
        return (1 - size) * 0.5f;
    }

    static float anchorVerticalOffset(int layers) {
        return PlantingSurface.verticalOffset(layers);
    }

    static float crownClearance(int size) {
        return switch (size) {
            case 1 -> 0.136f;
            case 2 -> 0.194f;
            default -> 0.228f;
        };
    }

    static float stemBaseRadius(int size) {
        return 0.036f + 0.022f * size;
    }

    static float stemTop(int size) {
        return crownClearance(size) + 0.18f + 0.065f * size;
    }
}
