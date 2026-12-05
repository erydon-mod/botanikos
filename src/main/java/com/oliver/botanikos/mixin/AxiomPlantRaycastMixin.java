package com.oliver.botanikos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.botanikos.TopiaryRaycast;
import com.oliver.botanikos.axiom.AxiomPlantRaycast;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.moulberry.axiom.RayCaster", remap = false)
abstract class AxiomPlantRaycastMixin {
    @Unique private static final String BOTANIKOS_RAYCAST_NAMED = "raycast(Lnet/minecraft/world/World;Lorg/joml/Vector3d;"
        + "Lorg/joml/Vector3d;ZZZ)Lcom/moulberry/axiom/RayCaster$RaycastResult;";
    @Unique private static final String BOTANIKOS_RAYCAST_INTERMEDIARY = "raycast(Lnet/minecraft/class_1937;Lorg/joml/Vector3d;"
        + "Lorg/joml/Vector3d;ZZZ)Lcom/moulberry/axiom/RayCaster$RaycastResult;";

    @WrapOperation(method = {BOTANIKOS_RAYCAST_NAMED, BOTANIKOS_RAYCAST_INTERMEDIARY}, at = @At(value = "INVOKE", remap = true,
        target = "Lnet/minecraft/block/BlockState;getOutlineShape(Lnet/minecraft/world/BlockView;"
            + "Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/ShapeContext;)Lnet/minecraft/util/shape/VoxelShape;"),
        require = 0)
    private static VoxelShape botanikos$deferOverhang(BlockState state, BlockView world, BlockPos pos,
                                                     ShapeContext context, Operation<VoxelShape> original,
                                                     @Local(argsOnly = true, ordinal = 0) boolean selections,
                                                     @Local(argsOnly = true, ordinal = 2) boolean includePassable) {
        if (TopiaryRaycast.isOverhangingPlant(state) && AxiomPlantRaycast.shouldDefer(selections, includePassable)) {
            return VoxelShapes.empty();
        }
        return original.call(state, world, pos, context);
    }

    @Inject(method = {BOTANIKOS_RAYCAST_NAMED, BOTANIKOS_RAYCAST_INTERMEDIARY}, at = @At("RETURN"),
        cancellable = true, require = 0)
    private static void botanikos$targetOverhang(World world, Vector3d origin, Vector3d direction, boolean selections,
                                                 boolean fluids, boolean includePassable, CallbackInfoReturnable<Object> callback) {
        AxiomPlantRaycast.sawReturnHook();
        if (!AxiomPlantRaycast.enabled(selections, includePassable)) {
            return;
        }
        Object original = callback.getReturnValue();
        Object selected = AxiomPlantRaycast.closest(world, origin, direction, original);
        if (selected != original) {
            callback.setReturnValue(selected);
        }
    }
}
