package com.oliver.botanikos.mixin;

import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.client.particle.BlockDustParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleManager.class)
abstract class BotanikosBreakParticlesMixin {
    @Shadow private ClientWorld world;

    @Shadow public abstract void addParticle(Particle particle);

    @Inject(method = "addBlockBreakParticles", at = @At("HEAD"), cancellable = true)
    private void botanikos$limitBreakParticles(BlockPos pos, BlockState state, CallbackInfo callback) {
        if (!Registries.BLOCK.getId(state.getBlock()).getNamespace().equals("botanikos")) {
            return;
        }
        callback.cancel();
        if (!state.hasBlockBreakParticles()) {
            return;
        }
        var shape = state.getOutlineShape(world, pos);
        if (shape.isEmpty()) {
            return;
        }

        // Sample the entire outline by volume so large crowns get an even burst.
        List<Box> boxes = shape.getBoundingBoxes();
        double total = boxes.stream().mapToDouble(BotanikosBreakParticlesMixin::botanikos$volume).sum();
        if (total <= 0.0) {
            return;
        }
        Vec3d center = shape.getBoundingBox().getCenter();
        Random random = world.getRandom();
        int index = 0;
        Box box = boxes.get(index);
        double boundary = botanikos$volume(box);
        for (int sample = 0; sample < 16; sample++) {
            double target = (sample + random.nextDouble()) * total / 16;
            while (boundary <= target && index + 1 < boxes.size()) {
                box = boxes.get(++index);
                boundary += botanikos$volume(box);
            }
            double x = MathHelper.lerp(random.nextDouble(), box.minX, box.maxX);
            double y = MathHelper.lerp(random.nextDouble(), box.minY, box.maxY);
            double z = MathHelper.lerp(random.nextDouble(), box.minZ, box.maxZ);
            Vec3d speed = new Vec3d(x - center.x, y - center.y, z - center.z).normalize().multiply(0.48);
            addParticle(new BlockDustParticle(world, pos.getX() + x, pos.getY() + y, pos.getZ() + z,
                speed.x, speed.y, speed.z, state, pos));
        }
    }

    private static double botanikos$volume(Box box) {
        return (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
    }
}
