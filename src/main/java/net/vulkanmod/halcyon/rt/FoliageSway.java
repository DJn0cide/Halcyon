package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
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
 * Moving foliage in the traced scene (docs/plans/M4/foliage.md). For each foliage structure within the sway distance: a positions-only
 * copy of its vertices, written by sway.comp every frame, and a structure of the same geometry layout refitted from it. The top level
 * takes this structure instead of the still one, so the shading table and hit shaders do not change. Beyond the distance the still
 * structure is used (the sway has faded to nothing there).
 */
final class FoliageSway implements AutoCloseable {
    /** One vertex range of a structure: area and first vertex in the raster buffer, vertex count, section offset in the structure. */
    record Range(int area, int first, int count, boolean opaque, int dx, int dy, int dz) {}

    /** A still foliage structure the scheduler offers: its ranges, origin and section bounds. geom identifies its content. */
    record Source(long[] geom, Range[] ranges, int ox, int oy, int oz, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

    private static final class Moving {
        Range[] ranges;
        int ox, oy, oz;
        long vbuf, valloc, vaddr, tbuf, talloc, taddr, abuf, aalloc, as, address, bytes, buildScratch, updateScratch, retireAt, seen;
        boolean built;
    }

    private static final long SCRATCH = 32L << 20;
    private static final int PUSH = 80;
    private static final int FLAGS = VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
            | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR;

    private final VkDevice dev = Vulkan.getVkDevice();
    private final long allocator = Vulkan.getAllocator();
    private final int frames = Math.max(1, Renderer.getFramesNum());
    private final IdentityHashMap<long[], Moving> moving = new IdentityHashMap<>();
    private final ArrayDeque<Moving> retiring = new ArrayDeque<>();
    private long pipelineLayout, module, pipeline, scratchBuf, scratchAlloc, scratchAddr, frame;
    private boolean membership, moved;
    private int count;
    private long triangles, bytes;

    /** The moving structure's address for this content, or 0 to use the still one. */
    long addressFor(long[] geom) {
        Moving m = moving.get(geom);
        return m != null && m.built ? m.address : 0;
    }

    /** True once when the set of moving structures changed (the top level's instance list must be rewritten). */
    boolean consumeMembership() {
        boolean d = membership;
        membership = false;
        return d;
    }

    /** True when this frame's builds changed geometry under the top level (it must be refitted). */
    boolean moved() { return moved; }

    /** For the bench: moving structures, their triangles, their memory. */
    Map<String, Object> report() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("distance", SwayClock.radius);
        m.put("structures", count);
        m.put("triangles", triangles);
        m.put("MB", mb(bytes));
        return m;
    }

