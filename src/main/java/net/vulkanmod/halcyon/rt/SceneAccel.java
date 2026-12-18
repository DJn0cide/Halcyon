package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * The scene's entry point (docs/plans/M2/design.md): sources register, rebuild() gathers their instances into one
 * world-space TLAS rebased on a 1,024-block grid around the camera. Shaders get the rebase origin and subtract it from
 * the camera. Nothing here knows chunks from entities from far tiles.
 */
public final class SceneAccel implements AutoCloseable {
    public static final int MASK_SOLID = 1, MASK_WATER = 2, MASK_FAR = 4;
    public static final long REBASE_GRID = 1024;

    private final List<AccelSource> sources = new ArrayList<>();
    private Tlas tlas;
    private double lastRebuildMs;
    private long rebaseX, rebaseY, rebaseZ;
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    public void add(AccelSource source) { sources.add(source); }

    public void remove(AccelSource source) {
        sources.remove(source);
        dirty = true;
    }

    /** Rebuilds the top level for a camera at the given world position (rebases when the camera crossed a grid line). */
    public Tlas rebuild(double camX, double camY, double camZ) {
        return rebuildAt(Math.floorDiv((long) Math.floor(camX), REBASE_GRID) * REBASE_GRID,
                Math.floorDiv((long) Math.floor(camY), REBASE_GRID) * REBASE_GRID,
                Math.floorDiv((long) Math.floor(camZ), REBASE_GRID) * REBASE_GRID);
    }

    /** Rebuilds with an explicit rebase origin (used by tests to force a rebase without moving the camera). */
    public Tlas rebuildAt(long rx, long ry, long rz) {
        long t0 = System.nanoTime();
        rebaseX = rx;
        rebaseY = ry;
        rebaseZ = rz;
        List<AccelInstance> all = new ArrayList<>();
        counts.clear();
        for (AccelSource s : sources) {
            int before = all.size();
            s.collect(all, rebaseX, rebaseY, rebaseZ);
            counts.put(s.name(), all.size() - before);
        }
        Tlas old = tlas;
        tlas = Tlas.build(all);
        if (old != null) old.close();
        lastRebuildMs = (System.nanoTime() - t0) * 1e-6;
        return tlas;
    }

    /** Wall time of the last rebuild: collecting instances, writing them, building and waiting (synchronous). */
    public double lastRebuildMs() { return lastRebuildMs; }

    // ---- frame loop: one top level per frame slot, rebuilt inside the frame's command buffer when something changed

    /** One top level and its buffers; the instance buffer and scratch are the slot's, so frames never share them. */
    private static final class Slot {
        long as, asBuf, asAlloc, instBuf, instAlloc, instPtr, scratchBuf, scratchAlloc, scratchAddr, instAddr;
        int capacity;
        long asBytes, scratchBytes;
    }

    private Slot[] ring;
    private Slot live;
    private int liveCount;
    private boolean dirty = true, forced;
    private long forcedX, forcedY, forcedZ;
    public long tlasBuilds, rebases;
    public double recordMsSum, recordMsMax;

    /** Makes the next frame rebuild the top level (a source changed in a way it cannot report). */
    public void invalidate() { dirty = true; }

    /** Test hook: use this rebase origin instead of the camera's grid cell until cleared. */
    public void forceRebase(long rx, long ry, long rz) {
        forced = true;
        forcedX = rx;
        forcedY = ry;
        forcedZ = rz;
        dirty = true;
    }

    public void clearForcedRebase() {
        forced = false;
        dirty = true;
    }

    /** The top level to trace against: the frame loop's when it is running, else the one-shot build. */
    public long traceHandle() { return live != null ? live.as : tlas.handle(); }

    public boolean liveReady() { return live != null; }
    public long liveHandle() { return live == null ? 0 : live.as; }
    public int liveCount() { return liveCount; }
    public long liveBytes() { return live == null ? 0 : live.asBytes; }

    public long ringBytes() {
        long b = 0;
        if (ring != null) for (Slot s : ring) if (s != null && s.as != 0) b += s.asBytes + s.capacity * 64L + s.scratchBytes;
        return b;
    }

    public void resetFrameStats() {
        tlasBuilds = rebases = 0;
        recordMsSum = recordMsMax = 0;
    }

