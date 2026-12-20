package com.oliver.botanikos;

import com.oliver.botanikos.TopiaryMesh.Vec;
import com.oliver.botanikos.TopiaryMesh.Vertex;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A single cell of a trained vine. Only the inside of a span varies, so independently baked ends meet. */
final class WisteriaMesh {
    static final int SIDES = 15, UP = 16, DOWN = 32;
    static final String BARK = "wisteria_bark", LEAVES = "wisteria_leaves";
    static final String SPRAY = "wisteria_spray", FLOWERS = "wisteria_flowers";
    private static final Vec[] OUT = {
        new Vec(0, 0, -1), new Vec(1, 0, 0), new Vec(0, 0, 1), new Vec(-1, 0, 0)
    };
    private static final float FORK = .735f;
    private static final Vec CENTRE = new Vec(.5f, FORK, .5f);
    private final List<Face> faces = new ArrayList<>();
    private final Random random;

    private WisteriaMesh(int variant) {
        random = new Random(0x71a9db11L + variant * 0x9e3779b9L);
    }

    static int variant(int x, int y, int z) {
        int h = x * 0x1f1f1f1f ^ y * 0x85ebca6b ^ z * 0x9e3779b9;
        h = (h ^ h >>> 16) * 0x7feb352d;
        h = (h ^ h >>> 15) * 0x846ca68b;
        return (h ^ h >>> 16) & 31;
    }

    static List<Face> build(int links, int solid, boolean canopy, int variant) {
        WisteriaMesh vine = new WisteriaMesh(variant);
        vine.grow(links, solid, canopy);
        return vine.faces;
    }

