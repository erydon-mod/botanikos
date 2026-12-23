package com.oliver.botanikos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.fluid.FluidState;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;

import static com.oliver.botanikos.BoxEdgingFootprint.*;

/** Check both ends of each join, including a step across a chunk and section boundary. */
public final class HedgeSlopeTest implements BlockRenderView {
    private static final BlockPos START = new BlockPos(-1, 63, -1);
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private final Map<BlockPos, BlockState> cells = new HashMap<>();
    private int reads;

    public static void main(String[] args) {
        for (var foliage : BoxEdgingMesh.Foliage.values()) checkRims(foliage);
        for (Block hedge : List.of(Botanikos.BOX_EDGING, Botanikos.YEW_HEDGE)) {
            check(hedge.getStateManager().getStates().size() == 512, "Unexpected saved hedge states");
            for (int layers = 1; layers <= 8; layers++) {
                for (int side = 0; side < 4; side++) {
                    for (int rise = 1; rise <= 3; rise++) {
                        new HedgeSlopeTest().pair(hedge, layers, side, rise);
                    }
                }
            }
            new HedgeSlopeTest().level(hedge);
            new HedgeSlopeTest().run(hedge);
            new HedgeSlopeTest().stack(hedge);
            new HedgeSlopeTest().junction(hedge);
            new HedgeSlopeTest().diagonals(hedge);
        }
        RendererAccess.INSTANCE.registerRenderer(IndigoRenderer.INSTANCE);
        new HedgeSlopeTest().render(Botanikos.BOX_EDGING, TopiaryMesh.Species.BUXUS, "box_edging_repeat");
        new HedgeSlopeTest().render(Botanikos.YEW_HEDGE, TopiaryMesh.Species.YEW, "yew_hedge_repeat");
        System.out.println("Hedge rims, lighting, slope joins, diagonals, texture phases, cache and outlines passed.");
    }

    private void diagonals(Block hedge) {
        var other = hedge == Botanikos.BOX_EDGING ? Botanikos.YEW_HEDGE : Botanikos.BOX_EDGING;
        var offsets = new HashSet<BlockPos>();
        for (HedgeDirection dir : HedgeDirection.ALL) {
            if (dir.ordinal() < 4) continue;
            BlockPos target = START.add(dir.dx, 0, dir.dz);
            check(offsets.add(target) && dir.dx != 0 && dir.dz != 0 && Math.abs(dir.dx) + Math.abs(dir.dz) <= 3,
                "Invalid diagonal direction " + dir);
            cells.clear();
            plant(hedge, START, 8, false);
            plant(other, target, 8, false);
            checkLink(START, target, dir, false);
            plant(hedge, target, 8, false);
            checkLink(START, target, dir, true);
            // A nearer hedge in either corner outranks a shortcut across the bend.
            for (BlockPos corner : List.of(START.add(dir.dx, 0, 0), START.add(0, 0, dir.dz))) {
                cells.put(corner, Blocks.STONE.getDefaultState());
                checkLink(START, target, dir, true);
                for (Block nearer : List.of(hedge, other)) {
                    cells.put(corner, nearer.getDefaultState());
                    checkLink(START, target, dir, false);
                }
                cells.remove(corner);
            }
            if (Math.abs(dir.dx) + Math.abs(dir.dz) == 3) {
                int mx = dir.dx / 2, mz = dir.dz / 2;
                BlockPos first = START.add(mx, 0, mz), second = target.add(-mx, 0, -mz);
                for (BlockPos gap : List.of(first, second)) {
                    for (Block blocker : List.of(hedge, other, Blocks.VOID_AIR)) {
                        cells.put(gap, blocker.getDefaultState());
                        checkLink(START, target, dir, false);
                    }
                    for (Block fill : List.of(Blocks.WATER, Blocks.STONE, Blocks.STONE_BRICK_SLAB)) {
                        cells.put(gap, fill.getDefaultState());
                        checkLink(START, target, dir, true);
                    }
                    cells.remove(gap);
                }
                cells.put(first, Blocks.STONE.getDefaultState());
                cells.put(second, Blocks.STONE_BRICK_SLAB.getDefaultState());
                checkLink(START, target, dir, true);
            }
            for (int rise : new int[] {1, 2, 3}) {
                cells.clear();
                plant(hedge, START, 8, true);
                BlockPos high = plant(hedge, target, 8 + rise, true);
                checkLink(START, high, dir, rise <= 2);
                checkLink(START.up(), high.up(), dir, rise <= 2);
                if (rise <= 2) {
                    if (dir == HedgeDirection.ESE) {
                        cells.put(START.east().south(), Blocks.STONE_BRICK_SLAB.getDefaultState());
                        cells.put(START.east().up(), Blocks.STONE.getDefaultState());
                        checkLink(START, high, dir, true);
                        checkLink(START.up(), high.up(), dir, true);
                    }
                    check(survey(START).above() == dir.bit && survey(START.up()).below() == dir.bit,
                        "Missing stacked diagonal " + dir);
                    cells.remove(high.up());
                    cells.put(high, cells.get(high).with(BoxEdgingBlock.TALL, false));
                    check(survey(START).shorter() == dir.bit && survey(START.up()).belowShorter() == dir.bit,
                        "Missing short diagonal transition " + dir);
                }
            }
        }
        check(offsets.size() == 12, "Expected four 1:1 and eight 2:1 offsets");
        check(BoxEdgingFootprint.stepProfile(HedgeDirection.NE.bit, EAST, EAST) == HedgeDirection.NE.bit,
            "A lower shoulder folded across a diagonal above");
    }

