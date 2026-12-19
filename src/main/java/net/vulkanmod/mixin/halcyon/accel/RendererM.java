package net.vulkanmod.mixin.halcyon.accel;

import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.halcyon.rt.PrimaryPass;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The ray tracing hooks in the renderer's frame: acceleration structure work before the main pass, depth capture
 * when the game clears depth, shutdown. Applied only with -Dhalcyon.rt.accel (MixinPlugin); docs/base.
 */
@Mixin(Renderer.class)
public class RendererM {
    @Shadow private boolean flushing;
    @Shadow private VkCommandBuffer currentCmdBuffer;
    @Shadow private static int currentFrame;

    /** After the command buffer begins (and the profiler's first stamp), before the main pass. */
    @Inject(method = "beginRenderPass", at = @At(value = "INVOKE",
            target = "Lnet/vulkanmod/vulkan/pass/MainPass;begin(Lorg/lwjgl/vulkan/VkCommandBuffer;Lorg/lwjgl/system/MemoryStack;)V"))
    private void halcyon$record(org.lwjgl.system.MemoryStack stack, CallbackInfo ci) {
        if (!this.flushing) AccelFrame.record(this.currentCmdBuffer, currentFrame);
    }

    @Inject(method = "cleanUpResources", at = @At(value = "INVOKE",
            target = "Lnet/vulkanmod/render/chunk/WorldRenderer;cleanUp()V"))
    private void halcyon$shutdown(CallbackInfo ci) {
        AccelFrame.shutdown();
    }

    /** The game clears depth before the hand: the last look at the world's depth. */
    @Inject(method = "clearAttachments(III)V", at = @At("HEAD"))
    private static void halcyon$captureDepth(int v, int width, int height, CallbackInfo ci) {
        if (!Renderer.skipRendering && v == org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT) PrimaryPass.captureDepth();
    }
}
