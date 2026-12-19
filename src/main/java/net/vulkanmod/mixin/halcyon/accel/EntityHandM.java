package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.renderer.GameRenderer;
import net.vulkanmod.halcyon.rt.EntityCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the held item render, so EntityCapture copies its draws (docs/plans/M2, 2.5). */
@Mixin(value = GameRenderer.class, priority = 1100)
public class EntityHandM {
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void halcyon$begin(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_HAND);
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void halcyon$end(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_NONE);
    }
}
