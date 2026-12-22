package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.vulkanmod.halcyon.rt.LightList;
import net.vulkanmod.halcyon.rt.OffViewMeshing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Edits out of view are meshed ahead of streaming. docs/base. */
@Mixin(LevelRenderer.class)
public class LevelBlockChangedM {
    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void halcyon$blockChanged(BlockGetter level, BlockPos pos, BlockState oldState, BlockState newState,
                                      int flags, CallbackInfo ci) {
        OffViewMeshing.blockChanged(pos.getX(), pos.getY(), pos.getZ());
        LightList.blockChanged(pos.getX(), pos.getY(), pos.getZ(), oldState, newState);
    }
}
