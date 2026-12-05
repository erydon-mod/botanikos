package com.oliver.botanikos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.botanikos.TopiaryRaycast;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockView.class)
public interface TopiaryBlockViewMixin {
    @WrapOperation(method = "raycast(Lnet/minecraft/world/RaycastContext;)Lnet/minecraft/util/hit/BlockHitResult;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/BlockView;raycast(Lnet/minecraft/util/math/Vec3d;"
            + "Lnet/minecraft/util/math/Vec3d;Ljava/lang/Object;Ljava/util/function/BiFunction;Ljava/util/function/Function;)Ljava/lang/Object;"))
    private Object botanikos$targetCrowns(Vec3d start, Vec3d end, Object context, BiFunction<?, ?, ?> step,
                                         Function<?, ?> miss, Operation<Object> original) {
        RaycastContext ray = (RaycastContext) context;
        if (!((Object) this instanceof World world) || !TopiaryRaycast.isOutline(ray)) {
            return original.call(start, end, context, step, miss);
        }
        return TopiaryRaycast.cast(world, ray, () -> (BlockHitResult) original.call(start, end, context, step, miss));
    }
}
