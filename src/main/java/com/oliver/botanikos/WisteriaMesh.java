package com.oliver.botanikos;

import com.oliver.botanikos.TopiaryMesh.Vec;
import com.oliver.botanikos.TopiaryMesh.Vertex;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The branches meet at shared anchor points. Free leaf sprays and flowers overlap the next span. */
final class WisteriaMesh {
    static final int SIDES = 15, UP = 16, DOWN = 32;
    private static final int NORTH_SOUTH = 1 | 4, EAST_WEST = 2 | 8;
    static final String BARK = "wisteria_bark", LEAVES = "wisteria_leaves";
    static final String SPRAY = "wisteria_spray", FLOWERS = "wisteria_flowers";
    static final String WHITE_FLOWERS = "wisteria_flowers_white";
    static final float WALL_SHIFT = .33f;
    private static final Vec[] OUT = {
        new Vec(0, 0, -1), new Vec(1, 0, 0), new Vec(0, 0, 1), new Vec(-1, 0, 0)
    };
    private static final float FORK = .735f;
    private static final float[] FLOWER_LENGTHS = {.40f, .73f, 1.08f};
    private static final int[] FLOWER_SEQUENCE = {0, 1, 2, 1};
    private static final Vec CENTRE = new Vec(.5f, FORK, .5f);
    private final List<Face> faces = new ArrayList<>();
    private final Random random;
    private final int solid;
    private final float grain;

    private WisteriaMesh(int variant, int solid) {
        random = new Random(0x71a9db11L + variant * 0x9e3779b9L);
        this.solid = solid;
        grain = jitter(.185f);
    }

    static int variant(int x, int y, int z) {
        int h = x * 0x1f1f1f1f ^ y * 0x85ebca6b ^ z * 0x9e3779b9;
        h = (h ^ h >>> 16) * 0x7feb352d;
        h = (h ^ h >>> 15) * 0x846ca68b;
        return (h ^ h >>> 16) & 31;
    }

    static List<Face> build(int links, int solid, boolean canopy, int variant) {
        return build(links, solid, canopy, variant, solid & SIDES, solid & SIDES, 8);
    }

    static List<Face> build(int links, int solid, boolean canopy, int variant,
                            int bottomWall, int topWall, int layers) {
        return build(links, solid, canopy, variant, bottomWall, topWall, layers, 0);
    }

    static List<Face> build(int links, int solid, boolean canopy, int variant,
                            int bottomWall, int topWall, int layers, int tiers) {
        WisteriaMesh vine = new WisteriaMesh(variant, solid);
        vine.grow(links, canopy, bottomWall, topWall, layers);
        if (canopy) {
            vine.canopy(links, tiers);
        }
        return vine.faces;
    }

    static Vec wallOffset(int mask) {
        float east = ((mask >> 1 & 1) - (mask >> 3 & 1)) * WALL_SHIFT;
        float south = ((mask >> 2 & 1) - (mask & 1)) * WALL_SHIFT;
        return new Vec(east, 0, south);
    }

