package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * A full-screen compute pass (8x8 groups) with any number of images: sampled inputs at bindings 0.., stored outputs after them, then one uniform
 * buffer when asked for. Everything stays in GENERAL layout. {@code runs} = how often one frame records it (a descriptor set each).
 */
final class ImageStage {
    private final int sampled, stored, runs;
    private final String what;
    private final boolean uniform;
    private final long layout, pipelineLayout, module, pipeline, pool, sampler;
    private final long[] sets;
    /** Bindings read with a filtering sampler (float images only); 0 = none. */
    private long linearSampler, linearBindings;
    /** Bindings whose image goes on with its other side beyond the edge; filtered. */
    private long repeatSampler, repeatBindings;

    ImageStage(String shader, String what, int sampled, int stored, boolean uniform, int pushBytes, int runs, String... defines) {
        this.sampled = sampled;
        this.stored = stored;
        this.uniform = uniform;
        this.runs = runs;
        this.what = what;
        long since = System.nanoTime();
        VkDevice dev = Vulkan.getVkDevice();
        int n = Math.max(1, Renderer.getFramesNum()) * runs, bindings = sampled + stored + (uniform ? 1 : 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var b = VkDescriptorSetLayoutBinding.calloc(bindings, stack);
            for (int i = 0; i < bindings; i++) b.get(i).binding(i).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT)
                    .descriptorType(i < sampled ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : i < sampled + stored ? VK_DESCRIPTOR_TYPE_STORAGE_IMAGE : VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(b), null, p), what + " set layout");
            layout = p.get(0);
            var plci = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(layout));
            if (pushBytes > 0) plci.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(pushBytes));
            check(vkCreatePipelineLayout(dev, plci, null, p), what + " pipeline layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader(shader, ShaderSource.load(shader, defines), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), what + " module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            ci.get(0).flags(PipelineStats.flags());
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), what + " pipeline");
            pipeline = p.get(0);
            PipelineStats.report(what, pipeline);
            var sizes = VkDescriptorPoolSize.calloc(uniform ? 3 : 2, stack);       // a count of 0 is not allowed
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(Math.max(1, n * sampled));
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(n * stored);
            if (uniform) sizes.get(2).type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(n);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(n).pPoolSizes(sizes), null, p), what + " pool");
            pool = p.get(0);
            sets = new long[n];
            for (int s = 0; s < n; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), what + " set");
                sets[s] = p.get(0);
            }
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_NEAREST).minFilter(VK_FILTER_NEAREST)
                    .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), what + " sampler");
            sampler = p.get(0);
        }
        PipelineStats.built(what, since);
    }

    /** These sampled bindings are filtered between texels. */
    ImageStage linear(int... bindings) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateSampler(Vulkan.getVkDevice(), VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR)
                    .mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR).maxLod(16).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), "linear sampler");
            linearSampler = p.get(0);
        }
        for (int b : bindings) linearBindings |= 1L << b;
        return this;
    }

    /** This sampled binding is the block atlas: its view and sampler are looked up at every recording. */
    ImageStage atlas(int binding) { atlasBinding = binding; return this; }
    private int atlasBinding = -1;

    long repeating() { return repeatSampler; }
    /** These sampled bindings are filtered and repeat; of images in several sizes, between the sizes, too. */
    ImageStage repeating(int... bindings) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateSampler(Vulkan.getVkDevice(), VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR)
                    .mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR).maxLod(16).addressModeU(VK_SAMPLER_ADDRESS_MODE_REPEAT).addressModeV(VK_SAMPLER_ADDRESS_MODE_REPEAT).addressModeW(VK_SAMPLER_ADDRESS_MODE_REPEAT), null, p), "repeating sampler");
            repeatSampler = p.get(0);
        }
        for (int b : bindings) repeatBindings |= 1L << b;
        return this;
    }

    /** Records run {@code run} of this frame: {@code in} are the sampled views, {@code out} the stored ones, in binding order. */
    void record(VkCommandBuffer cb, int slot, int run, MemoryStack outer, long[] in, long[] out, long ubo, long uboBytes, int w, int h, ByteBuffer push) {
        if (in.length != sampled || out.length != stored) throw new IllegalArgumentException("wrong number of images");
        long set = sets[slot * runs + run];
        try (MemoryStack stack = outer.push()) {
            var writes = VkWriteDescriptorSet.calloc(sampled + stored + (uniform ? 1 : 0), stack);
            for (int i = 0; i < sampled; i++) if (i == atlasBinding) PrimaryPass.sampledAtlas(writes.get(i), set, i, stack); else PrimaryPass.sampledGeneral(writes.get(i), set, i, in[i], (linearBindings >> i & 1) != 0 ? linearSampler : (repeatBindings >> i & 1) != 0 ? repeatSampler : sampler, stack);
            for (int i = 0; i < stored; i++) PrimaryPass.storageImage(writes.get(sampled + i), set, sampled + i, out[i], stack);
            if (uniform) PrimaryPass.buffer(writes.get(sampled + stored), set, sampled + stored, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, ubo, uboBytes, stack);
            vkUpdateDescriptorSets(Vulkan.getVkDevice(), writes, null);
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
            if (push != null) vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
            vkCmdDispatch(cb, (w + 7) / 8, (h + 7) / 8, 1);
            net.vulkanmod.halcyon.prof.GpuTimers.mark(what);
        }
    }

    void close() {
        VkDevice dev = Vulkan.getVkDevice();
        vkDestroySampler(dev, sampler, null);
        if (linearSampler != 0) vkDestroySampler(dev, linearSampler, null);
        if (repeatSampler != 0) vkDestroySampler(dev, repeatSampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
    }
}
