package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.vulkanmod.halcyon.rt.FrameCamera;
import org.joml.Matrix4f;
import net.vulkanmod.halcyon.rt.EntityCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the world render, so EntityCapture copies entity draws (2.5), and captures the frame's camera (2.6). */
@Mixin(value = LevelRenderer.class, priority = 1100)
public class EntityLevelM {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void halcyon$begin(DeltaTracker deltaTracker, boolean outline, Camera camera, GameRenderer renderer,
                               LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_WORLD);
        FrameCamera.capture(camera, view, projection);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void halcyon$end(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_NONE);
    }
}