    private void grow(int links, boolean canopy, int bottomWall, int topWall, int layers) {
        boolean rooted = rooted(links, solid);
        boolean climbs = ((links | solid) & UP) != 0;
        Vec wall = wallOffset(solid);
        Vec hub = CENTRE.offset(jitter(.029f), jitter(.045f), jitter(.029f)).plus(wall);
        Vec head = new Vec(.5f, 1, .5f).plus(wallOffset(topWall));
        if (rooted) {
            Vec bend = new Vec(.5f + jitter(.029f), .35f, .5f + jitter(.029f)).plus(wall);
            boolean fork = canopy && (links & DOWN) != 0 && (links & SIDES) != 0;
            if (fork) {
                // Offset successive forks along the run instead of lining up a row of vertical posts.
                bend = bend.offset(forkLean(links, EAST_WEST), 0, forkLean(links, NORTH_SOUTH));
            }
            Vec foot = new Vec(.5f, 0, .5f).plus(wallOffset(bottomWall));
            // Extend just the roots to meet a low layer. Boughs stay aligned with neighbouring spans.
            float radius = (solid & DOWN) == 0 ? .084f : layers == 8 ? .127f : .092f;
            if (layers < 8) {
                Vec base = foot.offset(0, (layers - 8) * .125f, 0);
                stem(base, .127f, foot, radius);
                tube(base.offset(.09f, 0, -.03f), .037f, foot.offset(.085f, 0, 0), .036f, 1, 4);
            }
            float waist = fork ? .042f : .078f;
            stem(foot, radius, bend, waist);
            stem(bend, waist, hub, .072f);
            // A second woody vine wraps the trunk and splices back into it at a fork.
            Vec strand = foot.offset(.085f, 0, 0);
            Vec next = bend.offset(.035f, -.16f, -.092f);
            tube(strand, .036f, next, .039f, 1, 4);
            strand = bend.offset(-.094f, .063f, -.023f);
            tube(next, .039f, strand, .033f, 1, 4);
            next = hub.offset(-.025f, -.08f, .092f);
            tube(strand, .033f, next, .041f, 1, 4);
            strand = climbs ? head.offset(.085f, 0, 0) : hub.offset(.044f, .022f, 0);
            tube(next, .041f, strand, .036f, 1, 4);
            if (!canopy && (solid & SIDES) != SIDES) {
                sideShoot(bend, wall);
            } else if (fork && (links & SIDES) != SIDES) {
                // Loose side shoots break up the gap between two flowering tiers.
                for (int i = 0; i < 4; i++) {
                    if (((solid | links) & 1 << i) == 0) {
                        Vec outward = OUT[i];
                        Vec along = OUT[(i + 1) & 3];
                        for (int side = -1; side <= 1; side += 2) {
                            Vec tip = outward.scale(.49f + jitter(.127f)).plus(along.scale(side * .263f));
                            card(SPRAY, bend, i * 1.571f + jitter(.6f), .464f, .106f + jitter(.28f), tip);
                        }
                    }
                }
            }
            if (((links | solid) & DOWN) == 0) {
                cap(foot, .084f, false);
            }
        }
        if (climbs) {
            stem(hub, .072f, head, .084f);
            if (!rooted) {
                tube(hub, .027f, head.offset(.085f, 0, 0), .036f, 1, 4);
            }
        } else if (rooted || (links & SIDES) == 0) {
            Vec end = hub.offset(jitter(.05f), .12f, jitter(.05f));
            stem(hub, .072f, end, .021f);
            cap(end, .021f, true);
        }
        if (!rooted && (climbs || (links & SIDES) == 0)) {
            cap(hub, .072f, false);
        }

        for (int i = 0; i < 4; i++) {
            boolean connected = (links & (1 << i)) != 0;
            boolean againstWall = (solid & (1 << i)) != 0;
            if (!connected && !againstWall && !canopy) {
                continue;
            }
            Vec arm = OUT[i];
            Vec side = OUT[(i + 1) & 3];
            int axis = i % 2 == 0 ? 2 : 0;
            Vec end = CENTRE.plus(arm.scale(.5f));
            if (againstWall) {
                // A short anchor into the masonry instead of an arm pointing back through the trunk.
                tube(hub, .034f, hub.withComponent(axis, end.component(axis)), .013f, axis, 4);
                continue;
            }
            Vec elbow = hub.plus(end.minus(hub).scale(.53f)).plus(side.scale(jitter(.083f)))
                .offset(0, connected ? jitter(.08f) : .05f, 0);
            tube(hub, .053f, elbow, .036f, axis, 4);
            if (connected) {
                tube(elbow, .036f, end, .042f, axis, 4);
                // Close the cut end of a lone trained branch.
                if (!canopy && !rooted && !climbs && Integer.bitCount((links | solid) & SIDES) == 1) {
                    capArm(hub, .053f, axis, i == 1 || i == 2);
                }
            } else {
                capArm(elbow, .036f, axis, i == 0 || i == 3);
            }
        }
    }

    private float forkLean(int links, int axis) {
        return (links & axis) != 0 && (solid & axis) == 0 ? jitter(.215f) : 0;
    }