    private void checkLink(BlockPos a, BlockPos b, HedgeDirection dir, boolean linked) {
        HedgeDirection back = HedgeDirection.ALL[dir.ordinal() ^ 2];
        check(((survey(a).key() & dir.bit) != 0) == linked && ((survey(b).key() & back.bit) != 0) == linked,
            "Expected connection=" + linked + " in both directions for " + dir + " at " + a + " and " + b);
    }

    private static void checkRims(BoxEdgingMesh.Foliage foliage) {
        check(foliage.mid < .035f, "Inner leaves protrude through the rounded edge");
        // A clipped end can cut an elbow across several polygons. No strip should
        // fold back on itself or leave a gap between the top and the sides.
        var masks = new java.util.ArrayList<Integer>();
        for (int mask = 0; mask < 16; mask++) masks.add(mask);
        masks.addAll(List.of(HedgeDirection.SE.bit, HedgeDirection.NNE.bit | HedgeDirection.SSW.bit,
            WEST | HedgeDirection.SE.bit, EAST | SOUTH | HedgeDirection.NW.bit,
            WEST | HedgeDirection.ENE.bit | HedgeDirection.ESE.bit,
            HedgeDirection.SSE.bit | HedgeDirection.ESE.bit, HedgeDirection.SE.bit | HedgeDirection.ENE.bit,
            HedgeDirection.NW.bit | HedgeDirection.SW.bit | HedgeDirection.ENE.bit | HedgeDirection.ESE.bit));
        for (int mask : masks) {
            for (int rounded = mask; ; rounded = (rounded - 1) & mask) {
                var g = BoxEdgingMesh.geometry(mask, true, rounded, rounded, foliage);
                float area = 0;
                for (var face : g.roof()) {
                    if (face.projection() % 3 != 0) continue;
                    var a = face.a().position();
                    var diagonal = face.c().position().minus(a);
                    float first = face.b().position().minus(a).cross(diagonal).y();
                    float second = diagonal.cross(face.d().position().minus(a)).y();
                    check(first >= -1e-7f && second >= -1e-7f && face.normal().y() > 0,
                        "Folded hedge rim at " + mask + "/" + rounded);
                    area += first + second;
                }
                for (var face : g.bottom()) {
                    if (face.projection() == 0) {
                        area += face.c().position().minus(face.a().position())
                            .cross(face.d().position().minus(face.b().position())).y();
                    }
                }
                check(Math.abs(area) < 2e-5f, "Roof coverage changed at " + mask + "/" + rounded);
                for (int side = 0; side < 4; side++) {
                    if ((mask & ~rounded & (1 << side)) == 0) continue;
                    int axis = (side & 1) == 0 ? 2 : 0;
                    int plane = side == 0 || side == 3 ? 0 : 1;
                    var section = new HashSet<TopiaryMesh.Vec>();
                    for (var f : g.roof()) {
                        if (f.projection() % 3 != 0) continue;
                        for (var v : List.of(f.a(), f.b(), f.c(), f.d())) {
                            var p = v.position();
                            if (p.component(axis) == plane && p.component(2 - axis) != .5f) section.add(p);
                        }
                    }
                    check(section.size() == 6, "Missing shoulder at " + mask + "/" + rounded + "/" + side);
                }
                if (rounded == 0) break;
            }
        }
    }

