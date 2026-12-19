package net.vulkanmod.mixin.halcyon.accel;

import net.vulkanmod.halcyon.rt.AreaAddresses;
import net.vulkanmod.halcyon.rt.StableArea;
import net.vulkanmod.render.chunk.buffer.AreaBuffer;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An area buffer keeps one number for life, even when it is reallocated (its Vulkan buffer changes, its offsets do
 * not): the ray tracing shaders look the buffer up by that number each frame (AreaAddresses). docs/base.
 */
@Mixin(AreaBuffer.class)
public class AreaBufferM implements StableArea {
    @Unique
    private final int halcyon$stableId = AreaAddresses.register();

    @Override
    public int halcyon$stableId() {
        return this.halcyon$stableId;
    }

    @Inject(method = "allocateBuffer", at = @At("RETURN"))
    private void halcyon$allocated(CallbackInfoReturnable<Buffer> cir) {
        AreaAddresses.set(this.halcyon$stableId, cir.getReturnValue().getId());
    }

    @Inject(method = "freeBuffer", at = @At("HEAD"))
    private void halcyon$freed(CallbackInfo ci) {
        AreaAddresses.set(this.halcyon$stableId, 0);   // the ray tracing pass must not read it any more
    }
}