    private void sideShoot(Vec bend, Vec wall) {
        int side = random.nextInt(4);
        for (int i = 0; i < 4; i++) {
            if (((solid >> side) & 1) == 0 && OUT[side].dot(wall) == 0) {
                break;
            }
            side = (side + 1) & 3;
        }
        // In a corner the only open direction can be directly away from a wall.
        while ((solid & (1 << side)) != 0) {
            side = (side + 1) & 3;
        }
        Vec along = OUT[side], across = OUT[(side + 1) & 3];
        Vec shoot = bend.plus(along.scale(.185f + jitter(.051f))).minus(wall.scale(.31f))
            .offset(0, .197f + jitter(.139f), 0);
        stem(bend, .023f, shoot, .009f);
        cap(shoot, .009f, true);
        float overhang = .592f + jitter(.056f) - shoot.minus(CENTRE).dot(along);
        Vec lean = along.scale(overhang).plus(across.scale(jitter(.149f)));
        card(SPRAY, shoot, side * 1.571f + jitter(.73f), .33f, .197f + jitter(.19f), lean);
        card(SPRAY, shoot, random.nextFloat() * 3, .257f, .238f, across.scale(jitter(.236f)));
    }

    static boolean rooted(int links, int solid) {
        return ((links | solid) & DOWN) != 0 || ((links | solid) & SIDES) == 0 && (solid & UP) == 0;
    }

    private void canopy(int links, int tiers) {
        boolean above = (tiers & UP) != 0;
        boolean below = (tiers & DOWN) != 0;
        boolean covered = ((links | solid) & UP) != 0;
        boolean enclosed = covered && (links & SIDES) == SIDES;
        Vec[] corners = new Vec[4];
        // Vary the high point and tilt of each crown without disturbing the matching edges.
        float rise = above ? .135f + jitter(.111f) : covered ? .09f : .176f + jitter(.048f);
        for (int i = 0; i < 4; i++) {
            corners[i] = CENTRE.plus(OUT[i].plus(OUT[(i + 3) & 3]).scale(.275f))
                .offset(0, rise + jitter(.076f), 0);
        }
        foliage(corners[0], corners[1], corners[2], corners[3]);
        for (int i = 0; i < 4; i++) {
            boolean joined = (links & (1 << i)) != 0;
            boolean wall = (solid & (1 << i)) != 0;
            Vec out = OUT[i];
            Vec across = OUT[(i + 1) & 3];
            Vec edge = CENTRE.plus(out.scale(joined ? .5f : .422f + jitter(.068f)))
                .offset(0, joined ? .087f : above ? .267f + jitter(.129f) : jitter(.11f), 0);
            Vec halfWidth = across.scale(joined ? .443f : .35f + jitter(.075f));
            foliage(corners[i], edge.minus(halfWidth), edge.plus(halfWidth), corners[(i + 1) & 3]);
            if (wall) {
                continue;
            }
            float turn = i * (float) Math.PI / 2;
            // Long, loose fronds overhang on the exposed sides. A stacked run keeps a
            // skirt on its outer edge but needs much less foliage between interior cells.
            int sprays = enclosed ? 1 : joined ? 3 : 4;
            for (int j = 0; j < sprays; j++) {
                float lateral = ((j + .5f + jitter(.34f)) / sprays - .5f) * .92f;
                Vec start = CENTRE.plus(out.scale(.318f + jitter(.092f))).plus(across.scale(lateral))
                    .offset(0, above && !joined ? .25f + jitter(.167f) : .105f + jitter(.084f), 0);
                Vec lean = out.scale((joined ? .175f : .259f) + jitter(.116f)).plus(across.scale(jitter(.158f)));
                float drop = (joined ? .36f : .489f) + jitter(.173f);
                if (below && !joined) {
                    drop = .836f + jitter(.23f);
                } else if ((links & DOWN) != 0 && !joined && j == 1) {
                    drop = .83f + jitter(.1f);
                }
                float spread = below && !joined ? .544f : .447f;
                card(SPRAY, start, turn + jitter(.93f), spread + jitter(.109f), drop, lean);
            }
            if (above && !joined) {
                fanIntoNextRow(out, across, turn);
            } else if (!enclosed) {
                // Top sprays fan upwards at independent pitches and cross the cell edges.
                // A second, flatter branch reaches across the gap to the next knot of leaves.
                int tufts = covered && joined ? 1 : 3 + random.nextInt(2);
                for (int j = 0; j < tufts; j++) {
                    boolean diagonal = j == 1;
                    float side = diagonal ? .203f + jitter(.046f) : jitter(.283f);
                    float angle = turn + (diagonal ? .785f + jitter(.16f) : jitter(.8f));
                    Vec base = CENTRE.plus(out.scale(.15f + jitter(.121f))).plus(across.scale(side))
                        .offset(0, .112f + jitter(.047f), 0);
                    float lift = covered && joined ? .11f : j == 0 ? .363f + jitter(.102f) : .142f + jitter(.194f);
                    Vec reach = out.scale(j == 0 ? .217f : .396f + jitter(.133f))
                        .plus(across.scale(diagonal ? .416f + jitter(.061f) : jitter(.22f)));
                    card(SPRAY, base, angle, .397f + jitter(.103f), -lift, reach);
                }
            }

            if (enclosed && (links & DOWN) != 0) {
                continue;
            }
            int count = joined ? (tiers == 0 ? 1 + random.nextInt(2) : 1) : 2 + random.nextInt(2);
            // Stagger the sequence for each branch and favour the middle length.
            int first = random.nextInt(FLOWER_SEQUENCE.length);
            for (int j = 0; j < count; j++) {
                float lateral = ((j + .5f + jitter(.35f)) / count - .5f) * .96f;
                int size = FLOWER_SEQUENCE[(first + j) % FLOWER_SEQUENCE.length];
                // Move some of the blooms up and down the outside of the mass. The seam
                // between rows should never define a horizontal line of flower heads.
                float y = above ? .99f + jitter(.318f) : below ? .563f + jitter(.264f) : .76f + jitter(.086f);
                if (size == 2 && !above) {
                    y = .86f + jitter(.084f);
                }
                float distance = joined ? .312f : (tiers == 0 ? .452f : .514f) - size * .041f;
                if ((solid & DOWN) != 0 && size == 2 && y < 1.1f) {
                    size = 1;
                }
                float length = FLOWER_LENGTHS[size];
                y = Math.max(y, length + ((solid & DOWN) != 0 ? .02f : -.305f));
                Vec top = CENTRE.plus(out.scale(distance + jitter(.076f)))
                    .plus(across.scale(lateral)).withComponent(1, y);
                Vec lean = out.scale(.045f + jitter(.077f)).plus(across.scale(jitter(.064f)));
                flower(top, turn + jitter(.74f), length, lean);
                if (tiers != 0 && !joined) {
                    // A short leafy branch behind each exposed flower head ties it to the wood.
                    Vec base = top.minus(out.scale(.255f)).offset(0, .09f, 0);
                    Vec tip = out.scale(.33f).plus(across.scale(jitter(.215f)));
                    card(SPRAY, base, turn + jitter(.58f), .383f, .312f + jitter(.112f), tip);
                }
            }
        }
    }

