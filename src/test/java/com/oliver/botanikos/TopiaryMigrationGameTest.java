package com.oliver.botanikos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.AutomaticItemPlacementContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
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
    public void slopeHedge(TestContext test) {
        var world = test.getWorld();
        BlockPos low = test.getAbsolutePos(new BlockPos(1, 2, 2));
        BlockPos high = low.east().up();
        var layer = Botanikos.MOWED_LAWN_LAYER.getDefaultState();
        world.setBlockState(low.down(), Botanikos.MOWED_LAWN.getDefaultState(), FLAGS);
        world.setBlockState(high.down(), layer, FLAGS);
        Block hedge = Botanikos.BOX_EDGING;
        for (BlockPos pos : List.of(low, high, high.up(), low.up())) {
            var place = new AutomaticItemPlacementContext(world, pos, Direction.SOUTH, new ItemStack(hedge), Direction.UP);
            world.setBlockState(pos, hedge.getPlacementState(place), Block.NOTIFY_ALL);
        }
        for (int height : new int[] {1, 2, 3, 1}) {
            world.setBlockState(high.down(), layer.with(Properties.LAYERS, height), Block.NOTIFY_ALL);
            for (int i = 0; i < 2; i++) {
                var right = world.getBlockState(high.up(i));
                test.assertTrue(right.get(Properties.LAYERS) == height && right.get(BoxEdgingBlock.TALL),
                    "Stack did not follow its planting surface");
                var run = BoxEdgingBlock.survey(world.getBlockState(low.up(i)), world, low.up(i));
                test.assertTrue(run.key() == (height <= 2 ? BoxEdgingFootprint.EAST : 0), "Stale uphill connection");
            }
        }
        // The uphill lip is selectable even when the entire ray is in the cell above.
        Vec3d centre = Vec3d.ofBottomCenter(low.up(2)).add(.44, .03, 0);
        Vec3d start = centre.add(0, 0, -.46), end = centre.add(0, 0, .46);
        var hit = TopiaryRaycast.findCloser(world, start, end, null);
        test.assertTrue(hit != null && hit.getBlockPos().equals(low.up()), "Cannot select raised hedge edge");
        world.setBlockState(high.up(), Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
        var base = BoxEdgingBlock.survey(world.getBlockState(low), world, low);
        test.assertTrue(base.shorter() == BoxEdgingFootprint.EAST, "Removed upper piece left a stale join");

        world.removeBlock(high, false);
        world.removeBlock(high.down(), false);
        world.removeBlock(low.up(), false);
        BlockPos far = low.add(2, 0, 1);
        world.setBlockState(far.down(), Botanikos.MOWED_LAWN.getDefaultState(), FLAGS);
        world.setBlockState(far, hedge.getDefaultState(), Block.NOTIFY_ALL);
        // Both rays stay inside the two empty cells. Each half belongs to its nearest hedge.
        var player = test.createMockCreativePlayer();
        for (BlockPos owner : List.of(low, far)) {
            int sign = owner.equals(low) ? 1 : -1;
            var point = Vec3d.ofBottomCenter(owner).add(.75 * sign, 0, .375 * sign);
            var from = point.add(0, .9, 0);
            var to = point.add(0, .1, 0);
            var picked = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, player));
            test.assertTrue(picked.getType() == HitResult.Type.BLOCK && picked.getBlockPos().equals(owner),
                "Diagonal hedge selected the wrong anchor");
            var editor = TopiaryRaycast.findCloser(world, from, to, null);
            test.assertTrue(editor != null && editor.getBlockPos().equals(owner), "Editor missed diagonal hedge");
        }
        BlockPos gap = far.west();
        var overhang = Vec3d.ofBottomCenter(far).add(-.75, 0, -.375);
        for (Block fill : List.of(Blocks.STONE, Blocks.AIR)) {
            world.setBlockState(gap, fill.getDefaultState(), Block.NOTIFY_ALL);
            test.assertTrue(BoxEdgingBlock.survey(world.getBlockState(low), world, low).key() == HedgeDirection.ESE.bit
                && BoxEdgingBlock.survey(world.getBlockState(far), world, far).key() == HedgeDirection.WNW.bit,
                "Changing masonry broke the diagonal");
            var picked = world.raycast(new RaycastContext(overhang.add(0, 1.5, 0), overhang.add(0, .1, 0),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            test.assertTrue(picked.getType() == HitResult.Type.BLOCK
                && picked.getBlockPos().equals(fill == Blocks.STONE ? gap : far), "Ray missed the nearest face");
        }
        world.removeBlock(far, false);
        var ray = Vec3d.ofBottomCenter(low).add(.75, 0, .375);
        test.assertTrue(TopiaryRaycast.findCloser(world, ray.add(0, .9, 0), ray.add(0, .1, 0), null) == null,
            "Removed diagonal left a selectable arm");
        test.complete();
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

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void ornamentalGrasses(TestContext test) {
        var world = test.getWorld();
        var player = test.createMockCreativePlayer();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(3, 2, 3));
        for (var species : OrnamentalGrass.values()) {
            var grass = Botanikos.grass(species);
            world.setBlockState(anchor.down(), Botanikos.MOWED_LAWN_LAYER.getDefaultState()
                .with(Properties.LAYERS, 1), FLAGS);
            var placement = new AutomaticItemPlacementContext(world, anchor, Direction.SOUTH,
                new ItemStack(grass), Direction.UP);
            test.assertTrue(((BlockItem) grass.asItem()).place(placement).isAccepted(), "Could not plant " + species);
            var planted = world.getBlockState(anchor);
            test.assertTrue(planted.isOf(grass) && planted.get(OrnamentalGrassBlock.SIZE) == 2
                && OrnamentalGrassBlock.verticalOffset(planted) == -.875f, "Incorrect planting height for " + species);
            test.assertTrue(planted.getCollisionShape(world, anchor).isEmpty(), "Cannot walk through " + species);

            Vec3d root = Vec3d.ofCenter(anchor.down());
            var hit = TopiaryRaycast.findCloser(world, root.add(-1, 0, 0), root.add(1, 0, 0), null);
            test.assertTrue(hit != null && hit.getBlockPos().equals(anchor), "Unselectable root for " + species);
            var other = switch (species) {
                case WHITE_LAVENDER -> OrnamentalGrass.LILAC_LAVENDER;
                case LILAC_LAVENDER -> OrnamentalGrass.WHITE_LAVENDER;
                case REED -> OrnamentalGrass.PAMPAS;
                default -> OrnamentalGrass.REED;
            };
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Botanikos.grass(other)));
            test.assertFalse(planted.onUse(world, player, Hand.MAIN_HAND, hit).isAccepted(), other + " resized " + species);

            world.setBlockState(anchor.down(), Botanikos.MOWED_LAWN.getDefaultState(), Block.NOTIFY_ALL);
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(grass));
            for (int next : new int[] {3, 1, 2}) {
                var current = world.getBlockState(anchor);
                test.assertTrue(current.get(Properties.LAYERS) == 8, species + " did not follow raised ground");
                var centre = Vec3d.ofCenter(anchor);
                var body = TopiaryRaycast.findCloser(world, centre.add(-2, 0, 0), centre.add(2, 0, 0), null);
                test.assertTrue(body != null && current.onUse(world, player, Hand.MAIN_HAND, body).isAccepted()
                    && world.getBlockState(anchor).get(OrnamentalGrassBlock.SIZE) == next, "Failed to resize " + species);
                Vec3d tip = Vec3d.ofBottomCenter(anchor).add(0, species.height(next) - .25, 0);
                var top = world.raycast(new RaycastContext(tip.add(-1, 0, 0), tip.add(1, 0, 0),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
                test.assertTrue(top.getType() == HitResult.Type.BLOCK && top.getBlockPos().equals(anchor),
                    "Cannot select the top of " + species + " at size " + next);
                test.assertTrue(world.isAir(anchor.up()) && world.isAir(anchor.up(2)) && world.isAir(anchor.up(3)),
                    species + " occupied extra cells");
            }
            world.removeBlock(anchor, false);
        }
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
