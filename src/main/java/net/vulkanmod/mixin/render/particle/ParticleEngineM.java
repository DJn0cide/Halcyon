package net.vulkanmod.mixin.render.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.vulkanmod.halcyon.rt.WaterPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game's own specks in water are dark squares that nothing lights; where the renderer draws lit ones (water_glow.comp) they stay out. */
@Mixin(ParticleEngine.class)
public class ParticleEngineM {
    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void halcyon$ownSpecks(ParticleOptions kind, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> ci) {
        if (kind == ParticleTypes.UNDERWATER && WaterPass.ownSpecks()) ci.setReturnValue(null);
    }
}
