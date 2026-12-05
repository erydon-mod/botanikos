package com.oliver.botanikos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oliver.botanikos.TopiaryInteraction;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayNetworkHandler.class)
abstract class TopiaryUseReachMixin {
    @Shadow public ServerPlayerEntity player;

    @ModifyExpressionValue(method = "onPlayerInteractBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/math/Vec3d;ofCenter(Lnet/minecraft/util/math/Vec3i;)Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d botanikos$crownReach(Vec3d center, PlayerInteractBlockC2SPacket packet) {
        return TopiaryInteraction.reachPoint(player, center, packet.getBlockHitResult().getPos());
    }
}