    // The same saved state and texture phase must change slope when just the neighbours change.
    private void render(Block hedge, TopiaryMesh.Species species, String texture) {
        var id = new Identifier("botanikos", "block/" + texture);
        try (var contents = new SpriteContents(id, new SpriteDimensions(64, 64),
                new NativeImage(64, 64, false), AnimationResourceMetadata.EMPTY)) {
            var spriteId = new SpriteIdentifier(id, id);
            var style = new BoxEdgingModels.Style(hedge, species, spriteId, spriteId, spriteId);
            Sprite leaves = new Sprite(id, contents, 1024, 1024, 256, 256) {};
            Sprite sprigs = new Sprite(id, contents, 1024, 1024, 512, 256) {};
            var atlas = new BoxEdgingModels.AtlasMeshes(style, leaves, sprigs, leaves);
            var model = new BoxEdgingModels.EdgingModel(null, atlas, false);
            check(model.useAmbientOcclusion(), "Placed hedge forces flat lighting");
            var item = new BoxEdgingModels.EdgingModel(null, atlas, true);
            check(!item.useAmbientOcclusion(), "Inventory lighting changed");
            var foliage = BoxEdgingMesh.Foliage.of(species);
            var icon = item.getQuads(null, null, null).get(0);
            check(icon.hasColor() && icon.getVertexData()[3] == -1, "Item must receive its tint only once");
            int colour = foliage.rgb(icon.getColorIndex());
            var fallback = model.getQuads(hedge.getDefaultState(), null, null).get(0);
            check(fallback.getVertexData()[3] == Integer.reverseBytes(colour << 8 | 255), "Inventory and block colours differ");
            var capture = new Capture();
            plant(hedge, START, 4, false);
            int flat = 0;
            for (int rise : new int[] {0, 1, -1, 2, -2, 1, 0}) {
                plant(hedge, START.west(), 4 - rise, false);
                plant(hedge, START.east(), 4 + rise, false);
                var bend = survey(START).bend();
                var cached = atlas.parts(EAST | WEST, false, 4, 0, 0, bend);
                model.emitBlockQuads(this, cells.get(START), START, null, capture);
                check(cached == atlas.parts(EAST | WEST, false, 4, 0, 0, survey(START).bend()), "No mesh reuse");
                int[] quads = {0};
                float[] roof = {-1};
                capture.builder.build().forEach(quad -> {
                    quads[0]++;
                    checkLighting(quad);
                    if (quad.u(0) >= sprigs.getMinU()) return;
                    for (int i = 0; i < 4; i++) {
                        check(quad.u(i) >= leaves.getMinU() && quad.u(i) <= leaves.getMaxU(), "Stale atlas UV");
                        if (quad.x(i) == 1) roof[0] = Math.max(roof[0], quad.y(i));
                    }
                });
                check(roof[0] == rise / 16f, "Cached roof at wrong height for " + rise);
                if (rise == 0) flat = quads[0];
                check(quads[0] <= flat + 24, "Excess slope geometry");
                System.out.println(species + " Indigo straight, rise " + rise + " eighths, " + quads[0] + " quads");
            }

            // Check both tiers of a continuous wall, including the separately cached leaf sprays.
            for (int x = -1; x <= 1; x++) plant(hedge, START.add(x, 0, 0), 8, true);
            for (BlockPos pos : List.of(START, START.up())) {
                model.emitBlockQuads(this, cells.get(pos), pos, null, capture);
                int[] counts = new int[2];
                float[] wallTop = {0};
                capture.builder.build().forEach(quad -> {
                    checkLighting(quad);
                    boolean spray = quad.u(0) >= sprigs.getMinU();
                    counts[spray ? 1 : 0]++;
                    if (spray) return;
                    for (int i = 0; i < 4; i++) {
                        if (quad.z(i) == .25f) wallTop[0] = Math.max(wallTop[0], quad.y(i));
                    }
                });
                check(counts[0] > 0 && counts[1] > 0, "Missing hedge wall or leaf sprays");
                float radius = species == TopiaryMesh.Species.YEW ? 7f / 64 : 5f / 64;
                check(wallTop[0] == (pos.equals(START) ? 1 : 1 - radius), "Wrong rim on stack");
            }

            // The midpoint straddles the origin of the six-block sheet. Check each
            // half independently, including an uphill stack across a section edge.
            for (var dir : List.of(HedgeDirection.SE, HedgeDirection.ESE, HedgeDirection.WSW, HedgeDirection.ENE)) {
                cells.clear();
                boolean tall = dir == HedgeDirection.ESE || dir == HedgeDirection.WSW;
                int rise = dir == HedgeDirection.ESE ? 2 : 0;
                BlockPos low = plant(hedge, START, 8, tall);
                BlockPos high = plant(hedge, START.add(dir.dx, 0, dir.dz), 8 + rise, tall);
                if (rise != 0) plant(hedge, START.west(), 8, true);
                if (dir == HedgeDirection.ENE) {
                    // A 45° run turns to a shallow diagonal beside a masonry border.
                    plant(hedge, START.west().south(), 8, false);
                    cells.put(START.east(), Blocks.STONE_BRICK_SLAB.getDefaultState());
                    cells.put(START.east(2), Blocks.STONE_BRICKS.getDefaultState());
                    check(survey(START).key() == (HedgeDirection.SW.bit | dir.bit), "Masonry broke the bend");
                }
                double seam = START.getY() + (tall ? 2 : .5) + rise / 16.0;
                for (var pos : List.of(low, high)) {
                    var arm = pos.equals(low) ? dir : HedgeDirection.ALL[dir.ordinal() ^ 2];
                    renderArm(model, tall ? pos.up() : pos, arm, seam, foliage.radius, leaves, sprigs);
                }
            }
        }
    }