    private void fanIntoNextRow(Vec out, Vec across, float turn) {
        // Instead of another flat roof, run leaves up through the neighbouring
        // row. The downward sprays on that row intertwine with these ones.
        for (int j = 0; j < 5; j++) {
            float side = (j - 2) * .192f + jitter(.063f);
            Vec base = CENTRE.plus(out.scale(.316f + jitter(.094f))).plus(across.scale(side))
                .offset(0, .073f + jitter(.126f), 0);
            Vec lean = out.scale(.247f + jitter(.107f)).plus(across.scale(jitter(.23f)));
            card(SPRAY, base, turn + jitter(.81f), .52f + jitter(.091f), -.485f + jitter(.102f), lean);
        }
    }

    private void flower(Vec top, float turn, float length, Vec lean) {
        // Two crossed pairs, rotated by +/-22.5 degrees about the same hanging stem.
        for (int plane = 0; plane < 4; plane++) {
            float angle = turn + (float) ((plane - .5) * Math.PI / 4);
            card(FLOWERS, top, angle, .098f + .152f * length, length, lean);
        }
    }

    private void foliage(Vec a, Vec b, Vec c, Vec d) {
        faces.add(new Face(leaf(a), leaf(b), leaf(c), leaf(d), LEAVES, true));
    }

    private static Vertex leaf(Vec p) {
        return new Vertex(p, p.x(), p.z(), .97f);
    }

