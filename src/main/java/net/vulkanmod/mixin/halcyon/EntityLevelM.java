package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.renderer.LevelRenderer;
import net.vulkanmod.halcyon.rt.EntityCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the world render, so EntityCapture copies entity draws (docs/plans/M2, 2.5). */
@Mixin(value = LevelRenderer.class, priority = 1100)
public class EntityLevelM {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void halcyon$begin(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_WORLD);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void halcyon$end(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_NONE);
    }
}
