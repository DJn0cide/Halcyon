package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.vulkanmod.halcyon.rt.FrameCamera;
import org.joml.Matrix4f;
import net.vulkanmod.halcyon.rt.EntityCapture;
import net.vulkanmod.halcyon.rt.OffViewMobs;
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
        net.vulkanmod.halcyon.rt.FinalImage.worldBegins();
    }

    @Inject(method = {"renderSky", "renderClouds"}, at = @At("HEAD"))
    private void halcyon$skyBegins(CallbackInfo ci) {
        net.vulkanmod.halcyon.rt.FinalImage.sky(true);
    }

    @Inject(method = {"renderSky", "renderClouds"}, at = @At("RETURN"))
    private void halcyon$skyEnds(CallbackInfo ci) {
        net.vulkanmod.halcyon.rt.FinalImage.sky(false);
    }

    @Inject(method = "renderEntity", at = @At("HEAD"))
    private void halcyon$drawn(Entity entity, double x, double y, double z, float partial, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        OffViewMobs.drawn(entity);
    }

    /** After entities and block entities, while the world's model-view matrix is still set. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V", ordinal = 1))
    private void halcyon$offView(DeltaTracker deltaTracker, boolean outline, Camera camera, GameRenderer renderer,
                                 LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        OffViewMobs.capture(deltaTracker, camera);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void halcyon$end(CallbackInfo ci) {
        EntityCapture.setPhase(EntityCapture.PHASE_NONE);
    }
}