    private void grow(int links, int solid, boolean canopy) {
        boolean rooted = rooted(links, solid);
        boolean climbs = ((links | solid) & UP) != 0;
        Vec wall = new Vec(0, 0, 0);
        for (int i = 0; i < 4; i++) {
            if ((solid & (1 << i)) != 0) {
                wall = wall.plus(OUT[i]);
            }
        }
        Vec hub = CENTRE.offset(jitter(.047f), jitter(.045f), jitter(.047f)).plus(wall.scale(.088f));
        if (rooted) {
            Vec bend = new Vec(.5f + jitter(.057f), .35f, .5f + jitter(.057f)).plus(wall.scale(.104f));
            Vec foot = new Vec(.5f, 0, .5f);
            stem(foot, (solid & DOWN) != 0 ? .127f : .084f, bend, .078f);
            stem(bend, .078f, hub, .072f);
            // A second woody vine wraps the trunk and splices back into it at a fork.
            Vec strand = foot.offset(.085f, 0, 0);
            Vec next = bend.offset(.035f, -.16f, -.092f);
            tube(strand, .036f, next, .039f, 1, 4);
            strand = bend.offset(-.094f, .063f, -.023f);
            tube(next, .039f, strand, .033f, 1, 4);
            next = hub.offset(-.025f, -.08f, .092f);
            tube(strand, .033f, next, .041f, 1, 4);
            strand = climbs ? new Vec(.585f, 1, .5f) : hub.offset(.044f, .022f, 0);
            tube(next, .041f, strand, .036f, 1, 4);
            if (!canopy && random.nextInt(5) != 0) {
                Vec shoot = bend.offset(jitter(.19f), .235f + jitter(.12f), jitter(.19f));
                stem(bend, .026f, shoot, .009f);
                cap(shoot, .009f, true);
                card(SPRAY, shoot, random.nextFloat() * 3, .32f, .29f, OUT[random.nextInt(4)].scale(.09f));
            }
            if (((links | solid) & DOWN) == 0) {
                cap(foot, .084f, false);
            }
        }
        if (climbs) {
            stem(hub, .072f, new Vec(.5f, 1, .5f), .084f);
            if (!rooted) {
                tube(hub, .027f, new Vec(.585f, 1, .5f), .036f, 1, 4);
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
            Vec elbow = CENTRE.plus(arm.scale(.255f)).plus(side.scale(jitter(.105f)))
                .offset(0, connected ? jitter(.08f) : .05f, 0);
            int axis = i % 2 == 0 ? 2 : 0;
            tube(hub, .053f, elbow, .036f, axis, 4);
            if (connected || againstWall) {
                Vec end = CENTRE.plus(arm.scale(.5f));
                tube(elbow, .036f, end, connected ? .042f : .013f, axis, 4);
                // Close the cut end of a lone trained branch.
                if (!canopy && !rooted && !climbs && Integer.bitCount((links | solid) & SIDES) == 1) {
                    capArm(hub, .053f, axis, i == 1 || i == 2);
                }
            } else {
                capArm(elbow, .036f, axis, i == 0 || i == 3);
            }
        }
        if (canopy) {
            canopy(links, solid);
        }
    }

    static boolean rooted(int links, int solid) {
        return ((links | solid) & DOWN) != 0 || ((links | solid) & SIDES) == 0 && (solid & UP) == 0;
    }

    private void canopy(int links, int solid) {
        // The canopy tapers at free edges. Both cells share height, width and texture phase at a join.
        Vec[] corners = new Vec[4];
        for (int i = 0; i < 4; i++) {
            corners[i] = CENTRE.plus(OUT[i].plus(OUT[(i + 3) & 3]).scale(.275f))
                .offset(0, .155f + jitter(.065f), 0);
        }
        foliage(corners[0], corners[1], corners[2], corners[3]);
        boolean sheltered = ((links | solid) & DOWN) != 0;
        for (int i = 0; i < 4; i++) {
            boolean joined = (links & (1 << i)) != 0;
            boolean wall = (solid & (1 << i)) != 0;
            Vec out = OUT[i];
            Vec across = OUT[(i + 1) & 3];
            Vec edge = CENTRE.plus(out.scale(joined ? .5f : .429f + jitter(.056f)))
                .offset(0, joined ? .087f : jitter(.08f), 0);
            Vec halfWidth = across.scale(joined ? .443f : .375f + jitter(.068f));
            foliage(corners[i], edge.minus(halfWidth), edge.plus(halfWidth), corners[(i + 1) & 3]);
            if (wall) {
                continue;
            }
            float turn = i * (float) Math.PI / 2;
            for (int j = -1; j <= 1; j++) {
                Vec start = CENTRE.plus(out.scale((joined ? .392f : .271f) + jitter(.044f)))
                    .plus(across.scale(.314f * j + jitter(.049f)))
                    .offset(0, .115f + jitter(.07f), 0);
                card(SPRAY, start, turn + jitter(.66f), .49f + jitter(.1f), .377f + jitter(.16f),
                    out.scale((joined ? .05f : .14f) + jitter(.07f)));
            }
            int count = (joined || sheltered ? 1 : 2) + random.nextInt(2);
            for (int j = 0; j < count; j++) {
                float lateral = ((j + .5f + jitter(.29f)) / count - .5f) * .85f;
                Vec top = CENTRE.plus(out.scale((joined ? .347f : .249f) + jitter(.082f))).plus(across.scale(lateral))
                    .offset(0, .067f + jitter(.059f), 0);
                float length = Math.min(top.y() - .018f, (sheltered ? .425f : .565f) + jitter(.217f));
                float width = .101f + length * .22f;
                float angle = turn + jitter(.75f);
                Vec lean = out.scale(jitter(.063f)).plus(across.scale(jitter(.044f)));
                card(FLOWERS, top, angle, width, length, lean);
                card(FLOWERS, top, angle + 1.571f, width, length, lean);
            }
        }
        // Young shoots arch across the top to break up the repeating leaf texture from above.
        int shoots = 3 + random.nextInt(3);
        for (int i = 0; i < shoots; i++) {
            float angle = (float) (i * 2 * Math.PI / shoots) + jitter(.57f);
            Vec reach = new Vec(-(float) Math.sin(angle), 0, (float) Math.cos(angle));
            Vec base = CENTRE.plus(reach.scale(.067f)).offset(0, .053f, 0);
            card(SPRAY, base, angle, .36f + jitter(.077f), -.158f + jitter(.041f), reach.scale(.312f + jitter(.066f)));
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
        Vec bottom = top.plus(lean).offset(0, -length, 0);
        int slot = random.nextInt(4);
        float u = (slot & 1) * .5f + 1.5f / 128;
        float v = (slot >> 1) * .5f + 1.5f / 128;
        float size = 61f / 128;
        float tone = .94f + jitter(.06f);
        faces.add(new Face(new Vertex(inside(top.minus(side)), u, v, tone),
            new Vertex(inside(top.plus(side)), u + size, v, tone),
            new Vertex(inside(bottom.plus(side)), u + size, v + size, 1),
            new Vertex(inside(bottom.minus(side)), u, v + size, 1), texture, true));
    }

    private static Vec inside(Vec p) {
        return new Vec(Math.max(.002f, Math.min(.998f, p.x())), p.y(), Math.max(.002f, Math.min(.998f, p.z())));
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

    private static Vertex[] ring(Vec p, float radius, int axis, int sides) {
        Vertex[] rim = new Vertex[sides + 1];
        for (int i = 0; i <= sides; i++) {
            double theta = (i % sides) * 2 * Math.PI / sides;
            float a = radius * (float) Math.cos(theta), b = radius * (float) Math.sin(theta);
            Vec point = switch (axis) {
                case 0 -> p.offset(0, b, a);
                case 1 -> p.offset(a, 0, b);
                default -> p.offset(b, a, 0);
            };
            rim[i] = new Vertex(point, (float) i / sides, 1 - p.component(axis), .96f);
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