    private void card(String texture, Vec top, float angle, float width, float length, Vec lean) {
        Vec side = new Vec((float) Math.cos(angle), 0, (float) Math.sin(angle)).scale(.5f * width);
        Vec bottom = withinReach(top.plus(lean).offset(0, -length, 0), .5f * width);
        top = withinReach(top, .5f * width);
        int slot = random.nextInt(4);
        float u = (slot & 1) * .5f + 1.5f / 128;
        float v = (slot >> 1) * .5f + 1.5f / 128;
        float size = 61f / 128;
        float tone = .94f + jitter(.06f);
        faces.add(new Face(new Vertex(top.minus(side), u, v, tone),
            new Vertex(top.plus(side), u + size, v, tone),
            new Vertex(bottom.plus(side), u + size, v + size, 1),
            new Vertex(bottom.minus(side), u, v + size, 1), texture, true));
    }

    // Limit the centreline, not individual corners, so the petals keep their radial shape at a wall.
    private Vec withinReach(Vec p, float halfWidth) {
        return new Vec(limit(p.x(), 8, 2, halfWidth), limit(p.y(), DOWN, UP, 0),
            limit(p.z(), 1, 4, halfWidth));
    }

    private float limit(float value, int negative, int positive, float padding) {
        float low = (solid & negative) == 0 ? -.32f : .003f;
        float high = (solid & positive) == 0 ? 1.35f : .997f;
        return Math.max(low + padding, Math.min(high - padding, value));
    }

    private void stem(Vec a, float r, Vec b, float s) {
        tube(a, r, b, s, 1, 6);
    }

    private void cap(Vec end, float radius, boolean up) {
        Vertex[] rim = ring(end, radius, 1, 6);
        for (int i = 0; i < 6; i++) {
            Vec p = rim[i].position();
            rim[i] = new Vertex(p, p.x(), p.z(), .9f);
        }
        int step = up ? 5 : 1;
        faces.add(new Face(rim[0], rim[step], rim[step * 2 % 6], rim[3], BARK, false));
        faces.add(new Face(rim[3], rim[step * 4 % 6], rim[step * 5 % 6], rim[0], BARK, false));
    }

    private void capArm(Vec end, float radius, int axis, boolean reverse) {
        Vertex[] rim = ring(end, radius, axis, 4);
        for (int i = 0; i < 4; i++) {
            Vec p = rim[i].position();
            rim[i] = new Vertex(p, axis == 0 ? p.z() : p.x(), p.y(), .9f);
        }
        faces.add(new Face(rim[0], rim[reverse ? 1 : 3], rim[2], rim[reverse ? 3 : 1], BARK, false));
    }

    private void tube(Vec a, float r, Vec b, float s, int axis, int sides) {
        Vertex[] start = ring(a, r, axis, sides);
        Vertex[] end = ring(b, s, axis, sides);
        for (int i = 0; i < sides; i++) {
            if (a.component(axis) < b.component(axis)) {
                faces.add(new Face(start[i], end[i], end[i + 1], start[i + 1], BARK, false));
            } else {
                faces.add(new Face(end[i], start[i], start[i + 1], end[i + 1], BARK, false));
            }
        }
    }

    private Vertex[] ring(Vec p, float radius, int axis, int sides) {
        Vertex[] rim = new Vertex[sides + 1];
        float height = Math.abs(p.component(axis));
        // Warp the bark within each span, returning to the common UV phase at either end.
        float twist = grain * (1 - Math.abs(2 * height - 1));
        for (int i = 0; i <= sides; i++) {
            double theta = (i % sides) * 2 * Math.PI / sides;
            float a = radius * (float) Math.cos(theta), b = radius * (float) Math.sin(theta);
            Vec point = switch (axis) {
                case 0 -> p.offset(0, b, a);
                case 1 -> p.offset(a, 0, b);
                default -> p.offset(b, a, 0);
            };
            float u = (float) i / sides;
            rim[i] = new Vertex(point, u + twist * 4 * u * (1 - u), 1 - height, .94f + twist * .25f);
        }
        return rim;
    }

    private float jitter(float amount) {
        return (random.nextFloat() * 2 - 1) * amount;
    }

    record Face(Vertex a, Vertex b, Vertex c, Vertex d, String texture, boolean doubleSided) {
        Vec normal() {
            return c.position().minus(a.position()).cross(d.position().minus(b.position())).normalized();
        }
    }
}
