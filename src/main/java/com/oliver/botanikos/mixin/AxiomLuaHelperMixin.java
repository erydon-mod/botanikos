package com.oliver.botanikos.mixin;

import com.oliver.botanikos.axiom.LawnFullCubeQuery;
import org.luaj.vm2.Globals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.moulberry.axiom.mask.LuaHelper", remap = false)
abstract class AxiomLuaHelperMixin {
    @Inject(method = "createSandboxed()Lorg/luaj/vm2/Globals;", at = @At("RETURN"), require = 0)
    private static void botanikos$addFullCubeQuery(CallbackInfoReturnable<Globals> callback) {
        callback.getReturnValue().set("botanikosIsFullCube", LawnFullCubeQuery.INSTANCE);
    }
}