    private void renderArm(BoxEdgingModels.EdgingModel model, BlockPos pos, HedgeDirection arm, double seam,
                           float radius, Sprite leaves, Sprite sprigs) {
        BlockState state = cells.get(pos);
        var capture = new Capture();
        capture.covered = true;
        model.emitBlockQuads(this, state, pos, null, capture);
        int[] ends = {0};
        capture.builder.build().forEach(quad -> {
            checkLighting(quad);
            Sprite sprite = quad.u(0) >= sprigs.getMinU() ? sprigs : leaves;
            for (int i = 0; i < 4; i++) {
                float u = (quad.u(i) - sprite.getMinU()) / (sprite.getMaxU() - sprite.getMinU());
                float v = (quad.v(i) - sprite.getMinV()) / (sprite.getMaxV() - sprite.getMinV());
                check(u >= 0 && u <= 1 && v >= 0 && v <= 1, "Diagonal UV outside sprite");
                if (sprite == sprigs) continue;
                float x = quad.x(i) - .5f, z = quad.z(i) - .5f;
                if (Math.abs(x * arm.ux + z * arm.uz - arm.length) > 1e-5) continue;
                float across = z * arm.ux - x * arm.uz;
                double drop = seam - pos.getY() - quad.y(i);
                if (Math.abs(drop) < 1e-5 && Math.abs(Math.abs(across) + radius - .25) < 1e-5) {
                    checkPhase(pos, new TopiaryMesh.Vec(quad.x(i), quad.y(i), quad.z(i)), 0, u, v);
                    float winding = (quad.z(2) - quad.z(0)) * (quad.x(3) - quad.x(1))
                        - (quad.x(2) - quad.x(0)) * (quad.z(3) - quad.z(1));
                    check(winding > 0, "Inverted diagonal roof");
                    ends[0] |= across < 0 ? 1 : 2;
                }
                if (Math.abs(drop - radius) < 1e-5 && Math.abs(Math.abs(across) - .25) < 1e-5) {
                    ends[0] |= across < 0 ? 4 : 8;
                }
            }
        });
        check(ends[0] == 15, "Incomplete diagonal rim " + arm + " at " + pos + " (" + ends[0] + ")");
        var ray = Vec3d.ofBottomCenter(pos).add(arm.dx * .45, 0, arm.dz * .45);
        var hit = state.getOutlineShape(this, pos).raycast(ray.add(0, 2, 0), ray.add(0, -2, 0), pos);
        check(hit != null && Math.abs(hit.getPos().y - seam) <= .06251, "Picking missed diagonal " + arm);
        check(state.getCollisionShape(this, pos, ShapeContext.absent()).isEmpty(), "Diagonal blocks passage");
    }

