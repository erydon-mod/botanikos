package com.oliver.botanikos.mixin;

import com.oliver.botanikos.Botanikos;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
abstract class HedgeRedrawMixin {
    @Shadow @Final private WorldRenderer worldRenderer;

    @Inject(method = "scheduleBlockRerenderIfNeeded", at = @At("TAIL"))
    private void botanikos$refreshHedges(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        if (before == after || !(Botanikos.isHedge(before.getBlock()) || Botanikos.isHedge(after.getBlock()))) return;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        // Vanilla covers a one-block margin on placement and removal. A height or layer
        // change can share the same multipart model, so vanilla may skip that margin too.
        boolean sameBlock = before.isOf(after.getBlock());
        if (!sameBlock && !botanikos$extraSection(x) && !botanikos$extraSection(y) && !botanikos$extraSection(z)) return;

        // Shallow diagonals can cross a section two cells away. Stacked inclines can
        // also read two cells vertically. Schedule each affected section once.
        for (int cx = (x - 2) >> 4; cx <= (x + 2) >> 4; cx++) {
            for (int cy = (y - 2) >> 4; cy <= (y + 2) >> 4; cy++) {
                for (int cz = (z - 2) >> 4; cz <= (z + 2) >> 4; cz++) {
                    if (sameBlock || cx < (x - 1) >> 4 || cx > (x + 1) >> 4
                        || cy < (y - 1) >> 4 || cy > (y + 1) >> 4
                        || cz < (z - 1) >> 4 || cz > (z + 1) >> 4) {
                        worldRenderer.scheduleBlockRender(cx, cy, cz);
                    }
                }
            }
        }
    }

    @Unique
    private static boolean botanikos$extraSection(int coordinate) {
        int local = coordinate & 15;
        return local == 1 || local == 14;
    }
}
