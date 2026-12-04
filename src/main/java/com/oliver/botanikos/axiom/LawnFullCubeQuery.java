package com.oliver.botanikos.axiom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.ThreeArgFunction;

public final class LawnFullCubeQuery extends ThreeArgFunction {
    public static final LawnFullCubeQuery INSTANCE = new LawnFullCubeQuery();

    private LawnFullCubeQuery() {
    }

    @Override
    public LuaValue call(LuaValue x, LuaValue y, LuaValue z) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) {
            return FALSE;
        }
        BlockPos pos = new BlockPos(x.checkint(), y.checkint(), z.checkint());
        return valueOf(world.getBlockState(pos).isFullCube(world, pos));
    }
}
