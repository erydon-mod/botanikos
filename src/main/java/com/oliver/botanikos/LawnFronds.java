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
import net.minecraft.util.math.MathHelper;

final class LawnFronds {
    private static final int SLOTS_PER_AXIS = 4;
    private static final int SLOT_COUNT = SLOTS_PER_AXIS * SLOTS_PER_AXIS;
    private static final int ATLAS_SLOTS = LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS;
    private static final int MIN_ROOTS = 16;
    private static final int MAX_ROOTS = 18;

    private LawnFronds() {
    }

    static Mesh[] bake(Renderer renderer, Sprite sprite) {
        Mesh[] tiles = new Mesh[LawnSurfaceModel.TILE_COUNT * LawnSurfaceModel.TILE_COUNT];
        RenderMaterial material = renderer.materialFinder()
            .blendMode(BlendMode.CUTOUT)
            .ambientOcclusion(TriState.FALSE)
            .disableDiffuse(true)
            .find();
        for (int tile = 0; tile < tiles.length; tile++) {
            MeshBuilder mesh = renderer.meshBuilder();
            Random random = new Random(0xB074A1C05L + tile * 0x9E3779B9L);
            bakeTile(mesh.getEmitter(), sprite, material, tile, random);
            tiles[tile] = mesh.build();
        }
        return tiles;
    }

    private static void bakeTile(QuadEmitter emitter, Sprite sprite, RenderMaterial material, int tile, Random random) {
        int[] slots = new int[SLOT_COUNT];
        for (int slot = 0; slot < slots.length; slot++) {
            int swap = random.nextInt(slot + 1);
            slots[slot] = slots[swap];
            slots[swap] = slot;
        }

        int roots = MIN_ROOTS + random.nextInt(MAX_ROOTS - MIN_ROOTS + 1);
        float[] rootsX = new float[roots];
        float[] rootsZ = new float[roots];
        for (int root = 0; root < roots; root++) {
            // Pick the most open of several random spots so sprouts are even without forming rows.
            float bestSpacing = -1.0f;
            for (int attempt = 0; attempt < 12; attempt++) {
                float x = 0.055f + 0.89f * random.nextFloat();
                float z = 0.092f + 0.855f * random.nextFloat();
                float spacing = Float.POSITIVE_INFINITY;
                for (int neighbor = 0; neighbor < root; neighbor++) {
                    float dx = x - rootsX[neighbor];
                    float dz = z - rootsZ[neighbor];
                    spacing = Math.min(spacing, dx * dx + dz * dz);
                }
                if (spacing > bestSpacing) {
                    bestSpacing = spacing;
                    rootsX[root] = x;
                    rootsZ[root] = z;
                }
            }
        }

        for (int root = 0; root < roots; root++) {
            float angle = (random.nextFloat() - 0.5f) * 0.87f;
            float dx = MathHelper.cos(angle);
            float dz = MathHelper.sin(angle);
            float halfWidth = 0.0525f + 0.0325f * random.nextFloat();
            float height = (1.55f + 0.45f * random.nextFloat()) / 16.0f;
            float lean = 0.0375f + 0.0325f * random.nextFloat();
            int slot = root < SLOT_COUNT ? slots[root] : random.nextInt(SLOT_COUNT);
            emitCard(emitter, sprite, material, tile, slot, rootsX[root], rootsZ[root], dx, dz, halfWidth, height, lean);
            if (random.nextFloat() < 0.27f) {
                int crossedSlot = (slot + 5) % SLOT_COUNT;
                emitCard(emitter, sprite, material, tile, crossedSlot, rootsX[root], rootsZ[root], -dz, dx,
                    halfWidth * 0.78f, height * 0.9f, lean);
            }
        }
    }

    private static void emitCard(QuadEmitter emitter, Sprite sprite, RenderMaterial material, int tile, int slot,
                                 float x, float z, float dx, float dz, float halfWidth, float height, float lean) {
        float rightX = MathHelper.clamp(dx * halfWidth, -x, 1.0f - x);
        float leftX = MathHelper.clamp(-dx * halfWidth, -x, 1.0f - x);
        float rightZ = MathHelper.clamp(dz * halfWidth, -z, 1.0f - z);
        float leftZ = MathHelper.clamp(-dz * halfWidth, -z, 1.0f - z);
        float northLean = Math.min(lean, z + Math.min(leftZ, rightZ));

        int atlasX = tile % LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS + slot % SLOTS_PER_AXIS;
        int atlasZ = tile / LawnSurfaceModel.TILE_COUNT * SLOTS_PER_AXIS + slot / SLOTS_PER_AXIS;
        // Sample inside each cutout so adjacent slots cannot bleed into card edges.
        float u0 = MathHelper.lerp((atlasX + 0.03125f) / ATLAS_SLOTS, sprite.getMinU(), sprite.getMaxU());
        float u1 = MathHelper.lerp((atlasX + 0.96875f) / ATLAS_SLOTS, sprite.getMinU(), sprite.getMaxU());
        float v0 = MathHelper.lerp((atlasZ + 0.03125f) / ATLAS_SLOTS, sprite.getMinV(), sprite.getMaxV());
        float v1 = MathHelper.lerp((atlasZ + 0.96875f) / ATLAS_SLOTS, sprite.getMinV(), sprite.getMaxV());

        float x0 = x + leftX;
        float x1 = x + rightX;
        float z0 = z + leftZ;
        float z1 = z + rightZ;
        emitter.pos(0, x0, 0.0f, z0).uv(0, u0, v1)
            .pos(1, x1, 0.0f, z1).uv(1, u1, v1)
            .pos(2, x1, height, z1 - northLean).uv(2, u1, v0)
            .pos(3, x0, height, z0 - northLean).uv(3, u0, v0)
            .material(material).colorIndex(2).color(-1, -1, -1, -1).emit();
        emitter.pos(0, x1, 0.0f, z1).uv(0, u1, v1)
            .pos(1, x0, 0.0f, z0).uv(1, u0, v1)
            .pos(2, x0, height, z0 - northLean).uv(2, u0, v0)
            .pos(3, x1, height, z1 - northLean).uv(3, u1, v0)
            .material(material).colorIndex(2).color(-1, -1, -1, -1).emit();
    }
}
