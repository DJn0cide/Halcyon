package net.vulkanmod.mixin.halcyon.accel;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.halcyon.rt.OffViewMeshing;
import net.vulkanmod.render.chunk.SectionGrid;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.build.RenderRegionBuilder;
import net.vulkanmod.render.chunk.build.task.TaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Once per frame, the sections the camera cannot see are meshed ahead of streaming (for ray tracing). docs/base. */
@Mixin(WorldRenderer.class)
public class WorldRendererM {
    @Shadow private ClientLevel level;
    @Shadow private int renderDistance;
    @Shadow private Vec3 cameraPos;
    @Shadow private SectionGrid sectionGrid;
    @Shadow private TaskDispatcher taskDispatcher;
    @Shadow public RenderRegionBuilder renderRegionCache;

    @Inject(method = "setupRenderer", at = @At(value = "INVOKE",
            target = "Lnet/vulkanmod/vulkan/memory/buffer/IndirectBuffer;reset()V"))
    private void halcyon$offView(CallbackInfo ci) {
        int sectionX = SectionPos.posToSectionCoord((float) this.cameraPos.x());
        int sectionZ = SectionPos.posToSectionCoord((float) this.cameraPos.z());
        OffViewMeshing.update(this.sectionGrid, this.taskDispatcher, this.renderRegionCache, this.renderDistance,
                sectionX, sectionZ, this.level.getMinSection(), this.level.getSectionsCount(), this.cameraPos);
    }
}
