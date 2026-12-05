package com.oliver.botanikos;

import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.util.function.BooleanBiFunction;

final class TopiaryShapes {
    private static final int SLICES = 8;
    private static final double SLICE = 1.0 / SLICES;
    private static final VoxelShape[][] SHAPES = {build(1), build(2), build(3)};
    private static final VoxelShape[] ASSEMBLED = {forPart(1, 0), assemble(2), assemble(3)};
    private static final VoxelShape[][] WHOLE = {{}, wholeShapes(2), wholeShapes(3)};
    private static final VoxelShape[][] PLANTED = {plantedShapes(1), plantedShapes(2), plantedShapes(3)};

    private TopiaryShapes() {
    }

    static VoxelShape forPart(int size, int part) {
        return SHAPES[size - 1][part];
    }

    static VoxelShape whole(int size, int corner) {
        return WHOLE[size - 1][corner];
    }

    static VoxelShape planted(int size, int layers) {
        return PLANTED[size - 1][layers - 1];
    }

    private static VoxelShape[] plantedShapes(int size) {
        VoxelShape[] shapes = new VoxelShape[8];
        float horizontal = TopiaryDimensions.anchorHorizontalOffset(size);
        double center = size * 0.5;
        double stemRadius = TopiaryDimensions.stemBaseRadius(size) * 1.12;
        VoxelShape extended = VoxelShapes.union(ASSEMBLED[size - 1], VoxelShapes.cuboid(center - stemRadius,
            -TopiaryDimensions.STEM_EXTENSION, center - stemRadius, center + stemRadius, 0.0, center + stemRadius));
        for (int layer = 1; layer <= shapes.length; layer++) {
            shapes[layer - 1] = extended.offset(horizontal, TopiaryDimensions.anchorVerticalOffset(layer), horizontal);
        }
        return shapes;
    }

    private static VoxelShape[] wholeShapes(int size) {
        VoxelShape shape = ASSEMBLED[size - 1];
        if (size == 3) {
            return new VoxelShape[]{shape.offset(-1, 0, -1)};
        }
        return new VoxelShape[]{shape, shape.offset(-1, 0, 0), shape.offset(0, 0, -1), shape.offset(-1, 0, -1)};
    }

    private static VoxelShape assemble(int size) {
        VoxelShape shape = VoxelShapes.empty();
        for (int part = 0; part < size * size * size; part++) {
            shape = VoxelShapes.combine(shape, forPart(size, part).offset(part % size, part / (size * size),
                part / size % size), BooleanBiFunction.OR);
        }
        return shape.simplify();
    }

    private static VoxelShape[] build(int size) {
        VoxelShape[] shapes = new VoxelShape[size * size * size];
        double center = size * 0.5;
        double radius = (center - TopiaryDimensions.CROWN_SIDE_INSET) * SLICES;
        double base = TopiaryDimensions.crownClearance(size);
        double apex = size - TopiaryDimensions.CROWN_TOP_INSET;
        double crownCenter = (base + apex) * 0.5;
        double crownRadius = (apex - base) * 0.5;
        double stemRadius = TopiaryDimensions.stemBaseRadius(size) * 1.12;
        for (int part = 0; part < shapes.length; part++) {
            int cellX = part % size;
            int cellY = part / (size * size);
            int cellZ = part / size % size;
            VoxelShape shape = cellY == 0
                ? stem(center, stemRadius, TopiaryDimensions.stemTop(size), cellX, cellZ)
                : VoxelShapes.empty();
            double centerX = (center - cellX) * SLICES - 0.5;

            for (int y = 0; y < SLICES; y++) {
                double bottom = Math.max(y * SLICE, base - cellY);
                double top = Math.min((y + 1) * SLICE, apex - cellY);
                if (bottom >= top) {
                    continue;
                }
                double dy = (cellY + (bottom + top) * 0.5 - crownCenter) / crownRadius;
                double ringSquared = radius * radius * (1.0 - dy * dy);
                for (int z = 0; z < SLICES; z++) {
                    double dz = (cellZ - center) * SLICES + z + 0.5;
                    double remaining = ringSquared - dz * dz;
                    if (remaining < 0.0) {
                        continue;
                    }
                    double reach = Math.sqrt(remaining);
                    int start = Math.max(0, (int) Math.ceil(centerX - reach));
                    int end = Math.min(SLICES, (int) Math.floor(centerX + reach) + 1);
                    if (start < end) {
                        shape = VoxelShapes.union(shape, VoxelShapes.cuboid(start * SLICE, bottom,
                            z * SLICE, end * SLICE, top, (z + 1) * SLICE));
                    }
                }
            }
            shapes[part] = shape;
        }
        return shapes;
    }

    private static VoxelShape stem(double center, double radius, double height, int cellX, int cellZ) {
        double west = Math.max(0.0, center - radius - cellX);
        double east = Math.min(1.0, center + radius - cellX);
        double north = Math.max(0.0, center - radius - cellZ);
        double south = Math.min(1.0, center + radius - cellZ);
        return west < east && north < south ? VoxelShapes.cuboid(west, 0.0, north, east, height, south)
            : VoxelShapes.empty();
    }
}