    void record(VkCommandBuffer cb, Iterable<Source> sources, double camX, double camY, double camZ, long indexAddress, int indexType) {
        frame++;
        moved = false;
        while (!retiring.isEmpty() && retiring.peek().retireAt <= frame) destroy(retiring.poll());
        float radius = SwayClock.radius;
        if (radius > 0) {
            for (Source s : sources) {
                double dx = out(camX, s.minX, s.maxX), dy = out(camY, s.minY, s.maxY), dz = out(camZ, s.minZ, s.maxZ);
                if (dx * dx + dy * dy + dz * dz >= (double) radius * radius) continue;
                Moving m = moving.get(s.geom);
                if (m == null) moving.put(s.geom, m = create(s, indexAddress, indexType));
                m.seen = frame;
            }
        }
        for (var it = moving.values().iterator(); it.hasNext(); ) {
            Moving m = it.next();
            if (m.seen == frame) continue;
            if (m.built) membership = true;
            m.retireAt = frame + 2L * frames + 2;
            retiring.add(m);
            it.remove();
        }
        count = 0;
        triangles = bytes = 0;
        if (moving.isEmpty()) return;
        if (pipeline == 0) init();

        // vertex buffers are looked up by area every frame: an area's buffer is replaced when it grows
        Map<Integer, Long> areas = new HashMap<>();
        List<Moving> todo = new ArrayList<>();
        List<Long> offsets = new ArrayList<>();
        long scratchUsed = 0;
        for (Moving m : moving.values()) {
            boolean ok = true;
            for (Range r : m.ranges) ok &= areas.computeIfAbsent(r.area, a -> {
                long h = AreaAddresses.handle(a);
                return h == 0 ? 0L : bufferAddress(dev, h);
            }) != 0;
            if (!ok) continue;
            long need = m.built ? m.updateScratch : m.buildScratch;
            if (scratchUsed + need > SCRATCH) continue;   // the rest next frame; until built the still structure is traced
            todo.add(m);
            offsets.add(scratchUsed);
            scratchUsed += need;
        }
        if (todo.isEmpty()) return;

        // the previous frame's builds read the moved vertices, its rays the structures: finish those first
        barrier(cb, VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR | VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT
                        | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,
                VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_ACCELERATION_STRUCTURE_READ_BIT_KHR | VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR);
        vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
        ByteBuffer push = MemoryUtil.memAlloc(PUSH);
        for (int i = 0; i < SwayWind.VALUES; i++) push.putFloat(48 + 4 * i, SwayClock.now[i]);
        for (Moving m : todo) {
            long dst = m.vaddr;
            for (Range r : m.ranges) {
                long src = areas.get(r.area) + r.first * (long) AccelScheduler.VERTEX_STRIDE;
                int sx = m.ox + r.dx, sy = m.oy + r.dy, sz = m.oz + r.dz;
                push.putLong(0, src).putLong(8, dst)
                        .putFloat(16, SwayClock.wrap(sx)).putFloat(20, SwayClock.wrap(sy)).putFloat(24, SwayClock.wrap(sz)).putInt(28, r.count)
                        .putFloat(32, (float) (sx - camX)).putFloat(36, (float) (sy - camY)).putFloat(40, (float) (sz - camZ)).putFloat(44, radius);
                vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, push);
                vkCmdDispatch(cb, (r.count + 63) / 64, 1, 1);
                dst += r.count * 8L;
            }
        }
        MemoryUtil.memFree(push);
        barrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR, VK_ACCESS_SHADER_READ_BIT);

        var infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(todo.size());
        PointerBuffer ranges = MemoryUtil.memAllocPointer(todo.size());
        var geometries = new ArrayList<VkAccelerationStructureGeometryKHR.Buffer>();
        var rangeInfos = new ArrayList<VkAccelerationStructureBuildRangeInfoKHR.Buffer>();
        for (int i = 0; i < todo.size(); i++) {
            Moving m = todo.get(i);
            var geoms = geometry(m, indexAddress, indexType);
            geometries.add(geoms);
            var rinfo = VkAccelerationStructureBuildRangeInfoKHR.calloc(m.ranges.length);
            for (int g = 0; g < m.ranges.length; g++) rinfo.get(g).primitiveCount(m.ranges[g].count / 2);
            rangeInfos.add(rinfo);
            infos.get(i).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR).flags(FLAGS)
                    .mode(m.built ? VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR : VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
                    .srcAccelerationStructure(m.built ? m.as : VK_NULL_HANDLE).dstAccelerationStructure(m.as)
                    .geometryCount(geoms.remaining()).pGeometries(geoms);
            infos.get(i).scratchData().deviceAddress(scratchAddr + offsets.get(i));
            ranges.put(i, rinfo.address());
            if (!m.built) membership = true;
            m.built = true;
        }
        vkCmdBuildAccelerationStructuresKHR(cb, infos, ranges);
        buildBarrier(cb);
        infos.free();
        MemoryUtil.memFree(ranges);
        geometries.forEach(VkAccelerationStructureGeometryKHR.Buffer::free);
        rangeInfos.forEach(VkAccelerationStructureBuildRangeInfoKHR.Buffer::free);
        moved = true;
        for (Moving m : moving.values()) {
            if (!m.built) continue;
            count++;
            bytes += m.bytes;
            for (Range r : m.ranges) triangles += r.count / 2;
        }
    }

    /** How far the camera is outside [min, max] on one axis. */
    static double out(double c, int min, int max) { return c < min ? min - c : c > max ? c - max : 0; }

    private static void barrier(VkCommandBuffer cb, int srcStage, int srcAccess, int dstStage, int dstAccess) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var b = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(srcAccess).dstAccessMask(dstAccess);
            vkCmdPipelineBarrier(cb, srcStage, dstStage, 0, b, null, null);
        }
    }

    private VkAccelerationStructureGeometryKHR.Buffer geometry(Moving m, long indexAddress, int indexType) {
        var geoms = VkAccelerationStructureGeometryKHR.calloc(m.ranges.length);
        long at = m.vaddr;
        for (int g = 0; g < m.ranges.length; g++) {
            Range r = m.ranges[g];
            var geo = geoms.get(g).sType$Default().geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR).flags(r.opaque ? VK_GEOMETRY_OPAQUE_BIT_KHR
                                    : org.lwjgl.vulkan.KHRAccelerationStructure.VK_GEOMETRY_NO_DUPLICATE_ANY_HIT_INVOCATION_BIT_KHR);
            var t = geo.geometry().triangles().sType$Default().vertexFormat(VK_FORMAT_R16G16B16A16_SNORM).vertexStride(8)
                    .maxVertex(r.count - 1).indexType(indexType);
            t.vertexData().deviceAddress(at);
            t.indexData().deviceAddress(indexAddress);
            t.transformData().deviceAddress(m.taddr + g * 48L);
            at += r.count * 8L;
        }
        return geoms;
    }

    private Moving create(Source s, long indexAddress, int indexType) {
        Moving m = new Moving();
        m.ranges = s.ranges;
        m.ox = s.ox;
        m.oy = s.oy;
        m.oz = s.oz;
        long verts = 0;
        for (Range r : m.ranges) verts += r.count;
        int input = VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
        long[] v = createBuffer(allocator, verts * 8, input | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, false);
        m.vbuf = v[0];
        m.valloc = v[1];
        m.vaddr = bufferAddress(dev, m.vbuf);
        long[] t = createBuffer(allocator, m.ranges.length * 48L, input, true);
        m.tbuf = t[0];
        m.talloc = t[1];
        m.taddr = bufferAddress(dev, m.tbuf);
        for (int g = 0; g < m.ranges.length; g++) {
            float[] x = ChunkAccelMath.vertexTransform();
            x[3] += m.ranges[g].dx;
            x[7] += m.ranges[g].dy;
            x[11] += m.ranges[g].dz;
            for (int j = 0; j < 12; j++) MemoryUtil.memPutFloat(t[2] + g * 48L + j * 4L, x[j]);
        }
        Vma.vmaFlushAllocation(allocator, m.talloc, 0, VK_WHOLE_SIZE);
        var geoms = geometry(m, indexAddress, indexType);
        var counts = MemoryUtil.memAllocInt(m.ranges.length);
        for (int g = 0; g < m.ranges.length; g++) counts.put(g, m.ranges[g].count / 2);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(stack).sType$Default()
                    .type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR).flags(FLAGS)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(m.ranges.length).pGeometries(geoms);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info, counts, sizes);
            long size = align(sizes.accelerationStructureSize(), 256);
            m.buildScratch = align(sizes.buildScratchSize(), 256);
            m.updateScratch = align(Math.max(256, sizes.updateScratchSize()), 256);
            long[] a = createBuffer(allocator, size, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            m.abuf = a[0];
            m.aalloc = a[1];
            m.as = createStructure(dev, m.abuf, size, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
            m.address = structureAddress(dev, m.as);
            m.bytes = size + verts * 8;
        }
        MemoryUtil.memFree(counts);
        geoms.free();
        return m;
    }

    private void init() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            var range = VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(PUSH);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pPushConstantRanges(range), null, p), "sway layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("sway.comp", ShaderSource.load("sway.comp"), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "sway module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "sway pipeline");
            pipeline = p.get(0);
        }
        long[] s = createBuffer(allocator, SCRATCH + 256, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
        scratchBuf = s[0];
        scratchAlloc = s[1];
        scratchAddr = align(bufferAddress(dev, scratchBuf), 256);
    }

    private void destroy(Moving m) {
        vkDestroyAccelerationStructureKHR(dev, m.as, null);
        Vma.vmaDestroyBuffer(allocator, m.abuf, m.aalloc);
        Vma.vmaDestroyBuffer(allocator, m.vbuf, m.valloc);
        Vma.vmaDestroyBuffer(allocator, m.tbuf, m.talloc);
    }

    /** Call with the device idle. */
    @Override
    public void close() {
        moving.values().forEach(this::destroy);
        moving.clear();
        while (!retiring.isEmpty()) destroy(retiring.poll());
        if (pipeline == 0) return;
        Vma.vmaDestroyBuffer(allocator, scratchBuf, scratchAlloc);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        pipeline = 0;
    }
}