    private static void checkLighting(QuadView quad) {
        var material = quad.material();
        check(material.ambientOcclusion() == TriState.DEFAULT, "Hedge material overrides smooth lighting");
        check(!material.emissive() && material.disableDiffuse(), "Hedge leaf shading changed");
        for (int i = 0; i < 4; i++) {
            int colour = quad.color(i);
            int green = (colour >> 8) & 255;
            check((colour >>> 24) == 255 && green <= 200 && green > (colour & 255)
                && green > ((colour >> 16) & 255), "Expected dark green hedge foliage");
        }
    }

    @SuppressWarnings("removal")
    private static final class Capture implements RenderContext {
        final MeshBuilder builder = IndigoRenderer.INSTANCE.meshBuilder();
        boolean covered;
        public QuadEmitter getEmitter() { return builder.getEmitter(); }
        public boolean isFaceCulled(Direction side) { return covered; }
        public boolean hasTransform() { return false; }
        public void pushTransform(QuadTransform transform) { throw new UnsupportedOperationException(); }
        public void popTransform() { throw new UnsupportedOperationException(); }
        public BakedModelConsumer bakedModelConsumer() { throw new UnsupportedOperationException(); }
    }

    private void run(Block hedge) {
        plant(hedge, START.west(), 6, false);
        plant(hedge, START, 8, false);
        plant(hedge, START.east(), 10, false);
        verify(START, EAST | WEST, HedgeSlope.pack(0, 2, 0, -2));
        roof(START, 3, START.getY() + .375);
        roof(START, 1, START.getY() + .625);
    }

    private void level(Block hedge) {
        plant(hedge, START, 8, false);
        for (Direction side : SIDES) plant(hedge, START.offset(side), 8, false);
        cells.put(START, cells.get(START).with(Properties.NORTH, true).with(Properties.EAST, true)
            .with(Properties.SOUTH, true).with(Properties.WEST, true));
        verify(START, NORTH | EAST | SOUTH | WEST, 0);
        check(reads == 0, "Fully linked low hedge scanned the world");
    }

    private BlockPos plant(Block hedge, BlockPos column, int height, boolean tall) {
        BlockPos pos = column.up((height - 1) / 8);
        int layers = (height - 1) % 8 + 1;
        cells.put(pos.down(), layers == 8 ? Botanikos.MOWED_LAWN.getDefaultState()
            : Botanikos.MOWED_LAWN_LAYER.getDefaultState().with(Properties.LAYERS, layers));
        BlockState state = hedge.getDefaultState().with(BoxEdgingBlock.LAYERS, layers).with(BoxEdgingBlock.TALL, tall);
        cells.put(pos, state);
        if (tall) cells.put(pos.up(), state);
        return pos;
    }