    /** Records the top level build for this slot if anything changed. Outside any render pass, after the BLAS work. */
    public void record(VkCommandBuffer cb, int slot, double camX, double camY, double camZ) {
        long nx = forced ? forcedX : Math.floorDiv((long) Math.floor(camX), REBASE_GRID) * REBASE_GRID;
        long ny = forced ? forcedY : Math.floorDiv((long) Math.floor(camY), REBASE_GRID) * REBASE_GRID;
        long nz = forced ? forcedZ : Math.floorDiv((long) Math.floor(camZ), REBASE_GRID) * REBASE_GRID;
        boolean rebased = nx != rebaseX || ny != rebaseY || nz != rebaseZ;
        boolean any = false;
        for (AccelSource s : sources) any |= s.consumeDirty();
        if (!dirty && !rebased && !any && live != null) return;
        long t0 = System.nanoTime();
        if (rebased && live != null) rebases++;
        rebaseX = nx;
        rebaseY = ny;
        rebaseZ = nz;
        List<AccelInstance> all = new ArrayList<>();
        counts.clear();
        for (AccelSource s : sources) {
            int before = all.size();
            s.collect(all, rebaseX, rebaseY, rebaseZ);
            counts.put(s.name(), all.size() - before);
        }
        int frames = Math.max(1, Renderer.getFramesNum());
        if (ring == null || ring.length != frames) ring = new Slot[frames];
        Slot sl = ring[slot];
        if (sl == null) ring[slot] = sl = new Slot();
        ensure(sl, all.size());
        for (int i = 0; i < all.size(); i++) {
            AccelInstance in = all.get(i);
            long p = sl.instPtr + i * 64L;
            for (int k = 0; k < 12; k++) MemoryUtil.memPutFloat(p + k * 4L, in.transform()[k]);
            MemoryUtil.memPutInt(p + 48, (in.customIndex() & 0xFFFFFF) | (in.mask() & 0xFF) << 24);
            MemoryUtil.memPutInt(p + 52, VK_GEOMETRY_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT_KHR << 24);
            MemoryUtil.memPutLong(p + 56, in.blas());
        }
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), sl.instAlloc, 0, VK_WHOLE_SIZE);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_INSTANCES_KHR).flags(VK_GEOMETRY_OPAQUE_BIT_KHR);
            geometry.get(0).geometry().instances().sType$Default().arrayOfPointers(false).data().deviceAddress(sl.instAddr);
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack);
            info.get(0).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR)
                    .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geometry)
                    .dstAccelerationStructure(sl.as);
            info.get(0).scratchData().deviceAddress(sl.scratchAddr);
            var range = VkAccelerationStructureBuildRangeInfoKHR.calloc(1, stack).primitiveCount(all.size());
            vkCmdBuildAccelerationStructuresKHR(cb, info, stack.pointers(range.address()));
        }
        traceBarrier(cb);
        live = sl;
        liveCount = all.size();
        dirty = false;
        tlasBuilds++;
        double ms = (System.nanoTime() - t0) * 1e-6;
        recordMsSum += ms;
        recordMsMax = Math.max(recordMsMax, ms);
    }

    private void ensure(Slot sl, int count) {
        if (sl.as != 0 && sl.capacity >= count) return;
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        if (sl.as != 0) free(sl);
        int cap = 4096;
        while (cap < count * 5L / 4) cap <<= 1;
        sl.capacity = cap;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long[] ib = createBuffer(allocator, cap * 64L, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            sl.instBuf = ib[0];
            sl.instAlloc = ib[1];
            sl.instPtr = ib[2];
            sl.instAddr = bufferAddress(dev, sl.instBuf);
            var geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_INSTANCES_KHR).flags(VK_GEOMETRY_OPAQUE_BIT_KHR);
            geometry.get(0).geometry().instances().sType$Default().arrayOfPointers(false).data().deviceAddress(sl.instAddr);
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(stack).sType$Default()
                    .type(VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR)
                    .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geometry);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info,
                    stack.ints(cap), sizes);
            sl.asBytes = align(sizes.accelerationStructureSize(), 256);
            sl.scratchBytes = align(sizes.buildScratchSize(), 256) + 4096;
            long[] tb = createBuffer(allocator, sl.asBytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            sl.asBuf = tb[0];
            sl.asAlloc = tb[1];
            sl.as = createStructure(dev, sl.asBuf, sl.asBytes, VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR);
            long[] sb = createBuffer(allocator, sl.scratchBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            sl.scratchBuf = sb[0];
            sl.scratchAlloc = sb[1];
            sl.scratchAddr = align(bufferAddress(dev, sl.scratchBuf), 256);
        }
    }

    private static void free(Slot sl) {
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        vkDestroyAccelerationStructureKHR(dev, sl.as, null);
        Vma.vmaDestroyBuffer(allocator, sl.asBuf, sl.asAlloc);
        Vma.vmaDestroyBuffer(allocator, sl.instBuf, sl.instAlloc);
        Vma.vmaDestroyBuffer(allocator, sl.scratchBuf, sl.scratchAlloc);
        sl.as = 0;
    }

    public Tlas tlas() { return tlas; }
    public long rebaseX() { return rebaseX; }
    public long rebaseY() { return rebaseY; }
    public long rebaseZ() { return rebaseZ; }
    public Map<String, Integer> instanceCounts() { return counts; }

    @Override
    public void close() {
        if (tlas != null) tlas.close();
        tlas = null;
        if (ring != null) {
            vkDeviceWaitIdle(Vulkan.getVkDevice());
            for (Slot s : ring) if (s != null && s.as != 0) free(s);
            ring = null;
            live = null;
        }
    }
}
