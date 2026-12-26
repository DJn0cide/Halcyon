package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.vulkanmod.halcyon.rt.PrimaryPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rain and snow only below the clouds (docs/plans/V2/clouds.md): the game draws them round the camera at any height. Every column goes from the higher of the ground and local 29 to local 30;
 * with both cut at the clouds' foot nothing is left of one above it. Not required: another mod may draw the weather in its own way.
 */
@Mixin(LevelRenderer.class)
public class RainBelowCloudsM {
    @ModifyVariable(method = "renderSnowAndRain", at = @At(value = "STORE", ordinal = 0), index = 29, require = 0)
    private int halcyon$from(int y) { return Math.min(y, PrimaryPass.rainTop()); }

    @ModifyVariable(method = "renderSnowAndRain", at = @At(value = "STORE", ordinal = 0), index = 30, require = 0)
    private int halcyon$to(int y) { return Math.min(y, PrimaryPass.rainTop()); }

    /** While the rays draw the world they draw the rain too (RainPass). */
    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void halcyon$ours(CallbackInfo ci) {
        if (net.vulkanmod.halcyon.rt.RainPass.draws()) ci.cancel();
    }

    /** The game's blue squares where rain hits: the rays' rain has its own splashes. Smoke off lava and the sound stay. */
    @Redirect(method = "tickRain", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void halcyon$drops(ClientLevel level, ParticleOptions kind, double x, double y, double z, double vx, double vy, double vz) {
        if (kind != ParticleTypes.RAIN || !net.vulkanmod.halcyon.rt.RainPass.draws()) level.addParticle(kind, x, y, z, vx, vy, vz);
    }

    /** Splashes and the sound of rain. */
    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void halcyon$splashes(Camera camera, CallbackInfo ci) {
        if (camera.getPosition().y > PrimaryPass.rainTop()) ci.cancel();
    }
}
