package com.oliver.botanikos;

import java.util.Random;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

final class LawnFronds {
    private static final int SLOTS_PER_AXIS = 4;
    private static final int SLOT_COUNT = SLOTS_PER_AXIS * SLOTS_PER_AXIS;
    private static final int ATLAS_SLOTS = LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS;
    private static final int MIN_ROOTS = 48;
    private static final int MAX_ROOTS = 54;
    private static final int TILES = LawnSurfaceModel.TILE_COUNT;
    private static final float SPACING_RADIUS = 0.25f;
    private static final float[] LEAN_PER_HEIGHT = {
        (float) Math.tan(Math.toRadians(19.0)),
        (float) Math.tan(Math.toRadians(28.0)),
        (float) Math.tan(Math.toRadians(37.0))
    };

    private LawnFronds() {
    }

    private static final Root[][] ROOTS = scatterRoots();

    static Mesh[] bake(Renderer renderer, Sprite sprite, Direction facing) {
        Root[][] roots = ROOTS;
        Mesh[] tiles = new Mesh[roots.length];
        RenderMaterial material = renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT)
            .ambientOcclusion(TriState.FALSE)
            .find();
        for (int tile = 0; tile < tiles.length; tile++) {
            MeshBuilder mesh = renderer.meshBuilder();
            Random random = new Random(0xB074A1C05L + tile * 0x9E3779B9L);
            bakeTile(mesh.getEmitter(), sprite, material, tile, random, roots[tile], facing);
            tiles[tile] = mesh.build();
        }
        return tiles;
    }

    private record Root(float x, float z) {
    }

    // Distribute one new root per tile per round. At the outside of the sheet,
    // the next tile is the first one on the opposite edge of the six-block repeat.
    private static Root[][] scatterRoots() {
        Random random = new Random(0xB074A1C05L);
        Root[][] roots = new Root[TILES * TILES][];
        for (int tile = 0; tile < roots.length; tile++) {
            roots[tile] = new Root[MIN_ROOTS + random.nextInt(MAX_ROOTS - MIN_ROOTS + 1)];
        }
        for (int round = 0; round < MAX_ROOTS; round++) {
            int first = random.nextInt(roots.length);
            for (int index = 0; index < roots.length; index++) {
                int tile = (first + index) % roots.length;
                if (round >= roots[tile].length) {
                    continue;
                }
                float bestSpacing = -1.0f;
                float bestX = 0.0f;
                float bestZ = 0.0f;
                for (int attempt = 0; attempt < 12; attempt++) {
                    float x = random.nextFloat();
                    float z = random.nextFloat();
                    float spacing = rootSpacing(roots, tile, x, z);
                    if (spacing > bestSpacing) {
                        bestSpacing = spacing;
                        bestX = x;
                        bestZ = z;
                    }
                }
                roots[tile][round] = new Root(bestX, bestZ);
            }
        }
        return roots;
    }

    private static float rootSpacing(Root[][] roots, int tile, float x, float z) {
        float nearest = SPACING_RADIUS * SPACING_RADIUS;
        for (int dz = MathHelper.floor(z - SPACING_RADIUS); dz <= MathHelper.floor(z + SPACING_RADIUS); dz++) {
            int row = Math.floorMod(tile / TILES + dz, TILES) * TILES;
            for (int dx = MathHelper.floor(x - SPACING_RADIUS); dx <= MathHelper.floor(x + SPACING_RADIUS); dx++) {
                for (Root other : roots[row + Math.floorMod(tile % TILES + dx, TILES)]) {
                    if (other == null) {
                        break;
                    }
                    float distX = x - (other.x + dx);
                    float distZ = z - (other.z + dz);
                    nearest = Math.min(nearest, distX * distX + distZ * distZ);
                }
            }
        }
        return nearest;
    }

    private static void bakeTile(QuadEmitter emitter, Sprite sprite, RenderMaterial material, int tile, Random random,
                                 Root[] roots, Direction facing) {
        int[] slots = new int[SLOT_COUNT];
        for (int slot = 0; slot < slots.length; slot++) {
            int swap = random.nextInt(slot + 1);
            slots[slot] = slots[swap];
            slots[swap] = slot;
        }

        int firstPitch = random.nextInt(LEAN_PER_HEIGHT.length);
        for (int root = 0; root < roots.length; root++) {
            float angle = (random.nextFloat() - 0.5f) * 0.87f;
            float dx = MathHelper.cos(angle);
            float dz = MathHelper.sin(angle);
            float halfWidth = 0.039f + 0.022f * random.nextFloat();
            float height = (1.55f + 0.45f * random.nextFloat()) / 16.0f;
            float lean = height * LEAN_PER_HEIGHT[(firstPitch + root) % LEAN_PER_HEIGHT.length];
            int slot = root < SLOT_COUNT ? slots[root] : random.nextInt(SLOT_COUNT);
            Root position = roots[root];
            emitCard(emitter, sprite, material, facing, tile, slot, position.x, position.z, dx, dz, halfWidth, height, lean);
            if (random.nextFloat() < 0.27f) {
                int crossedSlot = (slot + 5) % SLOT_COUNT;
                emitCard(emitter, sprite, material, facing, tile, crossedSlot, position.x, position.z, -dz, dx,
                    halfWidth * 0.78f, height * 0.9f, lean * 0.9f);
            }
        }
    }

    private static void emitCard(QuadEmitter emitter, Sprite sprite, RenderMaterial material, Direction facing, int tile, int slot,
                                 float x, float z, float dx, float dz, float halfWidth, float height, float lean) {
        // The root owns the whole blade, including the portion leaning over a tile edge.
        float sideX = dx * halfWidth;
        float sideZ = dz * halfWidth;

        int atlasX = tile % LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS + slot % SLOTS_PER_AXIS;
        int atlasZ = tile / LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS + slot / SLOTS_PER_AXIS;
        // Sample inside each cutout so adjacent slots cannot bleed into card edges.
        float u0 = MathHelper.lerp((atlasX + 0.03125f) / ATLAS_SLOTS, sprite.getMinU(), sprite.getMaxU());
        float u1 = MathHelper.lerp((atlasX + 0.96875f) / ATLAS_SLOTS, sprite.getMinU(), sprite.getMaxU());
        float v0 = MathHelper.lerp((atlasZ + 0.03125f) / ATLAS_SLOTS, sprite.getMinV(), sprite.getMaxV());
        float v1 = MathHelper.lerp((atlasZ + 0.96875f) / ATLAS_SLOTS, sprite.getMinV(), sprite.getMaxV());

        float x0 = x - sideX;
        float x1 = x + sideX;
        float z0 = z - sideZ;
        float z1 = z + sideZ;
        // Cross the bottom edge with the root-to-tip vector. The back uses the opposite normal.
        float nx = -dz * height;
        float ny = dx * lean;
        float nz = dx * height;
        float normalScale = 1.0f / MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
        nx *= normalScale;
        ny *= normalScale;
        nz *= normalScale;
        // Bake each orientation once at full height. Flat full lawns can submit
        // the mesh as-is, and a grade only needs a vertical translation.
        float tipX0 = turnX(facing, x0, z0 - lean, 1);
        float tipX1 = turnX(facing, x1, z1 - lean, 1);
        float tipZ0 = turnZ(facing, x0, z0 - lean, 1);
        float tipZ1 = turnZ(facing, x1, z1 - lean, 1);
        float rootX0 = turnX(facing, x0, z0, 1);
        float rootX1 = turnX(facing, x1, z1, 1);
        float rootZ0 = turnZ(facing, x0, z0, 1);
        float rootZ1 = turnZ(facing, x1, z1, 1);
        float turnedX = turnX(facing, nx, nz, 0);
        nz = turnZ(facing, nx, nz, 0);
        nx = turnedX;
        emitter.pos(0, rootX0, 1, rootZ0).uv(0, u0, v1)
            .pos(1, rootX1, 1, rootZ1).uv(1, u1, v1)
            .pos(2, tipX1, 1 + height, tipZ1).uv(2, u1, v0)
            .pos(3, tipX0, 1 + height, tipZ0).uv(3, u0, v0)
            .normal(0, nx, ny, nz).normal(1, nx, ny, nz).normal(2, nx, ny, nz).normal(3, nx, ny, nz)
            .cullFace(Direction.UP).material(material).colorIndex(2).color(-1, -1, -1, -1).emit();
        emitter.pos(0, rootX1, 1, rootZ1).uv(0, u1, v1)
            .pos(1, rootX0, 1, rootZ0).uv(1, u0, v1)
            .pos(2, tipX0, 1 + height, tipZ0).uv(2, u0, v0)
            .pos(3, tipX1, 1 + height, tipZ1).uv(3, u1, v0)
            .normal(0, -nx, -ny, -nz).normal(1, -nx, -ny, -nz).normal(2, -nx, -ny, -nz).normal(3, -nx, -ny, -nz)
            .cullFace(Direction.UP).material(material).colorIndex(2).color(-1, -1, -1, -1).emit();
    }

    private static float turnX(Direction facing, float x, float z, float span) {
        return switch (facing) {
            case NORTH -> x;
            case EAST -> span - z;
            case SOUTH -> span - x;
            case WEST -> z;
            default -> throw new IllegalArgumentException("Expected a horizontal facing");
        };
    }

    private static float turnZ(Direction facing, float x, float z, float span) {
        return switch (facing) {
            case NORTH -> z;
            case EAST -> x;
            case SOUTH -> span - z;
            case WEST -> span - x;
            default -> throw new IllegalArgumentException("Expected a horizontal facing");
        };
    }
}
