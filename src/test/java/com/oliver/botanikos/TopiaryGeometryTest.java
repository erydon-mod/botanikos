package com.oliver.botanikos;

import java.util.Locale;
import net.minecraft.block.ShapeContext;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EmptyBlockView;

public final class TopiaryGeometryTest {
    public static void main(String[] args) {
        for (TopiaryForm form : TopiaryForm.values()) {
            for (TopiaryMesh.Species species : TopiaryMesh.Species.values()) {
                Identifier id = new Identifier("botanikos", form.blockPath(species.name().toLowerCase(Locale.ROOT)));
                TopiaryBlock plant = (TopiaryBlock) Registries.BLOCK.get(id);
                check(plant.asItem() == Registries.ITEM.get(id) && plant.getStateManager().getStates().size() == 24, id.toString());
                check(plant.canonicalBlock() == plant, "Unexpected legacy block " + id);
                for (int size = 1; size <= 3; size++) {
                    checkMesh(form, species, size);
                    for (int layers = 1; layers <= 8; layers++) {
                        checkOutline(plant, form, size, layers);
                    }
                }
            }
        }
        System.out.println("Topiary geometry passed for 18 meshes and 144 planted states.");
    }

    private static void checkMesh(TopiaryForm form, TopiaryMesh.Species species, int size) {
        var cells = TopiaryMesh.build(size, species, form);
        check(cells.size() == size * size * size, "Missing mesh cells");
        float widest = 0, top = 0, bottom = 0;
        boolean sprigs = false;
        for (int i = 0; i < cells.size(); i++) {
            for (var face : cells.get(i)) {
                var n = face.normal();
                check(Float.isFinite(n.dot(n)), "Invalid face normal in " + form + " " + size);
                sprigs |= face.sprig();
                for (var vertex : new TopiaryMesh.Vertex[]{face.a(), face.b(), face.c(), face.d()}) {
                    var p = vertex.position();
                    check(vertex.u() >= 0 && vertex.u() <= 1 && vertex.v() >= 0 && vertex.v() <= 1, "UV outside sprite");
                    float y = p.y() + i / (size * size);
                    if (face.shell() == 0) {
                        widest = Math.max(widest, p.x() + i % size - size * 0.5f);
                        top = Math.max(top, y);
                    } else if (face.stem()) {
                        bottom = Math.min(bottom, y);
                    }
                }
            }
        }
        check(sprigs && bottom == -0.125f, "Missing shoots or stacking stem");
        check(Math.abs(top - (size - TopiaryDimensions.CROWN_TOP_INSET)) < 0.0001, "Crown height");
        check(Math.abs(widest - form.radius(size)) < 0.01, "Crown width");
    }

    private static void checkOutline(TopiaryBlock plant, TopiaryForm form, int size, int layers) {
        var state = plant.getDefaultState().with(TopiaryBlock.SIZE, size).with(TopiaryBlock.LAYERS, layers);
        var world = EmptyBlockView.INSTANCE;
        var pos = BlockPos.ORIGIN;
        var shape = state.getOutlineShape(world, pos);
        check(state.getCollisionShape(world, pos, ShapeContext.absent()).isEmpty(), "Blocked passage");
        double offset = (layers - 8) / 8.0;
        double tip = offset + size - TopiaryDimensions.CROWN_TOP_INSET;
        var hit = shape.raycast(new Vec3d(0.5, tip + 1, 0.5), new Vec3d(0.5, offset, 0.5), pos);
        check(hit != null && hit.getSide() == Direction.UP && Math.abs(hit.getPos().y - tip) < 0.0001, "Stacking hit");
        check(Math.abs(shape.getMin(Direction.Axis.Y) - (offset - 0.125)) < 0.0001, "Layer seating");
        for (double h : new double[]{0.18, 0.50, 0.85}) {
            double base = offset + TopiaryDimensions.crownClearance(size);
            double y = base + (tip - base) * h;
            var side = shape.raycast(new Vec3d(3, y, 0.5), new Vec3d(0.5, y, 0.5), pos);
            double radius = form.radius(size) * form.profile((float) h);
            check(side != null && Math.abs(side.getPos().x - 0.5 - radius) <= 0.125, "Selection misses " + form);
        }
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
    }
}