    private void pair(Block hedge, int layers, int side, int rise) {
        BlockPos low = plant(hedge, START, layers, false);
        BlockPos high = plant(hedge, START.offset(SIDES[side]), layers + rise, false);
        if (rise > 2) {
            verify(low, 0, 0);
            verify(high, 0, 0);
            return;
        }
        int back = (side + 2) & 3;
        int[] delta = new int[4];
        delta[side] = rise;
        verify(low, 1 << side, HedgeSlope.pack(delta[0], delta[1], delta[2], delta[3]));
        delta[side] = 0;
        delta[back] = -rise;
        verify(high, 1 << back, HedgeSlope.pack(delta[0], delta[1], delta[2], delta[3]));
        double seam = low.getY() + (layers - 8) / 8.0 + .5 + rise / 16.0;
        roof(low, side, seam);
        roof(high, back, seam);
    }

    private void stack(Block hedge) {
        BlockPos low = plant(hedge, START, 8, true);
        BlockPos high = plant(hedge, START.east(), 9, true);
        // The low top and high base share a cell height, but they belong to different tiers.
        var base = verify(low, EAST, HedgeSlope.pack(0, 1, 0, 0));
        var top = verify(low.up(), EAST, base.slope());
        check(base.above() == EAST && top.below() == EAST, "Missing stacked uphill contact");
        var nextBase = verify(high, WEST, HedgeSlope.pack(0, 0, 0, -1));
        var nextTop = verify(high.up(), WEST, nextBase.slope());
        check(nextBase.above() == WEST && nextTop.below() == WEST, "Missing stacked downhill contact");
        double seam = low.getY() + 2 + 1 / 16.0;
        roof(low.up(), 1, seam);
        roof(high.up(), 3, seam);
        cells.remove(high.up());
        cells.put(high, cells.get(high).with(BoxEdgingBlock.TALL, false));
        check(verify(low, EAST, base.slope()).shorter() == EAST, "Missing low-to-tall transition");
        check(survey(low.up()).belowShorter() == EAST, "Lost rounded end above low hedge");
    }

    private void junction(Block hedge) {
        plant(hedge, START, 7, false);
        plant(hedge, START.north(), 6, false);
        plant(hedge, START.east(), 9, false);
        verify(START, NORTH | EAST, HedgeSlope.pack(-1, 2, 0, 0));
        double centre = START.getY() + .375;
        roof(START, 0, centre - 1 / 16.0);
        roof(START, 1, centre + 2 / 16.0);
        plant(hedge, START.west(), 5, false);
        plant(hedge == Botanikos.BOX_EDGING ? Botanikos.YEW_HEDGE : Botanikos.BOX_EDGING, START.south(), 8, false);
        verify(START, NORTH | EAST | WEST, HedgeSlope.pack(-1, 2, 0, -2));
        roof(START, 3, centre - 2 / 16.0);
        roof(START, 1, centre + 2 / 16.0);
    }

    private BoxEdgingBlock.Layout survey(BlockPos pos) {
        return BoxEdgingBlock.survey(cells.get(pos), this, pos);
    }

    private BoxEdgingBlock.Layout verify(BlockPos pos, int mask, long slope) {
        reads = 0;
        var layout = survey(pos);
        check(layout.key() == mask && layout.slope() == slope,
            "Expected " + mask + "/" + slope + " at " + pos + ", got " + layout);
        BlockState state = cells.get(pos);
        // A straight run still needs at most four cardinal probes plus a tier crossing.
        // Exposed quadrants also look for the twelve diagonal endpoints.
        int layers = state.get(BoxEdgingBlock.LAYERS);
        int budget = mask == (EAST | WEST) || mask == (NORTH | SOUTH) ? 8 : layers > 2 && layers < 7 ? 16 : 32;
        check(state.get(BoxEdgingBlock.TALL) || reads <= budget, "Low hedge scanned beyond neighbours");
        check(state.getCollisionShape(this, pos, ShapeContext.absent()).isEmpty(), "Hedge blocks passage");
        return layout;
    }

