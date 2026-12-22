package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.Arrays;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * Short light lists for the cells of three nested grids around the camera (32 x 32 x 32 cells of 8, 16 and 32 blocks), made on the GPU from the
 * {@link LightTree} (lightcells.comp). They are made again only when the tree changed or the camera moved on by a few cells. One buffer for all
 * frames: the frames' work runs in order on one queue.
 */
final class LightCells {
    private static final int CELLS = 32, LEVELS = 3, FIRST = 8, STEP = 4;   // the grids move in steps of STEP cells
    private static final int CAPACITY = 1 << 20 /* most a cell's word can address; half of it ran out in a berry cave: 96 % of the picture without a list */, HEADER = 64;
    static final long BYTES = HEADER + CELLS * CELLS * CELLS * LEVELS * 4L + CAPACITY * 16L;

    private static long layout, pipelineLayout, module, pipeline, pool, buffer, allocation;
    private static long[] sets;
    private static int version = -1;
    /** The reach the lists were made for. */
    private static float reach = Float.NaN;
    private static final float[] built = new float[4 * LEVELS];
    private static int runs;

    private LightCells() {}

    static long buffer() {
        if (buffer == 0) init();
        return buffer;
    }
    static int runs() { return runs; }
    static void resetStats() { runs = 0; }

    /** After {@link LightList#update}: makes the lists again if anything changed. cam: world position. Ends with its own barrier. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack stack, double camX, double camY, double camZ) {
        buffer();
        float[] corner = new float[4 * LEVELS];
        for (int l = 0; l < LEVELS; l++) {
            int size = FIRST << l;
            double[] cam = {camX, camY, camZ};
            for (int a = 0; a < 3; a++) {
                double low = (Math.round(cam[a] / (size * STEP)) * STEP - CELLS / 2) * (double) size;
                corner[4 * l + a] = (float) (low - Math.floor(low / LightTree.WRAP) * LightTree.WRAP);
            }
            corner[4 * l + 3] = size;
        }
        if (version == LightList.version() && Arrays.equals(corner, built) && reach == TraceQuality.lightReach) return;
        reach = TraceQuality.lightReach;
        version = LightList.version();
        System.arraycopy(corner, 0, built, 0, corner.length);
        runs++;

        long set = sets[slot];
        var writes = VkWriteDescriptorSet.calloc(2, stack);
        PrimaryPass.buffer(writes.get(0), set, 0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, LightList.buffer(slot), LightList.bytes(slot), stack);
        PrimaryPass.buffer(writes.get(1), set, 1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, buffer, BYTES, stack);
        vkUpdateDescriptorSets(Vulkan.getVkDevice(), writes, null);

        ByteBuffer head = stack.calloc(HEADER);
        for (int i = 0; i < corner.length; i++) head.putFloat(4 * i, corner[i]);
        head.putInt(48, 0).putInt(52, CAPACITY);
        // the last frame may still read the lists
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT | VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        vkCmdUpdateBuffer(cb, buffer, 0, head);
        mem.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
        vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
        vkCmdDispatch(cb, CELLS / 4, CELLS / 4, CELLS / 4 * LEVELS);
        mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
    }

    private static void init() {
        VkDevice dev = Vulkan.getVkDevice();
        int frames = Math.max(1, Renderer.getFramesNum());
        long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT, false);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            var bindings = VkDescriptorSetLayoutBinding.calloc(2, stack);
            for (int i = 0; i < 2; i++) bindings.get(i).binding(i).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings), null, p), "light cells set layout");
            layout = p.get(0);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(layout)), null, p), "light cells pipeline layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("lightcells.comp", ShaderSource.load("lightcells.comp"), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "light cells shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "light cells pipeline");
            pipeline = p.get(0);
            var sizes = VkDescriptorPoolSize.calloc(1, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(2 * frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames).pPoolSizes(sizes), null, p), "light cells pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "light cells set");
                sets[s] = p.get(0);
            }
        }
        buffer = b[0];
        allocation = b[1];
        version = -1;
    }

    static void close() {
        if (buffer == 0) return;
        VkDevice dev = Vulkan.getVkDevice();
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer, allocation);
        buffer = 0;
    }
}
