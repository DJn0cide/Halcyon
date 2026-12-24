package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * Automatic exposure on the GPU (docs/plans/M4/exposure.md): histogram of the linear HDR frame, smoothed exposure in a small buffer, written into
 * two 1x1 images (the tone mapper's, and the one FSR 4.1 reads). Dev: -Dhalcyon.exposure=&lt;multiplier&gt; (fixed), -Dhalcyon.exposureBias=&lt;EV&gt;.
 */
public final class ExposurePass {
    private static final float DEV_FIXED = Float.parseFloat(System.getProperty("halcyon.exposure", "0"));
    /** The settings (Post processing page). Manual: the exposure is 2^compensation and nothing is followed. Automatic: compensation is added in EV. */
    public static volatile boolean manual = DEV_FIXED > 0;
    public static volatile float compensation = DEV_FIXED > 0 ? (float) (Math.log(DEV_FIXED) / Math.log(2)) : Float.parseFloat(System.getProperty("halcyon.exposureBias", "0"));
    /** FSR 4.1's exposure as a fraction of the tone mapper's (re-swept in 4.6), or a fixed number; "auto" lets FSR choose (FsrUpscaler). */
    private static final float FSR_SCALE = Float.parseFloat(System.getProperty("halcyon.fsr.exposureScale", "0.012"));
    private static final String FSR_PROP = System.getProperty("halcyon.fsr.exposure");
    private static final float FSR_FIXED = FSR_PROP == null || "auto".equals(FSR_PROP) ? 0f : Float.parseFloat(FSR_PROP);
    private static final int PUSH = 28, STATE_HEAD = 32, STATE_BYTES = STATE_HEAD + 128 * 4;

    private final long layout, pipelineLayout, module, pipeline, pool, sampler;
    private final long[] sets;
    private final long[] state;                                                   // {buffer, allocation, mapped}
    private final long[] img = new long[2], alloc = new long[2], view = new long[2];   // 0 tone mapper's exposure, 1 FSR's
    private boolean init;

    ExposurePass() {
        VkDevice dev = Vulkan.getVkDevice();
        int frames = Math.max(1, Renderer.getFramesNum());
        state = AccelUtil.createReadback(Vulkan.getAllocator(), STATE_BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        MemoryUtil.memSet(state[2], 0, STATE_BYTES);
        current = state;
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), state[1], 0, STATE_BYTES);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            for (int i = 0; i < 2; i++) {
                var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R32_SFLOAT)
                        .extent(e -> e.width(1).height(1).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                        .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
                var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
                check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, ai, p, pa, null), "create exposure image");
                img[i] = p.get(0);
                alloc[i] = pa.get(0);
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(img[i]).viewType(VK_IMAGE_VIEW_TYPE_2D).format(VK_FORMAT_R32_SFLOAT);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                check(vkCreateImageView(dev, vi, null, p), "exposure view");
                view[i] = p.get(0);
            }
            var b = VkDescriptorSetLayoutBinding.calloc(4, stack);
            int[] types = {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE};
            for (int i = 0; i < 4; i++) b.get(i).binding(i).descriptorType(types[i]).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(b), null, p), "exposure set layout");
            layout = p.get(0);
            var plci = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(layout))
                    .pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(PUSH));
            check(vkCreatePipelineLayout(dev, plci, null, p), "exposure pipeline layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("exposure.comp", ShaderSource.load("exposure.comp"), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "exposure shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "exposure pipeline");
            pipeline = p.get(0);
            var sizes = VkDescriptorPoolSize.calloc(3, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(frames);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(frames);
            sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(frames * 2);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames).pPoolSizes(sizes), null, p), "exposure pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
                        .pSetLayouts(stack.longs(layout)), p), "exposure set");
                sets[s] = p.get(0);
            }
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_NEAREST).minFilter(VK_FILTER_NEAREST)
                    .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), "exposure sampler");
            sampler = p.get(0);
        }
    }

    /** The 1x1 image the tone mapper reads (GENERAL layout). */
    long view() { return view[0]; }
    /** The 1x1 image FSR 4.1 reads (GENERAL layout). */
    long fsrImage() { return img[1]; }

    private static volatile long[] current;
    /** 0 to 1: how far the eye is used to the dark (a frame or two old). The sky pass shows stars by it. */
    static float darkAdapted() {
        long[] s = current;
        if (s == null) return 0f;
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), s[1], 0, STATE_HEAD);
        return Math.clamp(MemoryUtil.memGetFloat(s[2] + 12), 0f, 1f);
    }

    /** The exposure, the scene's mean luminance, how far the eye is used to the dark and log2 of the plain mean, as last written (a frame or two old): for the bench report. */
    float[] stats() {
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), state[1], 0, STATE_HEAD);
        return new float[]{(float) Math.pow(2, MemoryUtil.memGetFloat(state[2])), (float) Math.pow(2, MemoryUtil.memGetFloat(state[2] + 4)), MemoryUtil.memGetFloat(state[2] + 12), MemoryUtil.memGetFloat(state[2] + 16)};
    }

    /** The exposure in use (a frame or two old). */
    static float exposure() {
        long[] s = current;
        if (s == null) return 1f;
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), s[1], 0, STATE_HEAD);
        float ev = MemoryUtil.memGetFloat(s[2]);
        return ev > -20f && ev < 20f ? (float) Math.pow(2, ev) : 1f;
    }

    /** Does the sky reach the camera? */
    private static boolean openSky() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        return level != null && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, net.minecraft.core.BlockPos.containing(FrameCamera.x, FrameCamera.y, FrameCamera.z)) > 0;
    }

    /** Bench: frames left in which the exposure jumps to its target instead of adapting, so a picture does not depend on how long it waited. */
    public static volatile int snapFrames;

    /** Measures {@code srcView} (linear HDR, GENERAL, {@code w x h}) and updates the exposure images. Callers barrier the colour beforehand. */
    void record(VkCommandBuffer cb, int slot, MemoryStack stack, long srcView, int w, int h, float dt, boolean reset) {
        if (!init) {
            var ib = VkImageMemoryBarrier.calloc(2, stack);
            for (int i = 0; i < 2; i++) {
                ib.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                        .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                        .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(img[i]);
                ib.get(i).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            }
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, ib);
            init = true;
        }
        var writes = VkWriteDescriptorSet.calloc(4, stack);
        PrimaryPass.sampledGeneral(writes.get(0), sets[slot], 0, srcView, sampler, stack);
        PrimaryPass.buffer(writes.get(1), sets[slot], 1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, state[0], STATE_BYTES, stack);
        PrimaryPass.storageImage(writes.get(2), sets[slot], 2, view[0], stack);
        PrimaryPass.storageImage(writes.get(3), sets[slot], 3, view[1], stack);
        vkUpdateDescriptorSets(Vulkan.getVkDevice(), writes, null);

        // clear the histogram (the exposure before it stays)
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
        vkCmdFillBuffer(cb, state[0], STATE_HEAD, STATE_BYTES - STATE_HEAD, 0);
        mem.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);

        if (snapFrames > 0) { snapFrames--; reset = true; }
        ByteBuffer push = stack.malloc(PUSH);
        push.putInt(0, 0).putInt(4, (reset ? 1 : 0) | (PlanetModel.cameraRadiusKm(FrameCamera.y) > PlanetModel.EARTH_RADIUS_KM + 40 || SkyPass.inSpace() ? 2 : 0) | (openSky() ? 4 : 0)).putFloat(8, dt).putFloat(12, manual ? (float) Math.pow(2, compensation) : 0f).putFloat(16, manual ? 0f : compensation).putFloat(20, FSR_SCALE).putFloat(24, FSR_FIXED);
        vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
        vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(sets[slot]), null);
        vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
        vkCmdDispatch(cb, (w / 2 + 7) / 8, (h / 2 + 7) / 8, 1);
        mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        push.putInt(0, 1);
        vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
        vkCmdDispatch(cb, 1, 1, 1);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
    }

    void close() {
        VkDevice dev = Vulkan.getVkDevice();
        vkDestroySampler(dev, sampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        for (int i = 0; i < 2; i++) {
            vkDestroyImageView(dev, view[i], null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), img[i], alloc[i]);
        }
        if (current == state) current = null;
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), state[0], state[1]);
    }
}
