package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.gui.screens.TitleScreen;
import net.vulkanmod.halcyon.bench.BenchRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Starts a bench run once the title screen is up. docs/profiler. */
@Mixin(TitleScreen.class)
public class BenchTitleM {
    @Inject(method = "init", at = @At("TAIL"))
    private void halcyon$bench(CallbackInfo ci) {
        BenchRunner.openWorld((TitleScreen) (Object) this);
    }
}
