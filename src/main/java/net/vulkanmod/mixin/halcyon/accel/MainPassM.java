package net.vulkanmod.mixin.halcyon.accel;

import net.vulkanmod.halcyon.prof.ProfilerOverlay;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.pass.DefaultMainPass;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Entity structures, top level and the primary pass go after the main render pass ends. docs/base. */
@Mixin(DefaultMainPass.class)
public class MainPassM {
    @Inject(method = "end", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/vulkanmod/vulkan/Renderer;endRenderPass(Lorg/lwjgl/vulkan/VkCommandBuffer;)V"))
    private void halcyon$late(VkCommandBuffer commandBuffer, CallbackInfo ci) {
        AccelFrame.recordLate(commandBuffer, Renderer.getCurrentFrame());
        ProfilerOverlay.draw((DefaultMainPass) (Object) this);   // after the ray traced picture was copied over the frame
    }
}
