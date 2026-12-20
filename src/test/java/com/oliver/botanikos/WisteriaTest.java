package com.oliver.botanikos;

import com.oliver.botanikos.TopiaryMesh.Vertex;
import com.oliver.botanikos.WisteriaBlock.Growth;
import com.oliver.botanikos.WisteriaMesh.Face;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;

import static com.oliver.botanikos.WisteriaMesh.BARK;
import static com.oliver.botanikos.WisteriaMesh.DOWN;
import static com.oliver.botanikos.WisteriaMesh.FLOWERS;
import static com.oliver.botanikos.WisteriaMesh.LEAVES;
import static com.oliver.botanikos.WisteriaMesh.SIDES;
import static com.oliver.botanikos.WisteriaMesh.SPRAY;
import static com.oliver.botanikos.WisteriaMesh.UP;

public final class WisteriaTest {
    private static final BlockPos ORIGIN = BlockPos.ORIGIN;
    private static final int NORTH = 1, EAST = 2, SOUTH = 4, WEST = 8;

    public static void main(String[] args) {
        checkGrowth();
        Set<Integer> variants = new HashSet<>();
        for (int x = -128; x < 128; x++) {
            int variant = WisteriaMesh.variant(x, 75, -17);
            check(variant >= 0 && variant < 32 && variant == WisteriaMesh.variant(x, 75, -17), "Unstable variant");
            variants.add(variant);
        }
        check(variants.size() == 32, "Missing vine variants");
        checkRun("east-west canopy", 0, EAST | WEST, 0, true);
        checkRun("north-south canopy", 2, NORTH | SOUTH, 0, true);
        checkRun("wide canopy", 0, SIDES, 0, true);
        checkRun("vertical stalk", 1, UP | DOWN, 0, false);
        checkRun("wall climber", 1, UP | DOWN, NORTH, false);
        checkRun("supported canopy", 0, EAST | WEST | DOWN, NORTH, true);
        checkMixedJoins();
        checkCache();
        System.out.println("Wisteria growth, mesh and cache checks passed.");
    }

    private static void checkMixedJoins() {
        var turn = WisteriaMesh.build(NORTH | EAST | DOWN, WEST, true, 1);
        var span = WisteriaMesh.build(WEST | EAST, 0, true, 14);
        var end = WisteriaMesh.build(WEST, 0, false, 3);
        var stem = WisteriaMesh.build(UP, DOWN | WEST, false, 19);
        checkJoin(turn, span, 0, BARK, 4);
        checkJoin(turn, span, 0, LEAVES, 2);
        checkJoin(stem, turn, 1, BARK, 10);
        checkJoin(span, end, 0, BARK, 4);
        check(end.stream().allMatch(face -> face.texture().equals(BARK)), "Flowers on trained arm");
    }

    private static void checkCache() {
        RendererAccess.INSTANCE.registerRenderer(IndigoRenderer.INSTANCE);
        var id = new Identifier("botanikos", "wisteria_test");
        try (var contents = new SpriteContents(id, new SpriteDimensions(64, 64),
                new NativeImage(64, 64, false), AnimationResourceMetadata.EMPTY)) {
            Sprite sprite = new Sprite(id, contents, 1024, 1024, 256, 256) {};
            var atlas = new WisteriaModels.Atlas(Map.of(BARK, sprite, LEAVES, sprite, SPRAY, sprite, FLOWERS, sprite));
            int[] count = {0};
            int span = EAST | WEST;
            var layout = new WisteriaBlock.Layout(span, 0, true);
            for (int i = 0; i < 32; i++) {
                var mesh = atlas.mesh(layout, i);
                check(mesh == atlas.mesh(new WisteriaBlock.Layout(span, 0, true), i), "Failed to reuse canopy");
                check(mesh != atlas.mesh(new WisteriaBlock.Layout(span, 0, false), i), "Stale training override");
                mesh.forEach(quad -> count[0]++);
            }
            check(count[0] > 0 && count[0] <= 32 * 128, "Flowering span quad budget");
            System.out.println("Wisteria Indigo span, all 32 variants combined, " + count[0] + " baked quads.");
        }
    }

