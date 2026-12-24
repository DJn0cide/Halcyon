package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.vulkanmod.halcyon.rt.AccelFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mobs that give themselves light (blazes, magma cubes, glow squids, allays, vexes, glowing item frames) glow in the ray traced picture. The game only draws them as if
 * they stood in light; half that level (a whole body as bright as a lamp is plain white, its texture gone) goes into the four bits of the light value it leaves empty, where EntityCapture finds it.
 */
@Mixin(EntityRenderer.class)
public class EntityGlowM<T extends Entity> {
    /** A burning mob is lit by its flames, it does not glow itself. */
    @Redirect(method = "getBlockLightLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isOnFire()Z"))
    private boolean halcyon$burning(Entity entity) {
        return !AccelFrame.ENABLED && entity.isOnFire();
    }

    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void halcyon$glow(T entity, float partial, CallbackInfoReturnable<Integer> cir) {
        if (!AccelFrame.ENABLED) return;
        int packed = cir.getReturnValue(), own = LightTexture.block(packed);
        int around = entity.level().getBrightness(LightLayer.BLOCK, BlockPos.containing(entity.getLightProbePosition(partial)));
        cir.setReturnValue(LightTexture.pack(Math.min(own, 14), LightTexture.sky(packed)) | (own > around ? (own + 1) / 2 : 0));   // 15 is left to what the game calls fully bright
    }
}
