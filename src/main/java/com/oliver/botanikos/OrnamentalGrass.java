package com.oliver.botanikos;

/** Shared dimensions and position-based appearance for ornamental grasses and lavender. */
public enum OrnamentalGrass {
    PAMPAS("pampas_grass", 2.40f),
    FOUNTAIN("dark_fountain_grass", 2.88f),
    MISCANTHUS("pink_miscanthus", 2.75f),
    REED("feather_reed_grass", 1.50f),
    WHITE_LAVENDER("lavender_white", 2.00f),
    LILAC_LAVENDER("lavender_lilac", 2.00f);

    public static final int VARIANTS = 6;
    private static final int POOL_SIZE = VARIANTS / 2;
    private final String path;
    private final float mediumWidth;

    OrnamentalGrass(String path, float mediumWidth) {
        this.path = path;
        this.mediumWidth = mediumWidth;
    }

    public String path() {
        return path;
    }

    public boolean isLavender() {
        return this == WHITE_LAVENDER || this == LILAC_LAVENDER;
    }

    public float height(int size) {
        return isLavender() ? (size + 1) * 0.5f : size + 0.5f;
    }

    public float width(int size) {
        return mediumWidth * (height(size) / height(2));
    }

    /**
     * Synapheia's staggered_random rule with two pools of three plant models.
     * Adjacent anchors always draw from opposite pools, even across chunk borders.
     */
    public int variant(int x, int y, int z) {
        int pool = (x ^ y ^ z) & 1;
        int hash = x * 0x8da6b343 ^ y * 0xd8163841 ^ z * 0xcb1ab31f;
        hash = (hash ^ (hash >>> 16)) * 0x7feb352d;
        hash = (hash ^ (hash >>> 15)) * 0x846ca68b;
        hash ^= hash >>> 16;
        return pool * POOL_SIZE + Integer.remainderUnsigned(hash, POOL_SIZE);
    }
}
