package com.oliver.botanikos;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final Map<Integer, VoxelShape> OUTLINES = new ConcurrentHashMap<>();

    WisteriaBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(GROWTH, Growth.AUTO));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(GROWTH);
    }

    // Look only one cell away. This also works after a paste that suppresses neighbour updates.
    static Layout survey(BlockState state, BlockView world, BlockPos pos) {
        int links = 0, solid = 0;
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction direction = DIRECTIONS[i];
            BlockState neighbor = world.getBlockState(cursor.set(pos, direction));
            if (neighbor.isOf(state.getBlock())) {
                links |= 1 << i;
            } else if (!neighbor.isAir() && neighbor.isSideSolidFullSquare(world, cursor, direction.getOpposite())) {
                solid |= 1 << i;
            }
        }
        boolean canopy = switch (state.get(GROWTH)) {
            case AUTO -> (links & WisteriaMesh.UP) == 0 || (links & WisteriaMesh.SIDES) != 0;
            case STEM -> false;
            case CANOPY -> true;
        };
        return new Layout(links, solid, canopy);
    }

    record Layout(int links, int solid, boolean canopy) {
        int outlineKey() {
            int arms = (links | solid) & (WisteriaMesh.SIDES | WisteriaMesh.UP);
            return arms | (WisteriaMesh.rooted(links, solid) ? WisteriaMesh.DOWN : 0) | (canopy ? 64 : 0);
        }
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        int key = survey(state, world, pos).outlineKey();
        return OUTLINES.computeIfAbsent(key, WisteriaBlock::outline);
    }

    private static VoxelShape outline(int key) {
        boolean canopy = (key & 64) != 0;
        VoxelShape shape = canopy ? createCuboidShape(1, 5, 1, 15, 15.5, 15)
            : createCuboidShape(5, 10, 5, 11, 14, 11);
        if ((key & WisteriaMesh.DOWN) != 0) {
            shape = VoxelShapes.union(shape, createCuboidShape(5, 0, 5, 11, 12, 11));
        }
        if ((key & WisteriaMesh.UP) != 0) {
            shape = VoxelShapes.union(shape, createCuboidShape(5, 12, 5, 11, 16, 11));
        }
        double min = canopy ? 2 : 6, max = 16 - min;
        for (int i = 0; i < 4; i++) {
            if ((key & (1 << i)) != 0) {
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
