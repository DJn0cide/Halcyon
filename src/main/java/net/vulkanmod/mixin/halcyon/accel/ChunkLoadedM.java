package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.vulkanmod.halcyon.rt.LightList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A chunk's blocks arrived, maybe into a chunk that was there already (the server sends some twice): its lights and ground are looked up again. */
@Mixin(ClientLevel.class)
public class ChunkLoadedM {
    @Inject(method = "onChunkLoaded", at = @At("TAIL"))
    private void halcyon$chunkLoaded(ChunkPos pos, CallbackInfo ci) {
        LightList.chunkLoaded((ClientLevel) (Object) this, pos.x, pos.z);
    }
}
