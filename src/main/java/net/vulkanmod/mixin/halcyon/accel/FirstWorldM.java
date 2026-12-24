package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.ui.HalcyonSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before a world is shown: an upscaler for players who never chose one (outside any frame, as trying one out makes its context). */
@Mixin(Minecraft.class)
public class FirstWorldM {
    @Inject(method = "setLevel", at = @At("HEAD"))
    private void halcyon$upscaler(CallbackInfo ci) {
        HalcyonSettings.chooseUpscaler();
    }
}
