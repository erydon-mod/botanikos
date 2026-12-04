package com.oliver.botanikos;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

final class LawnSurfaceModel extends ForwardingBakedModel {
    static final int TILE_COUNT = 6;

    private final RenderContext.QuadTransform[] tileTransforms = new RenderContext.QuadTransform[TILE_COUNT * TILE_COUNT];
    private final Mesh[] frondMeshes;
    private final int[] frondTiles = new int[TILE_COUNT * TILE_COUNT];
    private final RenderContext.QuadTransform placeFronds;

    LawnSurfaceModel(BakedModel model, Direction facing, Sprite sprite, UnaryOperator<RenderMaterial> frondMaterial,
                     Mesh[] frondMeshes, float surfaceY) {
        wrapped = model;
        this.frondMeshes = frondMeshes;
        boolean swapAxes = facing == Direction.EAST || facing == Direction.WEST;
        boolean reverseU = facing == Direction.SOUTH || facing == Direction.WEST;
        boolean reverseV = facing == Direction.SOUTH || facing == Direction.EAST;
        float[] uEdges = tileEdges(sprite.getMinU(), sprite.getMaxU());
        float[] vEdges = tileEdges(sprite.getMinV(), sprite.getMaxV());

        placeFronds = quad -> {
            float normalU = quad.normalX(0);
            float normalY = quad.normalY(0);
            float normalV = quad.normalZ(0);
            float turnedU = reverseU ? -normalU : normalU;
            float turnedV = reverseV ? -normalV : normalV;
            float normalX = swapAxes ? turnedV : turnedU;
            float normalZ = swapAxes ? turnedU : turnedV;
            for (int vertex = 0; vertex < 4; vertex++) {
                float east = quad.x(vertex);
                float south = quad.z(vertex);
                float x = swapAxes ? (reverseV ? 1.0f - south : south) : (reverseU ? 1.0f - east : east);
                float z = swapAxes ? (reverseU ? 1.0f - east : east) : (reverseV ? 1.0f - south : south);
                quad.pos(vertex, x, quad.y(vertex) + surfaceY, z);
                quad.normal(vertex, normalX, normalY, normalZ);
            }
            if (surfaceY == 1.0f) {
                quad.cullFace(Direction.UP);
            }
            return true;
        };

        // Select tiles and corners in the same coordinate system as the rotated artwork.
        for (int z = 0; z < TILE_COUNT; z++) {
            for (int x = 0; x < TILE_COUNT; x++) {
                int tileU = swapAxes ? z : x;
                int tileV = swapAxes ? x : z;
                if (reverseU) {
                    tileU = TILE_COUNT - 1 - tileU;
                }
                if (reverseV) {
                    tileV = TILE_COUNT - 1 - tileV;
                }
                float uNear = uEdges[tileU + (reverseU ? 1 : 0)];
                float uFar = uEdges[tileU + (reverseU ? 0 : 1)];
                float vNear = vEdges[tileV + (reverseV ? 1 : 0)];
                float vFar = vEdges[tileV + (reverseV ? 0 : 1)];

                int worldTile = z * TILE_COUNT + x;
                frondTiles[worldTile] = tileV * TILE_COUNT + tileU;
                tileTransforms[worldTile] = quad -> {
                    if (quad.colorIndex() == 2) {
                        if (frondMeshes != null) {
                            return false;
                        }
                        quad.material(frondMaterial.apply(quad.material()));
                    } else if (quad.colorIndex() == 1 && quad.lightFace() == Direction.UP) {
                        for (int vertex = 0; vertex < 4; vertex++) {
                            boolean east = quad.x(vertex) > 0.5f;
                            boolean south = quad.z(vertex) > 0.5f;
                            boolean farU = swapAxes ? south : east;
                            boolean farV = swapAxes ? east : south;
                            quad.uv(vertex, farU ? uFar : uNear, farV ? vFar : vNear);
                        }
                    }
                    return true;
                };
            }
        }
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockRenderView world, BlockState state, BlockPos pos,
                               Supplier<Random> randomSupplier, RenderContext context) {
        int x = Math.floorMod(pos.getX(), TILE_COUNT);
        int z = Math.floorMod(pos.getZ(), TILE_COUNT);
        int worldTile = z * TILE_COUNT + x;
        context.pushTransform(tileTransforms[worldTile]);
        try {
            super.emitBlockQuads(world, state, pos, randomSupplier, context);
        } finally {
            context.popTransform();
        }
        if (frondMeshes != null) {
            context.pushTransform(placeFronds);
            try {
                frondMeshes[frondTiles[worldTile]].outputTo(context.getEmitter());
            } finally {
                context.popTransform();
            }
        }
    }

    private static float[] tileEdges(float min, float max) {
        float[] edges = new float[TILE_COUNT + 1];
        // Internal tile edges are shared exactly. The atlas edges stay just inside the sprite.
        edges[0] = Math.nextUp(min);
        for (int tile = 1; tile < TILE_COUNT; tile++) {
            edges[tile] = MathHelper.lerp((float) tile / TILE_COUNT, min, max);
        }
        edges[TILE_COUNT] = Math.nextDown(max);
        return edges;
    }
}
