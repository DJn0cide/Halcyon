package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.renderer.LevelRenderer;
import net.vulkanmod.halcyon.prof.GpuTimers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GPU timestamp marks between the parts of the world render (names the part that just ended). docs/profiler. */
@Mixin(value = LevelRenderer.class, priority = 1100)
public class BenchLevelM {
    private static final String LAYER = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V";

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = LAYER, ordinal = 0))
    private void halcyon$sky(CallbackInfo ci) {
        GpuTimers.mark("sky");
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = LAYER, ordinal = 2, shift = At.Shift.AFTER))
    private void halcyon$terrain(CallbackInfo ci) {
        GpuTimers.mark("terrain");
    }

    /** Before translucent terrain: call 3 with "fabulous" graphics, call 5 without. */
    @Inject(method = "renderLevel", at = {@At(value = "INVOKE", target = LAYER, ordinal = 3),
            @At(value = "INVOKE", target = LAYER, ordinal = 5)})
    private void halcyon$entities(CallbackInfo ci) {
        GpuTimers.mark("entities");
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void halcyon$translucent(CallbackInfo ci) {
        GpuTimers.mark("translucent+particles+weather");
    }
}
