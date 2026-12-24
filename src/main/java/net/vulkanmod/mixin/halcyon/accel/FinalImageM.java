package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.vulkanmod.halcyon.rt.FinalImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Between the world and the interface: the ray traced picture goes in. */
@Mixin(value = GameRenderer.class, priority = 1100)
public class FinalImageM {
    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void halcyon$picture(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        FinalImage.afterWorld();
    }
}
