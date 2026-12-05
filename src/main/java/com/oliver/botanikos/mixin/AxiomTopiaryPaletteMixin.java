package com.oliver.botanikos.mixin;

import com.oliver.botanikos.Botanikos;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.moulberry.axiom.editor.BlockList", remap = false)
abstract class AxiomTopiaryPaletteMixin {
    @Inject(method = "addBlockToAll", at = @At("HEAD"), cancellable = true, require = 0)
    private static void botanikos$skipLegacyTopiary(ArrayList<?> entries, Set<?> seen, Block block,
                                                   boolean includeAir, CallbackInfo callback) {
        if (Botanikos.isLegacyTopiary(block)) {
            callback.cancel();
        }
    }
}
