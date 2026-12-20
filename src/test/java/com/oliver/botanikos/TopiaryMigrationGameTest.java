package com.oliver.botanikos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkStatus;

/** The old medium and large IDs stored each part in a separate block, even across chunk borders. */
public final class TopiaryMigrationGameTest {
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final BlockPos BASE = new BlockPos(2047, 140, 2049);

    private record Plant(TopiaryBlock old, BlockPos origin, int size, int layers) {
        static Plant at(String species, int size, int offset, int layers) {
            String id = "topiary_ball_" + species + (size == 2 ? "_medium" : "_large");
            var block = (TopiaryBlock) Registries.BLOCK.get(new Identifier("botanikos", id));
            return new Plant(block, BASE.south(offset), size, layers);
        }

        BlockPos anchor() {
            return size == 2 ? origin : origin.add(1, 0, 1);
        }

        void place(ServerWorld world) {
            world.setBlockState(anchor().down(), Botanikos.MOWED_LAWN_LAYER.getDefaultState()
                .with(Properties.LAYERS, layers), FLAGS);
            for (int part = 0; part < old.partCount(); part++) {
                world.setBlockState(old.partPosition(origin, part), old.stateForPart(part), FLAGS);
            }
            // Old saves have no placement ticks. The chunk-load handler must discover the plant.
            var bounds = BlockBox.create(origin, origin.add(size - 1, size - 1, size - 1));
            world.getBlockTickScheduler().clearNextTicks(bounds);
        }

        void check(TestContext test, boolean migrated) {
            for (int part = 0; part < old.partCount(); part++) {
                BlockPos pos = old.partPosition(origin, part);
                var expected = old.stateForPart(part);
                if (migrated) {
                    expected = pos.equals(anchor()) ? old.canonicalBlock().getDefaultState()
                        .with(TopiaryBlock.SIZE, size).with(TopiaryBlock.LAYERS, layers) : Blocks.AIR.getDefaultState();
                }
                var actual = test.getWorld().getBlockState(pos);
                test.assertTrue(actual == expected, pos + " expected " + expected + " but found " + actual);
            }
        }
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void selectWisteriaRoot(TestContext test) {
        var world = test.getWorld();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(2, 3, 2));
        world.setBlockState(anchor.down(), Botanikos.MOWED_LAWN_LAYER.getDefaultState()
            .with(Properties.LAYERS, 1), FLAGS);
        world.setBlockState(anchor, Botanikos.WHITE_WISTERIA.getDefaultState(), FLAGS);
        world.setBlockState(anchor.up(), Botanikos.WISTERIA.getDefaultState(), FLAGS);
        // The whole ray runs below the planting cell. The visible stem still belongs to the white block.
        Vec3d centre = Vec3d.ofCenter(anchor.down());
        Vec3d start = centre.add(-1, 0, 0), end = centre.add(1, 0, 0);
        var miss = BlockHitResult.createMissed(end, Direction.WEST, anchor.down().east());
        var hit = TopiaryRaycast.findCloser(world, start, end, miss);
        test.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(anchor),
            "Wisteria root was not selectable below its planting cell");
        var closer = new BlockHitResult(start.add(.25, 0, 0), Direction.WEST, anchor.down().west(), false);
        test.assertTrue(TopiaryRaycast.findCloser(world, start, end, closer) == closer, "Ignored nearer block");
        test.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = 1200)
    public void migrateAcrossChunks(TestContext test) {
        var world = test.getWorld();
        var manager = world.getChunkManager();
        var west = new ChunkPos(BASE);
        var east = new ChunkPos(BASE.east());
        var chunks = List.of(west, east);
        var plants = List.of(Plant.at("buxus", 2, 0, 2), Plant.at("yew", 2, 4, 4),
            Plant.at("buxus", 3, 8, 6), Plant.at("yew", 3, 12, 8));
        Set<ChunkPos> unloaded = new HashSet<>();
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            if (level == world && chunks.contains(chunk.getPos())) unloaded.add(chunk.getPos());
        });
        chunks.forEach(p -> manager.getChunk(p.x, p.z, ChunkStatus.FULL, true));
        plants.forEach(p -> p.place(world));
        plants.forEach(p -> p.check(test, false));
        world.save(null, true, false);

        test.runAtEveryTick(new Runnable() {
            int phase;

            @Override
            public void run() {
                if (phase == 1) {
                    if (plants.stream().anyMatch(p -> TopiaryBlock.isLegacyState(world.getBlockState(p.origin())))) return;
                    plants.forEach(p -> p.check(test, true));
                    chunks.forEach(p -> world.setChunkForced(p.x, p.z, false));
                    world.save(null, true, false);
                    phase = 2;
                    return;
                }
                if (!unloaded.containsAll(chunks)) return;
                unloaded.clear();
                chunks.forEach(p -> manager.getChunk(p.x, p.z, ChunkStatus.FULL, true));
                if (phase == 0) {
                    plants.forEach(p -> p.check(test, false));
                    chunks.forEach(p -> world.setChunkForced(p.x, p.z, true));
                    phase = 1;
                } else {
                    plants.forEach(p -> p.check(test, true));
                    System.out.println("Botanikos verified 70 legacy cells, four crowns and two save/reload cycles.");
                    test.complete();
                }
            }
        });
    }
}
