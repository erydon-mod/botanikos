package com.oliver.botanikos;

import com.google.common.cache.CacheBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

final class WisteriaBlock extends Block {
    enum Growth implements StringIdentifiable {
        AUTO("auto"), STEM("stem"), CANOPY("canopy");

        private final String name;

        Growth(String name) {
            this.name = name;
        }

        @Override
        public String asString() {
            return name;
        }
    }

    // Keep distinct model IDs in the blockstate JSON so a training change invalidates the chunk mesh.
    static final EnumProperty<Growth> GROWTH = EnumProperty.of("growth", Growth.class);
    private static final Direction[] DIRECTIONS = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN
    };
    private static final Map<Layout, VoxelShape> OUTLINES =
        CacheBuilder.newBuilder().maximumSize(192).<Layout, VoxelShape>build().asMap();

    WisteriaBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(GROWTH, Growth.AUTO));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(GROWTH);
    }

    // Only inspect the immediate neighbourhood, even after a large paste with updates disabled.
    static Layout survey(BlockState state, BlockView world, BlockPos pos) {
        return survey(state, world, pos, true);
    }

    private static Layout survey(BlockState state, BlockView world, BlockPos pos, boolean includeTiers) {
        int links = 0, solid = 0, layers = 8;
        Growth above = null, below = null;
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction direction = DIRECTIONS[i];
            BlockState neighbor = PlantingSurface.outlineNeighbor(world, cursor.set(pos, direction));
            if (neighbor.getBlock() instanceof WisteriaBlock) {
                links |= 1 << i;
                if (direction == Direction.UP) {
                    above = neighbor.get(GROWTH);
                } else if (direction == Direction.DOWN) {
                    below = neighbor.get(GROWTH);
                }
            } else if (!neighbor.isAir()) {
                boolean ground = direction == Direction.DOWN;
                if (ground) {
                    layers = PlantingSurface.layersAt(world, cursor, neighbor);
                }
                if ((ground && (layers != 8 || LawnSlope.isFullWidthLayer(world, cursor, neighbor)))
                    || neighbor.isSideSolidFullSquare(world, cursor, direction.getOpposite())) {
                    solid |= 1 << i;
                }
            }
        }
        Growth growth = state.get(GROWTH);
        boolean canopy = switch (growth) {
            case AUTO -> (links & WisteriaMesh.UP) == 0 || (links & WisteriaMesh.SIDES) != 0;
            case STEM -> false;
            case CANOPY -> true;
        };
        int walls = solid & WisteriaMesh.SIDES;
        int bottom = (links & WisteriaMesh.DOWN) == 0 ? walls : sharedWalls(world, pos, cursor, walls, -1);
        int top = (links & WisteriaMesh.UP) == 0 ? walls : sharedWalls(world, pos, cursor, walls, 1);
        int tiers = 0;
        if (includeTiers && canopy) {
            if (continuesRow(world, pos, cursor, links, growth, above, 1)) {
                tiers |= WisteriaMesh.UP;
            }
            if (continuesRow(world, pos, cursor, links, growth, below, -1)) {
                tiers |= WisteriaMesh.DOWN;
            }
        }
        return new Layout(links, solid, canopy, bottom, top, layers, tiers);
    }

    // A pair of parallel branches forms one canopy. A support post underneath a single
    // span doesn't. Both pieces inspect the same shared edge, irrespective of flower colour.
    private static boolean continuesRow(BlockView world, BlockPos pos, BlockPos.Mutable cursor, int links,
                                        Growth growth, Growth other, int dy) {
        if (other == null || other == Growth.STEM) {
            return false;
        }
        if (growth == Growth.CANOPY && other == Growth.CANOPY) {
            return true;
        }
        for (int bits = links & WisteriaMesh.SIDES; bits != 0; bits &= bits - 1) {
            cursor.set(pos, DIRECTIONS[Integer.numberOfTrailingZeros(bits)]).move(0, dy, 0);
            if (PlantingSurface.outlineNeighbor(world, cursor).getBlock() instanceof WisteriaBlock) {
                return true;
            }
        }
        return false;
    }

    // The two halves of a stem bend towards a wall only if it continues across their joint.
    private static int sharedWalls(BlockView world, BlockPos pos, BlockPos.Mutable cursor, int walls, int dy) {
        int shared = 0;
        for (int bits = walls; bits != 0; bits &= bits - 1) {
            int i = Integer.numberOfTrailingZeros(bits);
            Direction side = DIRECTIONS[i];
            cursor.set(pos, side).move(0, dy, 0);
            if (PlantingSurface.outlineNeighbor(world, cursor).isSideSolidFullSquare(world, cursor, side.getOpposite())) {
                shared |= 1 << i;
            }
        }
        return shared;
    }

    record Layout(int links, int solid, boolean canopy, int bottomWall, int topWall, int layers, int tiers) {
        Layout(int links, int solid, boolean canopy, int bottomWall, int topWall, int layers) {
            this(links, solid, canopy, bottomWall, topWall, layers, 0);
        }

        Layout(int links, int solid, boolean canopy) {
            this(links, solid, canopy, solid & WisteriaMesh.SIDES, solid & WisteriaMesh.SIDES, 8);
        }
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        // Neighbouring rows only affect the foliage, so picking can skip those checks.
        Layout key = survey(state, world, pos, false);
        return OUTLINES.computeIfAbsent(key, WisteriaBlock::outline);
    }

    private static VoxelShape outline(Layout layout) {
        int key = layout.links | layout.solid;
        boolean canopy = layout.canopy;
        var offset = WisteriaMesh.wallOffset(layout.solid);
        double x = Math.round(8 + 16 * offset.x()), z = Math.round(8 + 16 * offset.z());
        VoxelShape shape = canopy ? createCuboidShape(1, 5, 1, 15, 15.5, 15)
            : createCuboidShape(x - 3, 10, z - 3, x + 3, 14, z + 3);
        if (WisteriaMesh.rooted(layout.links, layout.solid)) {
            var foot = WisteriaMesh.wallOffset(layout.bottomWall);
            shape = VoxelShapes.union(shape, createCuboidShape(x - 3, 4, z - 3, x + 3, 12, z + 3),
                joint(x, z, foot, (layout.layers - 8) * 2, 5));
        }
        if ((key & WisteriaMesh.UP) != 0) {
            shape = VoxelShapes.union(shape, joint(x, z, WisteriaMesh.wallOffset(layout.topWall), 12, 16));
        }
        double min = canopy ? 2 : 6, max = 16 - min;
        for (int i = 0; i < 4; i++) {
            if ((layout.solid & 1 << i) != 0) {
                shape = VoxelShapes.union(shape, switch (DIRECTIONS[i]) {
                    case NORTH -> createCuboidShape(x - 2, 10, 0, x + 2, 14, z);
                    case EAST -> createCuboidShape(x, 10, z - 2, 16, 14, z + 2);
                    case SOUTH -> createCuboidShape(x - 2, 10, z, x + 2, 14, 16);
                    default -> createCuboidShape(0, 10, z - 2, x, 14, z + 2);
                });
            } else if ((layout.links & 1 << i) != 0) {
                shape = VoxelShapes.union(shape, switch (DIRECTIONS[i]) {
                    case NORTH -> createCuboidShape(min, 10, 0, max, 14, 8);
                    case EAST -> createCuboidShape(8, 10, min, 16, 14, max);
                    case SOUTH -> createCuboidShape(min, 10, 8, max, 14, 16);
                    default -> createCuboidShape(0, 10, min, 8, 14, max);
                });
            }
        }
        return shape;
    }

    private static VoxelShape joint(double x, double z, TopiaryMesh.Vec offset, double base, double top) {
        double endX = Math.round(8 + offset.x() * 16), endZ = Math.round(8 + offset.z() * 16);
        return createCuboidShape(Math.min(x, endX) - 3, base, Math.min(z, endZ) - 3,
            Math.max(x, endX) + 3, top, Math.max(z, endZ) + 3);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
                              BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND || !player.getStackInHand(hand).isEmpty() || player.isSneaking()) {
            return ActionResult.PASS;
        }
        if (!world.isClient && player.canModifyAt(world, pos)) {
            BlockState next = state.cycle(GROWTH);
            world.setBlockState(pos, next, Block.NOTIFY_ALL);
            player.sendMessage(Text.translatable("message.botanikos.wisteria." + next.get(GROWTH).asString()), true);
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, BlockView world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.botanikos.wisteria").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.botanikos.wisteria.train").formatted(Formatting.GRAY));
    }
}
