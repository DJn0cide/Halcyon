package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.vulkanmod.halcyon.rt.FinalImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The darkened edges, a pumpkin or frost lie over the whole picture: for frame generation they belong to the picture, not to the interface, or it holds everything under them still. */
@Mixin(Gui.class)
public class FrameGenGuiM {
    @Inject(method = "renderCameraOverlays", at = @At("RETURN"))
    private void pictureIsDone(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        graphics.flush();
        FinalImage.beforeInterface();
    }
}
