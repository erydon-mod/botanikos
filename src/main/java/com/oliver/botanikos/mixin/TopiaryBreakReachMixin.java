package com.oliver.botanikos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oliver.botanikos.TopiaryInteraction;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerInteractionManager.class)
abstract class TopiaryBreakReachMixin {
    @Shadow @Final protected ServerPlayerEntity player;

    @ModifyExpressionValue(method = "processBlockBreakingAction", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/math/Vec3d;ofCenter(Lnet/minecraft/util/math/Vec3i;)Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d botanikos$crownReach(Vec3d center) {
        return TopiaryInteraction.reachPoint(player, center, null);
    }
}
