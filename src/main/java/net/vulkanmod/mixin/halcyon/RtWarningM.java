package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.vulkanmod.halcyon.rt.RtSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the player once, on the title screen, that ray tracing is off and why. docs/base. */
@Mixin(TitleScreen.class)
public class RtWarningM {
    @Unique
    private static boolean halcyon$warned;

    @Inject(method = "init", at = @At("TAIL"))
    private void halcyon$warn(CallbackInfo ci) {
        if (halcyon$warned || RtSupport.enabled()) return;
        halcyon$warned = true;
        SystemToast.add(Minecraft.getInstance().getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatableWithFallback("halcyon.rt.off.title", "Halcyon: ray tracing is off"),
                Component.literal(RtSupport.problem()));
    }
}
