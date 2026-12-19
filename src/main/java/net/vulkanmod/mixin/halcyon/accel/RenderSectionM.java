package net.vulkanmod.mixin.halcyon.accel;

import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.halcyon.rt.OffViewMeshing;
import net.vulkanmod.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A section was reset (mesh gone) or marked dirty (out of view meshing wakes up). docs/base. */
@Mixin(RenderSection.class)
public class RenderSectionM {
    @Inject(method = "reset", at = @At("TAIL"))
    private void halcyon$reset(CallbackInfo ci) {
        AccelFrame.meshChanged((RenderSection) (Object) this);
    }

    @Inject(method = "setDirty", at = @At("TAIL"))
    private void halcyon$dirty(boolean playerChanged, CallbackInfo ci) {
        OffViewMeshing.wake();
    }
}
