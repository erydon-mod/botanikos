package com.oliver.botanikos;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

final class LawnSurfaceModel extends ForwardingBakedModel {
    static final int TILE_COUNT = 6;
    private static final int UP_FACE = 1 << 4;
    private static final int DOWN_FACE = 1 << 5;

    private final RenderContext.QuadTransform[] tileTransforms = new RenderContext.QuadTransform[TILE_COUNT * TILE_COUNT];
    private final LawnSlopeSurface.TopUv[] tileUvs = new LawnSlopeSurface.TopUv[TILE_COUNT * TILE_COUNT];
    private final Mesh[] frondMeshes;
    private final UnaryOperator<RenderMaterial> frondMaterial;
    private final int[] frondTiles = new int[TILE_COUNT * TILE_COUNT];
    private final RenderContext.QuadTransform[] placeFronds = new RenderContext.QuadTransform[LawnSlopeSurface.MASK_COUNT];
    private final RenderMaterial slopeMaterial;
    private final float surfaceY;
    private final float dropScale;
    private final int layers;

    LawnSurfaceModel(BakedModel model, Direction facing, Sprite sprite, UnaryOperator<RenderMaterial> frondMaterial,
                     Mesh[] frondMeshes, float surfaceY) {
        wrapped = model;
        this.frondMeshes = frondMeshes;
        this.frondMaterial = frondMaterial;
        this.surfaceY = surfaceY;
        dropScale = LawnSlopeSurface.dropScale(surfaceY);
        layers = Math.round(surfaceY / LawnSlope.STEP_HEIGHT);
        Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        slopeMaterial = renderer == null ? null : renderer.materialFinder()
            .ambientOcclusion(model.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE).find();
        boolean swapAxes = facing == Direction.EAST || facing == Direction.WEST;
        boolean reverseU = facing == Direction.SOUTH || facing == Direction.WEST;
        boolean reverseV = facing == Direction.SOUTH || facing == Direction.EAST;
        float[] uEdges = tileEdges(sprite.getMinU(), sprite.getMaxU());
        float[] vEdges = tileEdges(sprite.getMinV(), sprite.getMaxV());

        for (int slope = 0; slope < placeFronds.length; slope++) {
            if (!LawnSlopeSurface.hasGeometry(slope)) {
                continue;
            }
            int mask = slope;
            placeFronds[slope] = quad -> {
                float normalU = quad.normalX(0);
                float normalY = quad.normalY(0);
                float normalV = quad.normalZ(0);
                float turnedU = reverseU ? -normalU : normalU;
                float turnedV = reverseV ? -normalV : normalV;
                float normalX = swapAxes ? turnedV : turnedU;
                float normalZ = swapAxes ? turnedU : turnedV;
                float rootY = surfaceY;
                if (mask != 0) {
                    // Bed the full root edge into the turf. Both faces move together and retain their pitch.
                    float drop = 0.0f;
                    for (int corner = 0; corner < 2; corner++) {
                        float u = quad.x(corner);
                        float v = quad.z(corner);
                        float rootX = swapAxes ? flip(v, reverseV) : flip(u, reverseU);
                        float rootZ = swapAxes ? flip(u, reverseU) : flip(v, reverseV);
                        // A blade can reach over the edge. Its bed follows the turf of its owning block.
                        drop = Math.max(drop, LawnSlope.drop(mask,
                            MathHelper.clamp(rootX, 0.0f, 1.0f), MathHelper.clamp(rootZ, 0.0f, 1.0f)));
                    }
                    rootY -= drop * dropScale;
                }
                for (int vertex = 0; vertex < 4; vertex++) {
                    float east = quad.x(vertex);
                    float south = quad.z(vertex);
                    float x = swapAxes ? flip(south, reverseV) : flip(east, reverseU);
                    float z = swapAxes ? flip(east, reverseU) : flip(south, reverseV);
                    quad.pos(vertex, x, quad.y(vertex) + rootY, z);
                    quad.normal(vertex, normalX, normalY, normalZ);
                }
                if (surfaceY == 1.0f && mask == 0) {
                    quad.cullFace(Direction.UP);
                }
                return true;
            };
        }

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
                tileUvs[worldTile] = new LawnSlopeSurface.TopUv(swapAxes, uNear, uFar, vNear, vFar);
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
        int mask = slopeMaterial == null ? 0 : LawnSlope.mask(world, pos, layers);
        boolean fullHeight = surfaceY == 1.0f;
        BlockPos abovePos = fullHeight && mask == 0 ? pos.up() : null;
        BlockState above = abovePos == null ? null : world.getBlockState(abovePos);
        BlockState below = context.isFaceCulled(Direction.DOWN) ? null : world.getBlockState(pos.down());
        int hiddenFaces = verticalCullFaces(below, above, fullHeight)
            | (fullHeight ? sharedFullLawnWalls(world, pos, context) : 0);
        boolean restoreRoof = false;
        boolean buriedFronds = (hiddenFaces & UP_FACE) != 0;
        if (above != null && !buriedFronds) {
            boolean culledRoof = context.isFaceCulled(Direction.UP);
            if (culledRoof || above.contains(Properties.LAYERS)) {
                // The conservative culling plateau is narrower than the visible flat roof.
                boolean fullCover = culledRoof ? LawnSlope.hasFullLowerFace(world, abovePos, above)
                    : LawnSlope.isFullWidthLayer(world, abovePos, above);
                restoreRoof = culledRoof && !fullCover;
                buriedFronds = fullCover;
            }
        }
        // Bevels and partial layers have no UP cull face. Give their dry blades the same
        // minimum light from above the turf as flat full lawn, even if the soil cell is dark.
        boolean sampleRoofLight = restoreRoof
            || ((!fullHeight || mask != 0) && state.getFluidState().isEmpty());
        int roofLight = sampleRoofLight ? WorldRenderer.getLightmapCoordinates(world, pos.up()) : 0;
        RenderContext.QuadTransform tileTransform = tileTransforms[worldTile];
        boolean hideBakedFronds = buriedFronds && frondMeshes == null;
        boolean lightBakedFronds = sampleRoofLight && frondMeshes == null;
        boolean vanillaBody = fullHeight && slopeMaterial != null && wrapped.isVanillaAdapter() && !context.hasTransform();
        // A plain baked model skips shared faces before lookup; wrapped models still run their own FRAPI transforms.
        int transformFaces = vanillaBody ? 0 : hiddenFaces;
        boolean flatBody = mask == 0 && transformFaces == 0 && !hideBakedFronds && !lightBakedFronds;
        RenderContext.QuadTransform bodyTransform = flatBody ? tileTransform : quad -> {
            Direction side = quad.cullFace();
            if (side != null && (transformFaces & faceBit(side)) != 0) {
                return false;
            }
            if (quad.colorIndex() == 2) {
                if (hideBakedFronds) {
                    return false;
                }
                if (mask != 0 && frondMeshes == null) {
                    for (int vertex = 0; vertex < 4; vertex++) {
                        float vx = quad.x(vertex);
                        float vz = quad.z(vertex);
                        quad.pos(vertex, vx, quad.y(vertex) - LawnSlope.drop(mask, vx, vz) * dropScale, vz);
                    }
                    quad.cullFace(null);
                }
                if (lightBakedFronds) {
                    for (int vertex = 0; vertex < 4; vertex++) {
                        quad.lightmap(vertex, roofLight);
                    }
                }
            } else {
                if ((mask != 0 && quad.colorIndex() == 1 && quad.lightFace() == Direction.UP)
                    || (side != null && side.getAxis().isHorizontal() && LawnSlopeSurface.variesFromFlat(mask, side))) {
                    return false;
                }
            }
            return tileTransform.transform(quad);
        };
        if (vanillaBody) {
            emitVanillaBody(state, randomSupplier, context, hiddenFaces, mask, bodyTransform);
        } else {
            context.pushTransform(bodyTransform);
            try {
                super.emitBlockQuads(world, state, pos, randomSupplier, context);
            } finally {
                context.popTransform();
            }
        }
        if (mask != 0) {
            emitGrade(world, state, pos, randomSupplier, context, mask, tileUvs[worldTile]);
        } else if (slopeMaterial != null) {
            if (restoreRoof) {
                emitRoof(state, randomSupplier, context, 0, tileUvs[worldTile], roofLight);
            }
            if (state.isOf(Botanikos.MOWED_LAWN)) {
                restoreExposedFlatSides(world, state, pos, randomSupplier, context);
            }
        }
        if (frondMeshes != null && !buriedFronds) {
            RenderContext.QuadTransform frondPlacement = placeFronds[mask];
            context.pushTransform(sampleRoofLight ? quad -> {
                if (!frondPlacement.transform(quad)) {
                    return false;
                }
                quad.cullFace(null);
                for (int vertex = 0; vertex < 4; vertex++) {
                    quad.lightmap(vertex, roofLight);
                }
                return true;
            } : frondPlacement);
            try {
                frondMeshes[frondTiles[worldTile]].outputTo(context.getEmitter());
            } finally {
                context.popTransform();
            }
        }
    }

