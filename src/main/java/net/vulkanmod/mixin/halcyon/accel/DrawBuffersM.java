package net.vulkanmod.mixin.halcyon.accel;

import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.buffer.DrawBuffers;
import net.vulkanmod.render.chunk.build.UploadBuffer;
import net.vulkanmod.render.vertex.TerrainRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A section's mesh was uploaded or freed: the acceleration structure scheduler hears about it. docs/base. */
@Mixin(DrawBuffers.class)
public class DrawBuffersM {
    @Inject(method = "upload", at = @At("TAIL"))
    private void halcyon$uploaded(RenderSection section, UploadBuffer buffer, TerrainRenderType renderType, CallbackInfo ci) {
        AccelFrame.meshChanged(section);
    }

    @Inject(method = "free", at = @At("TAIL"))
    private void halcyon$freed(RenderSection section, TerrainRenderType renderType, CallbackInfo ci) {
        AccelFrame.meshChanged(section);
    }
}
