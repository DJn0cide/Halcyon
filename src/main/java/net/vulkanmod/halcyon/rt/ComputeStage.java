package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * A full-screen compute pass of one sampled image in and one storage image out (binding 0 and 1, both GENERAL), 8x8 groups,
 * one descriptor set per frame slot. The bilinear upscaler and the tonemap pass are two of these.
 */
final class ComputeStage {
    private final String what;
    private final long layout, pipelineLayout, module, pipeline, pool, sampler;
    private final long[] sets;

    ComputeStage(String shader, String what) { this(shader, what, 0); }
    ComputeStage(String shader, String what, int pushBytes) { this(shader, what, pushBytes, false); }

    /** pushBytes > 0: the shader has a push constant block of that size, passed to record. */
    /** extraSampled: a second sampled input at binding 2. */
    ComputeStage(String shader, String what, int pushBytes, boolean extraSampled) {
        this.what = what;
        VkDevice dev = Vulkan.getVkDevice();
        int frames = Math.max(1, Renderer.getFramesNum());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var b = VkDescriptorSetLayoutBinding.calloc(extraSampled ? 3 : 2, stack);
            b.get(0).binding(0).descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            b.get(1).binding(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            if (extraSampled) b.get(2).binding(2).descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(b), null, p), what + " set layout");
            layout = p.get(0);
            var plci = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(layout));
            if (pushBytes > 0) plci.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(pushBytes));
            check(vkCreatePipelineLayout(dev, plci, null, p), what + " pipeline layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader(shader, ShaderSource.load(shader), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), what + " shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), what + " pipeline");
            pipeline = p.get(0);
            var sizes = VkDescriptorPoolSize.calloc(2, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(frames * (extraSampled ? 2 : 1));
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames).pPoolSizes(sizes), null, p), what + " pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
                        .pSetLayouts(stack.longs(layout)), p), what + " set");
                sets[s] = p.get(0);
            }
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR)
                    .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), what + " sampler");
            sampler = p.get(0);
        }
    }

    /** Binds src (sampled) and dst (stored), and dispatches over the destination size. */
    void record(VkCommandBuffer cb, int slot, MemoryStack stack, long srcView, long dstView, int w, int h) { record(cb, slot, stack, srcView, dstView, w, h, null); }

    void record(VkCommandBuffer cb, int slot, MemoryStack stack, long srcView, long dstView, int w, int h, java.nio.ByteBuffer push) { record(cb, slot, stack, srcView, dstView, 0, w, h, push); }

    void record(VkCommandBuffer cb, int slot, MemoryStack stack, long srcView, long dstView, long extraView, int w, int h, java.nio.ByteBuffer push) {
        var writes = VkWriteDescriptorSet.calloc(extraView != 0 ? 3 : 2, stack);
        PrimaryPass.sampledGeneral(writes.get(0), sets[slot], 0, srcView, sampler, stack);
        PrimaryPass.storageImage(writes.get(1), sets[slot], 1, dstView, stack);
        if (extraView != 0) PrimaryPass.sampledGeneral(writes.get(2), sets[slot], 2, extraView, sampler, stack);
        vkUpdateDescriptorSets(Vulkan.getVkDevice(), writes, null);
        vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
        vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(sets[slot]), null);
        if (push != null) vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
        vkCmdDispatch(cb, (w + 7) / 8, (h + 7) / 8, 1);
    }

    void close() {
        VkDevice dev = Vulkan.getVkDevice();
        vkDestroySampler(dev, sampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
    }
}
