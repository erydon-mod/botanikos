package com.oliver.botanikos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Convert older shrubs after chunk deserialization, including assemblies spanning chunk boundaries. */
final class LegacyTopiary {
    private LegacyTopiary() {
    }

    static void register() {
        Map<ServerWorld, Set<BlockPos>> pending = new HashMap<>();
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            var sections = chunk.getSectionArray();
            for (int index = 0; index < sections.length; index++) {
                var section = sections[index];
                if (section.isEmpty() || !section.hasAny(TopiaryBlock::isLegacyState)) {
                    continue;
                }
                int baseY = world.getBottomY() + (index << 4);
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            BlockState state = section.getBlockState(x, y, z);
                            if (TopiaryBlock.isLegacyState(state)) {
                                BlockPos pos = new BlockPos(chunk.getPos().getStartX() + x, baseY + y,
                                    chunk.getPos().getStartZ() + z);
                                BlockPos origin = TopiaryBlock.isLegacyPart(state)
                                    ? ((TopiaryBlock) state.getBlock()).origin(pos, state) : pos;
                                pending.computeIfAbsent(world, unused -> new HashSet<>()).add(origin);
                            }
                        }
                    }
                }
            }
        });
        // A chunk-load callback can precede the chunk becoming visible through the world's lookup.
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            Set<BlockPos> origins = pending.remove(world);
            if (origins == null) {
                return;
            }
            for (BlockPos origin : origins) {
                if (world.isChunkLoaded(origin)) {
                    BlockState state = world.getBlockState(origin);
                    if (TopiaryBlock.isLegacyState(state)) {
                        world.scheduleBlockTick(origin, state.getBlock(), 1);
                    }
                }
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> pending.remove(world));
    }
}
