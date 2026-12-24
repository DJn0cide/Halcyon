package net.vulkanmod.mixin.halcyon.accel;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import net.vulkanmod.halcyon.rt.EntityCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The ray tracing copy of entity draws, taken where the draw is issued. VulkanMod's own BufferUploaderM overwrites
 * drawWithShader, so this mixin has a higher priority (applied after it, Mixin refuses otherwise). docs/base.
 */
@Mixin(value = BufferUploader.class, priority = 1100)
public class BufferUploaderAccelM {
    /** Mobs out of view (OffViewMobs), and everything the ray traced picture replaces (FinalImage): the raster does not draw it. */
    @Inject(method = "drawWithShader", at = @At("HEAD"), cancellable = true)
    private static void halcyon$captureOnly(MeshData meshData, CallbackInfo ci) {
        if (EntityCapture.captureOnly(meshData) || net.vulkanmod.halcyon.rt.FinalImage.taken(meshData)) ci.cancel();
    }

    @Inject(method = "drawWithShader", at = @At(value = "INVOKE",
            target = "Lnet/vulkanmod/vulkan/Drawer;draw(Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;I)V"))
    private static void halcyon$capture(MeshData meshData, CallbackInfo ci) {
        EntityCapture.capture(meshData);
    }
}