    private static int sharedFullLawnWalls(BlockRenderView world, BlockPos pos, RenderContext context) {
        int shared = 0;
        BlockPos.Mutable adjacent = new BlockPos.Mutable();
        for (Direction side : LawnSlopeSurface.SIDES) {
            if (context.isFaceCulled(side)) {
                continue;
            }
            BlockState neighbor = world.getBlockState(adjacent.set(pos, side));
            if (isFullLawn(neighbor)) {
                shared |= LawnSlopeSurface.sideBit(side);
            }
        }
        return shared;
    }

    static int verticalCullFaces(BlockState below, BlockState above, boolean fullHeight) {
        // A Botanikos layer has a continuous underside, and any full lawn below it stays flat through that contact.
        int faces = isFullLawn(below) ? DOWN_FACE : 0;
        if (fullHeight && above != null && (above.isOf(Botanikos.MOWED_LAWN) || above.isOf(Botanikos.MOWED_LAWN_LAYER))) {
            faces |= UP_FACE;
        }
        return faces;
    }

    private static boolean isFullLawn(BlockState state) {
        return state != null && (state.isOf(Botanikos.MOWED_LAWN)
            || (state.isOf(Botanikos.MOWED_LAWN_LAYER) && state.get(MowedLawnLayerBlock.LAYERS) == 8));
    }