    private void roof(BlockPos pos, int side, double seam) {
        var layout = survey(pos);
        BlockState state = cells.get(pos);
        var species = state.isOf(Botanikos.BOX_EDGING) ? TopiaryMesh.Species.BUXUS : TopiaryMesh.Species.YEW;
        var faces = BoxEdgingMesh.build(layout.key(), false, state.get(BoxEdgingBlock.TALL), layout.shorter(),
            layout.above(), layout.below(), layout.belowShorter(), state.get(BoxEdgingBlock.LAYERS),
            pos.getX(), pos.getY(), pos.getZ(), species, layout.slope());
        int axis = (side & 1) == 0 ? 2 : 0;
        int plane = side == 0 || side == 3 ? 0 : 1;
        int ends = 0;
        float rim = BoxEdgingMesh.Foliage.of(species).radius;
        for (var face : faces) {
            for (var vertex : List.of(face.a(), face.b(), face.c(), face.d())) {
                float u = BoxEdgingMesh.textureU(face, vertex, pos.getX(), pos.getY(), pos.getZ());
                float v = BoxEdgingMesh.textureV(face, vertex, pos.getX(), pos.getY(), pos.getZ());
                check(u >= 0 && u <= 1 && v >= 0 && v <= 1, "Hedge UV outside sprite");
                var p = vertex.position();
                if (!face.sprig()) checkPhase(pos, p, face.projection(), u, v);
                if (face.sprig() || face.projection() % 3 != 0 || p.component(axis) != plane) continue;
                float across = p.component(2 - axis);
                double drop = seam - pos.getY() - p.y();
                if (face.projection() == 0 && face.normal().y() > 0 && Math.abs(drop) < 1e-5) {
                    if (across == .25f + rim) ends |= 1;
                    if (across == .75f - rim) ends |= 2;
                }
                if (Math.abs(across - .5f) == .25f && drop > 0 && drop < .15) {
                    if (across == .25f) ends |= 4;
                    if (across == .75f) ends |= 8;
                }
            }
        }
        check(ends == 15, "Incomplete rounded roof at " + SIDES[side] + " edge at " + pos);
        Direction d = SIDES[side];
        var ray = Vec3d.ofCenter(pos).add(d.getOffsetX() * .46875, 0, d.getOffsetZ() * .46875);
        var hit = state.getOutlineShape(this, pos).raycast(ray.add(0, 1, 0), ray.add(0, -2, 0), pos);
        check(hit != null && Math.abs(hit.getPos().y - seam) <= .06251, "Picking misses " + d + " edge at " + pos);
    }

    // Each shell rotates the same six-block sheet. Its phase must stay fixed in world
    // space, including where a tilted wall crosses into the next vertical texture tile.
    private static void checkPhase(BlockPos pos, TopiaryMesh.Vec p, int projection, float u, float v) {
        int axis = projection % 9;
        double across = axis < 6 ? pos.getX() + p.x() : pos.getZ() + p.z();
        double down = axis < 3 ? pos.getZ() + p.z() : -pos.getY() - p.y();
        double du = u - (axis % 3 == 1 ? -down : axis % 3 == 2 ? down : across) / 6;
        double dv = v - (axis % 3 == 1 ? across : axis % 3 == 2 ? -across : down) / 6;
        if (Math.abs(du - Math.rint(du)) >= 1e-5 || Math.abs(dv - Math.rint(dv)) >= 1e-5) {
            throw new AssertionError("Broken hedge texture phase on projection " + projection + " at " + pos + " " + p);
        }
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
    }

    public BlockState getBlockState(BlockPos pos) {
        reads++;
        return cells.getOrDefault(pos, Blocks.AIR.getDefaultState());
    }

    public int getHeight() { return 384; }
    public float getBrightness(Direction side, boolean shaded) { return 1; }
    public int getColor(BlockPos pos, ColorResolver resolver) { throw new UnsupportedOperationException(); }
    public LightingProvider getLightingProvider() { throw new UnsupportedOperationException(); }
    public int getBottomY() { return -64; }
    public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
}
