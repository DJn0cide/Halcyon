package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.*;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * 4.7 cost spike (docs/plans/M4/foliage.md), run once at the end of warm-up with -Dhalcyon.rt.swaySpike=true: what moving foliage
 * costs per frame at several sway distances. Synthetic leaf faces with the triangle and section counts counted in the forest
 * scene; a compute pass writes moved positions, then one structure per section is refitted (or rebuilt). Times are the GPU's
 * own, on an otherwise idle queue; the extra cost of tracing the separate structures is not in them.
 */
public final class SwaySpike {
    private static final int[][] CASES = {{32, 64528, 19}, {48, 121584, 38}, {96, 365986, 169}};   // radius, triangles, sections
    private static final int ITERATIONS = 60, WARM = 10;

    private final VkDevice dev = Vulkan.getVkDevice();
    private final long allocator = Vulkan.getAllocator();
    private final List<long[]> buffers = new ArrayList<>();

    public static Map<String, Object> run() {
        if (!Boolean.getBoolean("halcyon.rt.swaySpike") || !RtSupport.enabled()) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            new SwaySpike().all(out);
        } catch (Throwable t) {
            t.printStackTrace();
            out.put("error", String.valueOf(t));
        }
        return out;
    }

    private long[] buffer(long size, int usage, boolean host) {
        long[] b = createBuffer(allocator, size, usage | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, host);
        buffers.add(b);
        return b;
    }

    private void all(Map<String, Object> out) {
        vkDeviceWaitIdle(dev);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            var range = VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(36);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pPushConstantRanges(range), null, p), "layout");
            long layout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("sway_spike.comp", ShaderSource.load("sway_spike.comp"), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "module");
            long module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "pipeline");
            long pipeline = p.get(0);
            check(vkCreateQueryPool(dev, VkQueryPoolCreateInfo.calloc(stack).sType$Default().queryType(VK_QUERY_TYPE_TIMESTAMP).queryCount(3), null, p), "queries");
            long queries = p.get(0);
            var props = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(DeviceManager.physicalDevice, props);
            double period = props.limits().timestampPeriod();

            for (int[] c : CASES) {
                out.put("r" + c[0] + "_refit", one(c[1], c[2], false, pipeline, layout, queries, period));
                out.put("r" + c[0] + "_rebuild", one(c[1], c[2], true, pipeline, layout, queries, period));
            }
            out.put("r96_refit_merged", one(365986, 36, false, pipeline, layout, queries, period));
            vkDestroyQueryPool(dev, queries, null);
            vkDestroyPipeline(dev, pipeline, null);
            vkDestroyShaderModule(dev, module, null);
            vkDestroyPipelineLayout(dev, layout, null);
        }
    }

    private Map<String, Object> one(int triangles, int sections, boolean rebuild, long pipeline, long layout, long queries, double period) {
        int quads = Math.max(1, triangles / 2 / sections), verts = quads * 4, tris = quads * 2;
        Random rnd = new Random(47);
        int input = VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
        long[] index = buffer(quads * 24L, input, true);
        for (int q = 0, i = 0; q < quads; q++)
            for (int k : new int[]{0, 1, 2, 2, 3, 0}) MemoryUtil.memPutInt(index[2] + 4L * i++, q * 4 + k);
        long[] src = buffer((long) sections * verts * 20, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, true);
        for (int s = 0; s < sections; s++)
            for (int q = 0; q < quads; q++) {   // a face of a random block in a canopy slab
                int[] cell = {rnd.nextInt(16), 4 + rnd.nextInt(8), rnd.nextInt(16)};
                int axis = rnd.nextInt(3), u = (axis + 1) % 3, v = (axis + 2) % 3;
                for (int k = 0; k < 4; k++) {
                    float[] pos = {cell[0] - 8, cell[1] - 8, cell[2] - 8};
                    pos[u] += k == 1 || k == 2 ? 1 : 0;
                    pos[v] += k >= 2 ? 1 : 0;
                    long at = src[2] + ((long) s * verts + q * 4 + k) * 20;
                    for (int j = 0; j < 3; j++) MemoryUtil.memPutShort(at + j * 2L, (short) Math.round(pos[j] * 2048));
                }
            }
        long[] dst = buffer((long) sections * verts * 8, input, false);
        long[] xf = buffer(48, input, true);
        float[] m = {32767f / 2048, 0, 0, 0, 0, 32767f / 2048, 0, 0, 0, 0, 32767f / 2048, 0};
        for (int i = 0; i < 12; i++) MemoryUtil.memPutFloat(xf[2] + i * 4L, m[i]);
        long srcA = bufferAddress(dev, src[0]), dstA = bufferAddress(dev, dst[0]);

        int flags = rebuild ? VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR
                : VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR;
        long[] as = new long[sections];
        long asBytes = 0, scratchBytes, updateEach, buildEach;
        var geoms = VkAccelerationStructureGeometryKHR.calloc(sections);
        var infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(sections);
        var ranges = VkAccelerationStructureBuildRangeInfoKHR.calloc(sections);
        PointerBuffer pRanges = MemoryUtil.memAllocPointer(sections);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int s = 0; s < sections; s++) {
                var g = geoms.get(s).sType$Default().geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR);   // not opaque: alpha tested
                var t = g.geometry().triangles().sType$Default().vertexFormat(org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SNORM)
                        .vertexStride(8).maxVertex(verts - 1).indexType(VK_INDEX_TYPE_UINT32);
                t.vertexData().deviceAddress(dstA + (long) s * verts * 8);
                t.indexData().deviceAddress(bufferAddress(dev, index[0]));
                t.transformData().deviceAddress(bufferAddress(dev, xf[0]));
                infos.get(s).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR).flags(flags).geometryCount(1)
                        .pGeometries(VkAccelerationStructureGeometryKHR.create(g.address(), 1));
                ranges.get(s).primitiveCount(tris);
                pRanges.put(s, ranges.get(s).address());
            }
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            infos.get(0).mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR);
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, infos.get(0), stack.ints(tris), sizes);
            long asSize = align(sizes.accelerationStructureSize(), 256);
            buildEach = align(sizes.buildScratchSize(), 256);
            updateEach = align(sizes.updateScratchSize(), 256);
            for (int s = 0; s < sections; s++) {
                long[] b = buffer(asSize, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR, false);
                as[s] = createStructure(dev, b[0], asSize, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
                asBytes += asSize;
            }
        }
        long[] scratch = buffer(sections * Math.max(buildEach, updateEach) + 4096, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, false);
        long scratchA = align(bufferAddress(dev, scratch[0]), 256);
        scratchBytes = sections * (rebuild ? buildEach : updateEach);

        double[] deform = new double[ITERATIONS], build = new double[ITERATIONS], cpu = new double[ITERATIONS];
        ByteBuffer push = MemoryUtil.memAlloc(36);
        for (int it = -WARM; it < ITERATIONS; it++) {
            boolean first = it == -WARM;
            var cb = DeviceManager.getGraphicsQueue().beginCommands();
            long c0 = System.nanoTime();
            vkCmdResetQueryPool(cb.handle, queries, 0, 3);
            vkCmdWriteTimestamp(cb.handle, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, queries, 0);
            vkCmdBindPipeline(cb.handle, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            for (int s = 0; s < sections; s++) {
                long a = srcA + (long) s * verts * 20, d = dstA + (long) s * verts * 8;
                push.putLong(0, a).putLong(8, d).putFloat(16, (s % 13 - 6) * 12f).putFloat(20, 0f).putFloat(24, (s / 13 - 6) * 12f)
                        .putFloat(28, it * 0.016f).putInt(32, verts);
                vkCmdPushConstants(cb.handle, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
                vkCmdDispatch(cb.handle, (verts + 63) / 64, 1, 1);
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                        .dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
                vkCmdPipelineBarrier(cb.handle, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,
                        0, barrier, null, null);
            }
            vkCmdWriteTimestamp(cb.handle, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, queries, 1);
            boolean update = !rebuild && !first;
            for (int s = 0; s < sections; s++) {
                infos.get(s).mode(update ? VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR : VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
                        .srcAccelerationStructure(update ? as[s] : VK_NULL_HANDLE).dstAccelerationStructure(as[s]);
                infos.get(s).scratchData().deviceAddress(scratchA + s * (update ? updateEach : buildEach));
            }
            vkCmdBuildAccelerationStructuresKHR(cb.handle, infos, pRanges);
            buildBarrier(cb.handle);
            vkCmdWriteTimestamp(cb.handle, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, queries, 2);
            long recorded = System.nanoTime() - c0;
            DeviceManager.getGraphicsQueue().submitCommands(cb);
            DeviceManager.getGraphicsQueue().waitIdle();
            if (it >= 0) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    LongBuffer r = stack.mallocLong(3);
                    check(vkGetQueryPoolResults(dev, queries, 0, 3, r, 8, VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT), "times");
                    deform[it] = (r.get(1) - r.get(0)) * period * 1e-6;
                    build[it] = (r.get(2) - r.get(1)) * period * 1e-6;
                    cpu[it] = recorded * 1e-6;
                }
            }
        }
        // did the pass really write? copy section 0 back and count vertices that differ from the source
        long[] back = createReadback(allocator, verts * 8L, VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        buffers.add(back);
        var copyCb = DeviceManager.getGraphicsQueue().beginCommands();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            vkCmdCopyBuffer(copyCb.handle, dst[0], back[0], VkBufferCopy.calloc(1, stack).size(verts * 8L));
        }
        DeviceManager.getGraphicsQueue().submitCommands(copyCb);
        DeviceManager.getGraphicsQueue().waitIdle();
        Vma.vmaInvalidateAllocation(allocator, back[1], 0, verts * 8L);
        int moved = 0;
        for (int v = 0; v < verts; v++)
            if (MemoryUtil.memGetShort(back[2] + v * 8L) != MemoryUtil.memGetShort(src[2] + v * 20L)) moved++;

        for (long a : as) vkDestroyAccelerationStructureKHR(dev, a, null);
        for (long[] b : buffers) Vma.vmaDestroyBuffer(allocator, b[0], b[1]);
        buffers.clear();
        MemoryUtil.memFree(push);
        MemoryUtil.memFree(pRanges);
        ranges.free();
        infos.free();
        geoms.free();

        Map<String, Object> m2 = new LinkedHashMap<>();
        m2.put("movedShare", Math.round(100.0 * moved / verts) / 100.0);
        m2.put("triangles", tris * sections);
        m2.put("sections", sections);
        m2.put("deformGpuMs", median(deform));
        m2.put("buildGpuMs", median(build));
        m2.put("cpuRecordMs", median(cpu));
        m2.put("movedVerticesMB", mb((long) sections * verts * 8));
        m2.put("structuresMB", mb(asBytes));
        m2.put("scratchMB", mb(scratchBytes));
        return m2;
    }

    private static double median(double[] v) {
        Arrays.sort(v);
        return Math.round(v[v.length / 2] * 1000) / 1000.0;
    }
}