    static int faceBit(Direction side) {
        return switch (side) {
            case UP -> UP_FACE;
            case DOWN -> DOWN_FACE;
            default -> LawnSlopeSurface.sideBit(side);
        };
    }

    private void emitVanillaBody(BlockState state, Supplier<Random> randomSupplier, RenderContext context,
                                 int hiddenFaces, int mask, RenderContext.QuadTransform transform) {
        QuadEmitter emitter = context.getEmitter();
        for (int face = 0; face <= ModelHelper.NULL_FACE_ID; face++) {
            Direction side = ModelHelper.faceFromIndex(face);
            if (side != null) {
                boolean replacedRoof = mask != 0 && side == Direction.UP;
                boolean replacedWall = mask != 0 && side.getAxis().isHorizontal() && LawnSlopeSurface.variesFromFlat(mask, side);
                if (replacedWall || (hiddenFaces & faceBit(side)) != 0
                    || (replacedRoof ? frondMeshes != null : context.isFaceCulled(side))) {
                    continue;
                }
            }
            for (BakedQuad quad : getQuads(state, side, randomSupplier.get())) {
                emitter.fromVanilla(quad, slopeMaterial, side);
                if (transform.transform(emitter)) {
                    emitter.emit();
                }
            }
        }
    }

    private void emitRoof(BlockState state, Supplier<Random> randomSupplier, RenderContext context,
                          int mask, LawnSlopeSurface.TopUv uv, int light) {
        QuadEmitter emitter = context.getEmitter();
        Direction topCull = surfaceY == 1.0f ? Direction.UP : null;
        for (BakedQuad quad : getQuads(state, topCull, randomSupplier.get())) {
            if (quad.hasColor() && quad.getColorIndex() == 1 && quad.getFace() == Direction.UP) {
                LawnSlopeSurface.emitTop(emitter, quad, slopeMaterial, mask, surfaceY, uv);
            } else if (mask == 0 && quad.getColorIndex() == 2 && frondMeshes == null) {
                emitter.fromVanilla(quad, slopeMaterial, null);
                emitter.material(frondMaterial.apply(emitter.material()));
                for (int vertex = 0; vertex < 4; vertex++) {
                    emitter.lightmap(vertex, light);
                }
                emitter.emit();
            }
        }
    }

