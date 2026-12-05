package com.oliver.botanikos.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oliver.botanikos.TopiaryRaycast;
import net.minecraft.block.BlockState;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RaycastContext.class)
abstract class TopiaryRaycastContextMixin implements TopiaryRaycast.ContextAccess {
    @Shadow @Final private RaycastContext.ShapeType shapeType;

    @Override
    public RaycastContext.ShapeType botanikos$shapeType() {
        return shapeType;
    }

    @ModifyReturnValue(method = "getBlockShape", at = @At("RETURN"))
    private VoxelShape botanikos$deferCrown(VoxelShape shape, BlockState state) {
        return TopiaryRaycast.skipAnchorShape((RaycastContext) (Object) this, state) ? VoxelShapes.empty() : shape;
    }
}
