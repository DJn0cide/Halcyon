package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.item.ItemStack;
import net.vulkanmod.halcyon.material.Materials;
import net.vulkanmod.halcyon.rt.AccelFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** An item that is a glowing block (torch, lantern, glowstone) glows in the hand and on the ground as the block does: its level goes where EntityGlowM puts a mob's. */
@Mixin(ItemRenderer.class)
public class ItemGlowM {
    @ModifyVariable(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int halcyon$glow(int light, ItemStack stack) {
        return AccelFrame.ENABLED && LightTexture.block(light) < 15 ? light & ~15 | Materials.light(stack) : light;
    }
}