    private static void checkGrowth() {
        BlockState auto = Botanikos.WISTERIA.getDefaultState();
        check(auto.get(WisteriaBlock.GROWTH) == Growth.AUTO, "Wisteria must start in automatic mode");
        check(auto.getBlock().getStateManager().getStates().size() == 3, "Unexpected saved connection states");
        BlockState stem = auto.cycle(WisteriaBlock.GROWTH);
        BlockState canopy = stem.cycle(WisteriaBlock.GROWTH);
        check(stem.get(WisteriaBlock.GROWTH) == Growth.STEM && canopy.get(WisteriaBlock.GROWTH) == Growth.CANOPY
            && canopy.cycle(WisteriaBlock.GROWTH) == auto, "Training cycle");

        Plot plot = new Plot();
        plot.cells.put(ORIGIN.down(), Blocks.STONE.getDefaultState());
        plot.verify(auto, 0, DOWN, true);
        plot.cells.put(ORIGIN.up(), auto);
        plot.verify(auto, UP, DOWN, false);
        plot.verify(canopy, UP, DOWN, true);
        plot.cells.put(ORIGIN.east(), stem);
        plot.verify(auto, UP | EAST, DOWN, true);
        plot.verify(stem, UP | EAST, DOWN, false);
        plot.cells.put(ORIGIN.east(), Blocks.STONE.getDefaultState());
        plot.verify(auto, UP, DOWN | EAST, false);
        plot.cells.remove(ORIGIN.up());
        plot.cells.put(ORIGIN.down(), canopy);
        plot.verify(auto, DOWN, EAST, true);
        plot.verify(stem, DOWN, EAST, false);
    }

    private static void checkRun(String name, int axis, int links, int solid, boolean canopy) {
        IntSummaryStatistics counts = new IntSummaryStatistics();
        List<Face> previous = WisteriaMesh.build(links, solid, canopy, 31);
        for (int variant = 0; variant < 32; variant++) {
            List<Face> mesh = WisteriaMesh.build(links, solid, canopy, variant);
            check(!previous.equals(mesh), "Repeated geometry in " + name);
            int emitted = 0;
            for (Face face : mesh) {
                var n = face.normal();
                check(Math.abs(n.dot(n) - 1) < 0.0001, "Degenerate face in " + name);
                for (Vertex v : List.of(face.a(), face.b(), face.c(), face.d())) {
                    check(v.u() >= 0 && v.u() <= 1 && v.v() >= 0 && v.v() <= 1, "UV outside " + face.texture());
                    var p = v.position();
                    check(p.x() >= 0 && p.x() <= 1 && p.y() >= 0 && p.y() <= 1 && p.z() >= 0 && p.z() <= 1,
                        "Wisteria grows outside the cell");
                }
                emitted += face.doubleSided() ? 2 : 1;
            }
            counts.accept(emitted);
            checkJoin(previous, mesh, axis, BARK, axis == 1 ? 10 : 4);
            if (canopy) checkJoin(previous, mesh, axis, LEAVES, 2);
            previous = mesh;
        }
        System.out.printf("Wisteria %s: %d-%d quads including reverse faces.%n", name, counts.getMin(), counts.getMax());
    }

    private static void checkJoin(List<Face> first, List<Face> second, int axis, String texture, int expected) {
        Set<Vertex> edge = seam(first, axis, 1, texture);
        check(edge.size() == expected && edge.equals(seam(second, axis, 0, texture)),
            "Mismatched " + texture + " joint on axis " + axis);
    }

    // Translate the shared plane to zero and identify the opposite edges of the repeating sprite.
    private static Set<Vertex> seam(List<Face> mesh, int axis, int plane, String texture) {
        Set<Vertex> edge = new HashSet<>();
        for (Face face : mesh) {
            if (!face.texture().equals(texture)) continue;
            for (Vertex v : List.of(face.a(), face.b(), face.c(), face.d())) {
                if (v.position().component(axis) == plane) {
                    edge.add(new Vertex(v.position().withComponent(axis, 0), v.u() % 1, v.v() % 1, v.tone()));
                }
            }
        }
        return edge;
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
    }

    private static final class Plot implements BlockView {
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        int reads;

        void verify(BlockState state, int links, int solid, boolean canopy) {
            reads = 0;
            var result = WisteriaBlock.survey(state, this, ORIGIN);
            check(reads == 6, "Survey must read exactly six neighbours");
            check(result.equals(new WisteriaBlock.Layout(links, solid, canopy)), "Unexpected layout " + result);
            check(state.getCollisionShape(this, ORIGIN, ShapeContext.absent()).isEmpty(), "Blocked passage");
            var shape = state.getOutlineShape(this, ORIGIN);
            Vec3d centre = new Vec3d(.5, .75, .5);
            var top = shape.raycast(new Vec3d(.5, 2, .5), centre, ORIGIN);
            var east = shape.raycast(new Vec3d(2, .75, .5), centre, ORIGIN);
            double height = ((links | solid) & UP) != 0 ? 1 : canopy ? 15.5 / 16 : 14.0 / 16;
            double reach = ((links | solid) & EAST) != 0 ? 1 : canopy ? 15.0 / 16 : 11.0 / 16;
            check(top != null && top.getSide() == Direction.UP && Math.abs(top.getPos().y - height) < .0001, "Top hit");
            check(east != null && east.getSide() == Direction.EAST && Math.abs(east.getPos().x - reach) < .0001, "Side hit");
        }

        public BlockState getBlockState(BlockPos pos) {
            reads++;
            return cells.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }

        public int getHeight() { return 384; }
        public int getBottomY() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    }
}
