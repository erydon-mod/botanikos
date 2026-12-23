package com.oliver.botanikos;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.Supplier;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public final class TopiaryRaycast {
    private static final ThreadLocal<RaycastContext> VANILLA_PASS = new ThreadLocal<>();
    private static final double CELL_EPSILON = 1.0e-7;

    private TopiaryRaycast() {
    }

    public interface ContextAccess {
        RaycastContext.ShapeType botanikos$shapeType();
    }

    public static boolean isOutline(RaycastContext context) {
        return ((ContextAccess) context).botanikos$shapeType() == RaycastContext.ShapeType.OUTLINE;
    }

    public static boolean skipAnchorShape(RaycastContext context, BlockState state) {
        return VANILLA_PASS.get() == context && isOverhangingPlant(state);
    }

    public static boolean isOverhangingPlant(BlockState state) {
        return state.getBlock() instanceof WisteriaBlock || hasWideOutline(state);
    }

    private static boolean hasWideOutline(BlockState state) {
        return Botanikos.isHedge(state.getBlock()) || state.getBlock() instanceof OrnamentalGrassBlock
            || TopiaryBlock.isCrownAnchor(state);
    }

    public static BlockHitResult cast(World world, RaycastContext context, Supplier<BlockHitResult> vanillaRay) {
        RaycastContext previous = VANILLA_PASS.get();
        BlockHitResult vanilla;
        // An oversized shape can hit beyond the current voxel. Let vanilla find the closer resident first.
        VANILLA_PASS.set(context);
        try {
            vanilla = vanillaRay.get();
        } finally {
            if (previous == null) {
                VANILLA_PASS.remove();
            } else {
                VANILLA_PASS.set(previous);
            }
        }

        return findCloser(world, context.getStart(), context.getEnd(), vanilla, false);
    }

    /** For editors that provide a nearest ordinary hit from their own block traversal. */
    public static BlockHitResult findCloser(World world, Vec3d start, Vec3d end, BlockHitResult original) {
        return findCloser(world, start, end, original, true);
    }

    private static BlockHitResult findCloser(World world, Vec3d start, Vec3d end, BlockHitResult original,
                                             boolean stopAtUnloaded) {
        Vec3d stop = original == null ? end : original.getPos();
        if (start.equals(stop)) {
            return original;
        }
        Search search = new Search(world, start, end, original, stopAtUnloaded);
        BlockHitResult result = BlockView.raycast(start, stop, search, Search::visit, cursor -> cursor.best);
        return result == null || result.getType() == HitResult.Type.MISS ? original : result;
    }

    private static final class Search {
        private final World world;
        private final Vec3d start;
        private final Vec3d end;
        private final boolean stopAtUnloaded;
        // Null values remember loaded sections without overhanging plants as well as unavailable sections.
        private final Long2ObjectOpenHashMap<ChunkSection> sections = new Long2ObjectOpenHashMap<>(8);
        private LongOpenHashSet tested;
        private long windowMin = Long.MIN_VALUE;
        private long windowMax = Long.MIN_VALUE;
        private boolean windowHasWidePlants;
        private boolean windowHasVerticalPlants;
        private LongOpenHashSet verticalSections;
        private long traversedChunk = Long.MIN_VALUE;
        private boolean traversedChunkLoaded;
        private BlockHitResult best;
        private double bestDistance;

        Search(World world, Vec3d start, Vec3d end, BlockHitResult original, boolean stopAtUnloaded) {
            this.world = world;
            this.start = start;
            this.end = end;
            this.stopAtUnloaded = stopAtUnloaded;
            best = original;
            bestDistance = original == null || original.getType() == HitResult.Type.MISS
                ? Double.POSITIVE_INFINITY : start.squaredDistanceTo(original.getPos());
        }

        BlockHitResult visit(BlockPos cell) {
            if (stopAtUnloaded && (world.isOutOfHeightLimit(cell.getY()) || !isTraversable(cell))) {
                return BlockHitResult.createMissed(start, Direction.UP, cell.toImmutable());
            }
            // Grass plumes can reach three cells above the anchor. A low planting bed reaches one below.
            int minX = cell.getX() - 1;
            int minY = cell.getY() - 3;
            int minZ = cell.getZ() - 1;
            int maxX = cell.getX() + 1;
            int maxY = cell.getY() + 1;
            int maxZ = cell.getZ() + 1;
            scanSections(minX, minY, minZ, maxX, maxY, maxZ);
            if (windowHasWidePlants || windowHasVerticalPlants) {
                // A diagonal hedge reaches halfway to the next anchor, at most one cell sideways.
                if (windowHasWidePlants) {
                    for (int y = minY; y <= maxY; y++) {
                        for (int z = minZ; z <= maxZ; z++) {
                            for (int x = minX; x <= maxX; x++) {
                                testAnchor(x, y, z);
                            }
                        }
                    }
                } else {
                    // Vines only reach into the cells immediately above or below.
                    testAnchor(cell.getX(), cell.getY(), cell.getZ());
                    testAnchor(cell.getX(), cell.getY() + 1, cell.getZ());
                    testAnchor(cell.getX(), cell.getY() - 1, cell.getZ());
                }
            }
            // A candidate discovered early in the adjacent-cell search can lie past later candidates.
            return best != null && inCell(best.getPos(), cell) ? best : null;
        }

        private boolean isTraversable(BlockPos cell) {
            int x = ChunkSectionPos.getSectionCoord(cell.getX());
            int z = ChunkSectionPos.getSectionCoord(cell.getZ());
            long key = ChunkPos.toLong(x, z);
            if (key != traversedChunk) {
                traversedChunk = key;
                traversedChunkLoaded = world.getChunkManager().getWorldChunk(x, z) != null;
            }
            return traversedChunkLoaded;
        }

        private void scanSections(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            int lowSectionX = ChunkSectionPos.getSectionCoord(minX);
            int lowSectionY = ChunkSectionPos.getSectionCoord(minY);
            int lowSectionZ = ChunkSectionPos.getSectionCoord(minZ);
            int highSectionX = ChunkSectionPos.getSectionCoord(maxX);
            int highSectionY = ChunkSectionPos.getSectionCoord(maxY);
            int highSectionZ = ChunkSectionPos.getSectionCoord(maxZ);
            long low = ChunkSectionPos.asLong(lowSectionX, lowSectionY, lowSectionZ);
            long high = ChunkSectionPos.asLong(highSectionX, highSectionY, highSectionZ);
            if (low != windowMin || high != windowMax) {
                windowMin = low;
                windowMax = high;
                windowHasWidePlants = false;
                windowHasVerticalPlants = false;
                for (int y = lowSectionY; y <= highSectionY; y++) {
                    for (int z = lowSectionZ; z <= highSectionZ; z++) {
                        for (int x = lowSectionX; x <= highSectionX; x++) {
                            if (section(x, y, z) != null) {
                                if (verticalSections != null && verticalSections.contains(ChunkSectionPos.asLong(x, y, z))) {
                                    windowHasVerticalPlants = true;
                                } else {
                                    windowHasWidePlants = true;
                                }
                            }
                        }
                    }
                }
            }
        }

        private ChunkSection section(int x, int y, int z) {
            long key = ChunkSectionPos.asLong(x, y, z);
            ChunkSection section = sections.get(key);
            if (section != null || sections.containsKey(key)) {
                return section;
            }
            int index = world.sectionCoordToIndex(y);
            if (index >= 0 && index < world.countVerticalSections()) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(x, z);
                if (chunk != null) {
                    ChunkSection candidate = chunk.getSection(index);
                    if (!candidate.isEmpty() && candidate.hasAny(TopiaryRaycast::isOverhangingPlant)) {
                        section = candidate;
                        if (!candidate.hasAny(TopiaryRaycast::hasWideOutline)) {
                            if (verticalSections == null) {
                                verticalSections = new LongOpenHashSet(4);
                            }
                            verticalSections.add(key);
                        }
                    }
                }
            }
            sections.put(key, section);
            return section;
        }

        private void testAnchor(int x, int y, int z) {
            ChunkSection section = section(ChunkSectionPos.getSectionCoord(x), ChunkSectionPos.getSectionCoord(y),
                ChunkSectionPos.getSectionCoord(z));
            if (section == null) {
                return;
            }
            BlockState state = section.getBlockState(ChunkSectionPos.getLocalCoord(x), ChunkSectionPos.getLocalCoord(y),
                ChunkSectionPos.getLocalCoord(z));
            if (!isOverhangingPlant(state)) {
                return;
            }
            // A section containing a hedge can still be mostly air. Only track actual anchors.
            if (tested == null) tested = new LongOpenHashSet();
            if (!tested.add(BlockPos.asLong(x, y, z))) return;
            BlockPos anchor = new BlockPos(x, y, z);
            BlockHitResult hit = state.getOutlineShape(world, anchor).raycast(start, end, anchor);
            if (hit != null) {
                double distance = start.squaredDistanceTo(hit.getPos());
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = hit;
                }
            }
        }
    }

    private static boolean inCell(Vec3d point, BlockPos cell) {
        return point.x >= cell.getX() - CELL_EPSILON && point.x <= cell.getX() + 1.0 + CELL_EPSILON
            && point.y >= cell.getY() - CELL_EPSILON && point.y <= cell.getY() + 1.0 + CELL_EPSILON
            && point.z >= cell.getZ() - CELL_EPSILON && point.z <= cell.getZ() + 1.0 + CELL_EPSILON;
    }
}
