package com.oliver.botanikos;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

final class PlantingSurface {
    private PlantingSurface() {
    }

    // Picking a plant along a chunk boundary must never load the next chunk.
    static BlockState outlineNeighbor(BlockView world, BlockPos pos) {
        if (world instanceof World level) {
            var chunk = level.getChunkManager().getWorldChunk(ChunkSectionPos.getSectionCoord(pos.getX()),
                ChunkSectionPos.getSectionCoord(pos.getZ()));
            return chunk == null ? Blocks.AIR.getDefaultState() : chunk.getBlockState(pos);
        }
        return world.getBlockState(pos);
    }

    static int layersUnder(BlockView view, BlockPos pos) {
        BlockPos support = pos.down();
        return layersAt(view, support, view.getBlockState(support));
    }

    static int layersAt(BlockView view, BlockPos pos, BlockState support) {
        if (LawnSlope.isFullWidthLayer(view, pos, support)) {
            return support.get(Properties.LAYERS);
        }
        return support.contains(Properties.SLAB_TYPE) && support.get(Properties.SLAB_TYPE) == SlabType.BOTTOM ? 4 : 8;
    }

    static float verticalOffset(int layers) {
        return (layers - 8) / 8.0f;
    }

    static class PlantedItem extends BlockItem {
        PlantedItem(Block block, Settings settings) {
            super(block, settings);
        }

        @Override
        public ItemPlacementContext getPlacementContext(ItemPlacementContext context) {
            BlockView view = context.getWorld();
            BlockPos pos = context.getBlockPos();
            if (!LawnSlope.isFullWidthLayer(view, pos, view.getBlockState(pos))) {
                return context;
            }
            // Thin vanilla snow is replaceable. Preserve it just like a Conquest or Botanikos layer.
            Direction direction = context.canReplaceExisting() ? context.getSide() : Direction.UP;
            BlockPos destination = pos.offset(direction);
            ItemPlacementContext moved = ItemPlacementContext.offset(context, destination, direction);
            return moved.canReplaceExisting()
                && !LawnSlope.isFullWidthLayer(view, destination, view.getBlockState(destination)) ? moved : null;
        }
    }
}
