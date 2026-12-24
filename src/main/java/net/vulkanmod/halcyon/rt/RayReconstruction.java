package net.vulkanmod.halcyon.rt;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryBarrier;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Stands in for the denoiser when DLSS Ray Reconstruction does the denoising (docs/plans/M4/dlss.md). That one denoises and upscales in one go, so this
 * only writes the noisy picture and the images it reads; {@link DlssUpscaler} hands them over.
 */
final class RayReconstruction implements Denoiser {
    static final int DIFFUSE = 0, SPECULAR = 1, NORMAL = 2, DISTANCE = 3;
    static final int[] FORMATS = {VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R32_SFLOAT};
    private final ImageStage stage = new ImageStage("dlss_guides.comp", "ray reconstruction guides", 8, 5, false, 0, 1);
    /** Colour of the two lobes, normal and roughness, distance of the reflected ray. */
    StorageImages guides;

    @Override public String name() { return "DLSS Ray Reconstruction"; }
    @Override public long bytes() { return guides == null ? 0 : guides.bytes(); }

    @Override public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {
        int w = in.frame().width(), h = in.frame().height();
        if (guides == null || guides.width != w || guides.height != h) {
            if (guides != null) guides.close();
            guides = new StorageImages("ray reconstruction guides", w, h, FORMATS);
        }
        guides.recordInit(cb, stack);
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        long[] g = in.guides().view, s = in.signals().view, o = guides.view;
        stage.record(cb, slot, 0, stack, new long[]{g[GBuffer.IDS], g[GBuffer.SHADE_NORMAL], g[GBuffer.MATERIAL], g[GBuffer.ALBEDO], s[SignalTargets.LIGHT], s[SignalTargets.DIRECT],
                s[SignalTargets.EXTRA], s[SignalTargets.COLOURS]}, new long[]{in.outView(), o[DIFFUSE], o[SPECULAR], o[NORMAL], o[DISTANCE]}, 0, 0, w, h, null);
    }

    @Override public void close() {
        if (guides != null) guides.close();
        guides = null;
        stage.close();
    }
}
