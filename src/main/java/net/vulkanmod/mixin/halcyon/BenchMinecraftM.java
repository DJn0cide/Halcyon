package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.bench.BenchRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Frame boundary for the bench runner. docs/profiler. */
@Mixin(Minecraft.class)
public class BenchMinecraftM {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void halcyon$frame(boolean tick, CallbackInfo ci) {
        BenchRunner.frame();
    }
}
