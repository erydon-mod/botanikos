package com.oliver.botanikos;

/** Clockwise groups of four. Opposite arms differ by bit 1 of their index. */
enum HedgeDirection {
    N(0, -1, 0), E(1, 0, 0), S(0, 1, 0), W(-1, 0, 0),
    NE(1, -1, N.bit | E.bit), SE(1, 1, S.bit | E.bit),
    SW(-1, 1, S.bit | W.bit), NW(-1, -1, N.bit | W.bit),
    NNE(1, -2, NE.closer | NE.bit), ESE(2, 1, SE.closer | SE.bit),
    SSW(-1, 2, SW.closer | SW.bit), WNW(-2, -1, NW.closer | NW.bit),
    NNW(-1, -2, NW.closer | NW.bit), ENE(2, -1, NE.closer | NE.bit),
    SSE(1, 2, SE.closer | SE.bit), WSW(-2, 1, SW.closer | SW.bit);

    static final HedgeDirection[] ALL = values();
    final int dx, dz, bit, closer;
    final float length, ux, uz;

    HedgeDirection(int dx, int dz, int closer) {
        this.dx = dx;
        this.dz = dz;
        this.bit = 1 << ordinal();
        this.closer = closer;
        float distance = (float) Math.hypot(dx, dz);
        this.length = distance / 2;
        this.ux = dx / distance;
        this.uz = dz / distance;
    }
}