    private void emitGrade(BlockRenderView world, BlockState state, BlockPos pos, Supplier<Random> randomSupplier,
                           RenderContext context, int mask, LawnSlopeSurface.TopUv uv) {
        emitRoof(state, randomSupplier, context, mask, uv, 0);
        QuadEmitter emitter = context.getEmitter();
        BlockPos.Mutable neighborPos = new BlockPos.Mutable();
        for (Direction side : LawnSlopeSurface.SIDES) {
            if (!LawnSlopeSurface.variesFromFlat(mask, side)) {
                continue;
            }
            neighborPos.set(pos, side);
            BlockState neighbor = world.getBlockState(neighborPos);
            Direction opposite = side.getOpposite();
            boolean botanikosNeighbor = neighbor.getBlock() instanceof MowedLawnBlock;
            if (!botanikosNeighbor && neighbor.isOpaque()
                && Block.isShapeFullCube(neighbor.getCullingFace(world, neighborPos, opposite))) {
                continue;
            }
            int adjacentLayers = LawnSlope.surfaceLayers(world, neighborPos, neighbor);
            int neighborMask = botanikosNeighbor
                ? LawnSlope.seamMask(world, neighborPos, adjacentLayers, opposite) : 0;
            // A glass cube supports the turf, but the lawn's wall is visible through it.
            boolean hidesWall = botanikosNeighbor || neighbor.isOpaque() || neighbor.contains(Properties.LAYERS);
            float neighborY = hidesWall ? adjacentLayers * LawnSlope.STEP_HEIGHT : 0.0f;
            for (BakedQuad quad : getQuads(state, side, randomSupplier.get())) {
                if (quad.getFace() == side && quad.getColorIndex() != 2) {
                    LawnSlopeSurface.emitSide(emitter, quad, slopeMaterial, side, surfaceY, mask, neighborY, neighborMask, 0.0f);
                }
            }

            // Full-height neighbours omit shared walls. The grade owns their exposed wedge even if vanilla would draw it.
            if (botanikosNeighbor && adjacentLayers >= layers && !LawnSlopeSurface.variesFromFlat(neighborMask, opposite)
                && ((layers == 8 && adjacentLayers == 8) || !Block.shouldDrawSide(neighbor, world, neighborPos, opposite, pos))) {
                BakedModel neighborModel = MinecraftClient.getInstance().getBlockRenderManager().getModel(neighbor);
                for (BakedQuad quad : neighborModel.getQuads(neighbor, opposite, randomSupplier.get())) {
                    if (quad.getFace() == opposite && quad.getColorIndex() != 2) {
                        LawnSlopeSurface.emitSide(emitter, quad, slopeMaterial, opposite, neighborY, 0, surfaceY, mask, -1.0f);
                    }
                }
            }
        }
    }

    private void restoreExposedFlatSides(BlockRenderView world, BlockState state, BlockPos pos,
                                         Supplier<Random> randomSupplier, RenderContext context) {
        BlockPos.Mutable adjacentPos = new BlockPos.Mutable();
        for (Direction side : LawnSlopeSurface.SIDES) {
            if (!context.isFaceCulled(side)) {
                continue;
            }
            adjacentPos.set(pos, side);
            BlockState neighbor = world.getBlockState(adjacentPos);
            if (neighbor.getBlock() instanceof MowedLawnBlock
                || Block.isShapeFullCube(neighbor.getCullingFace(world, adjacentPos, side.getOpposite()))) {
                continue;
            }
            // A non-lawn neighbour can hide the conservative seven-eighths culling shape but leave the top rim exposed.
            var emitter = context.getEmitter();
            for (BakedQuad quad : getQuads(state, side, randomSupplier.get())) {
                if (quad.getFace() == side && quad.getColorIndex() != 2) {
                    emitter.fromVanilla(quad, slopeMaterial, null).emit();
                }
            }
        }
    }

    private static float flip(float value, boolean reversed) {
        return reversed ? 1.0f - value : value;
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
