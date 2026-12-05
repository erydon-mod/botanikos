package com.oliver.botanikos.mixin;

import com.oliver.botanikos.ComplementaryFoliageLighting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.programs.ProgramSource", remap = false)
abstract class IrisFoliageProgramMixin {
    @Shadow @Final private String name;
    @Shadow @Final @Mutable private String vertexSource;
    @Shadow @Final @Mutable private String fragmentSource;

    @Inject(method = "<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;Lnet/irisshaders/iris/gl/blending/BlendModeOverride;)V",
        at = @At("RETURN"), require = 0, remap = false)
    private void botanikos$applyFoliageLighting(CallbackInfo ci) {
        if (!ComplementaryFoliageLighting.ENABLED || !"gbuffers_terrain".equals(name)) {
            return;
        }
        var sources = ComplementaryFoliageLighting.adapt(vertexSource, fragmentSource);
        if (sources != null) {
            vertexSource = sources.vertex();
            fragmentSource = sources.fragment();
        }
    }
}
