package net.vulkanmod.halcyon.bench;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.rt.ChunkAccelMath;
import net.vulkanmod.halcyon.rt.RtSupport;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.memory.buffer.IndexBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.*;

import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceMemoryProperties2;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK12.*;

/**
 * G0 spike (docs/plans/M2, 2.4): build and compact a bottom-level structure for every meshed section, straight from the
 * chunk buffers, and measure memory by census group. One-shot at the end of warm-up with -Dhalcyon.rt.accelSpike=true,
 * synchronous and not part of the frame loop, so its times say nothing about the future per-frame cost. Nothing here
 * is kept: every structure is freed before recording starts.
 *
 * <p>Two structures per section: solid + cutout + tripwire (solid geometry flagged opaque) and water + glass.
 * Vertices are read as R16G16B16A16_SNORM, stride 20, with a geometry transform (ChunkAccelMath); indices are the
 * shared quad index buffer. Memory is reported as steady (compacted structures, top level, instances), in flight
 * (scratch and uncompacted structures of the batch being built) and peak (the high-water mark of both).
 */
final class AccelSpike {
    private static final long SCRATCH_CAP = 64L << 20;
    private static final int MAX_BATCH = 512;
    private static final int VERTEX_STRIDE = 20;
    private static final long REBASE = 1024;

    /** One (layer, facing) vertex range of a section; dx/dy/dz place its section relative to the structure origin. */
    private static final class Range {
        final TerrainRenderType layer;
        final long buffer;
        final int first, count;
        int dx, dy, dz, idx;

        Range(TerrainRenderType layer, long buffer, int first, int count) {
            this.layer = layer;
            this.buffer = buffer;
            this.first = first;
            this.count = count;
        }

        TerrainRenderType layer() { return layer; }
        long buffer() { return buffer; }
        int first() { return first; }
        int count() { return count; }
    }

    private static final class Item {
        final List<RenderSection> sections = new ArrayList<>();
        int ox, oy, oz; // structure origin (block coordinates)
        String group = "other";
        boolean water;
        final List<Range> ranges = new ArrayList<>();
        long triangles, vertexBytes;
        long as, buffer, allocation, size, scratch, compactedSize;
        long compactedAs, compactedBuffer, compactedAllocation, compactedBytes;
        long address;
    }

    private static final class Group {
        long sections, blas, geometries, triangles, vertexBytes, uncompacted, compacted;
        final Set<RenderSection> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static long steady, inFlight, peak;

    private static void flight(long delta) {
        inFlight += delta;
        peak = Math.max(peak, steady + inFlight);
    }

    static Map<String, Object> run() {
        if (!Boolean.getBoolean("halcyon.rt.accelSpike")) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        if (!RtSupport.enabled()) {
            out.put("skipped", "no ray tracing support");
            return out;
        }
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        steady = inFlight = peak = 0;

        SectionCensus.run();
        vkDeviceWaitIdle(dev);
        long driverBefore = driverBytes();
        long t0 = System.nanoTime();

        // 1. Gather
        IndexBuffer indexBuffer = Renderer.getDrawer().getQuadsIndexBuffer().getIndexBuffer();
        List<Item> items = new ArrayList<>();
        long[] skipped = new long[1];
        Map<Long, Long> addressOf = new HashMap<>();
        for (RenderSection section : WorldRenderer.getInstance().getSectionGrid().sections) {
            if (!section.isCompiled() || section.isCompletelyEmpty()) continue;
            Item solid = new Item(), water = new Item();
            solid.sections.add(section);
            water.sections.add(section);
            solid.ox = water.ox = section.xOffset();
            solid.oy = water.oy = section.yOffset();
            solid.oz = water.oz = section.zOffset();
            water.water = true;
            String group = SectionCensus.GROUPS.getOrDefault(section, "other");
            solid.group = water.group = group;
            section.getChunkArea().getDrawBuffers().forEachRange(section, (layer, vb, first, count) -> {
                if (count % 4 != 0 || count == 0
                        || (indexBuffer.indexType == IndexBuffer.IndexType.UINT16 && count > 65536)) {
                    skipped[0]++;
                    return;
                }
                Item item = layer == TerrainRenderType.TRANSLUCENT ? water : solid;
                item.ranges.add(new Range(layer, vb, first, count));
                item.triangles += count / 2;
                item.vertexBytes += (long) count * VERTEX_STRIDE;
            });
            if (!solid.ranges.isEmpty()) items.add(solid);
            if (!water.ranges.isEmpty()) items.add(water);
        }
        int small = Integer.getInteger("halcyon.rt.accelMerge", 3000);
        out.put("mergeSmallTriangles", small);
        out.put("itemsBeforeMerge", items.size());
        if (small > 0) items = merge(items, small);
        out.put("itemsGathered", items.size());
        int totalRanges = 0;
        for (Item item : items) for (Range r : item.ranges) r.idx = totalRanges++;

        // 2. Build, query, compact, in batches limited by the scratch cap
        long indexAddress, transformAddress, scratchAddress;
        long transformBuffer, transformAllocation, scratchBuffer, scratchAllocation, queryPool;
        int scratchAlign;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var asProps = VkPhysicalDeviceAccelerationStructurePropertiesKHR.calloc(stack).sType$Default();
            var props2 = VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(asProps.address());
            vkGetPhysicalDeviceProperties2(DeviceManager.physicalDevice, props2);
            scratchAlign = Math.max(1, asProps.minAccelerationStructureScratchOffsetAlignment());
            out.put("scratchAlignment", scratchAlign);

            indexAddress = bufferAddress(dev, indexBuffer.getId());

            long[] t = createBuffer(allocator, Math.max(64L, totalRanges * 48L),
                    VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            transformBuffer = t[0];
            transformAllocation = t[1];
            transformAddress = bufferAddress(dev, transformBuffer);
            for (Item item : items) {
                for (Range r : item.ranges) {
                    float[] m = ChunkAccelMath.vertexTransform();
                    m[3] += r.dx;
                    m[7] += r.dy;
                    m[11] += r.dz;
                    for (int i = 0; i < 12; i++) MemoryUtil.memPutFloat(t[2] + r.idx * 48L + i * 4L, m[i]);
                }
            }

            long[] s = createBuffer(allocator, SCRATCH_CAP + 4096, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            scratchBuffer = s[0];
            scratchAllocation = s[1];
            scratchAddress = align(bufferAddress(dev, scratchBuffer), Math.max(scratchAlign, 256));
            flight(SCRATCH_CAP);

            var qpInfo = VkQueryPoolCreateInfo.calloc(stack).sType$Default()
                    .queryType(VK_QUERY_TYPE_ACCELERATION_STRUCTURE_COMPACTED_SIZE_KHR).queryCount(MAX_BATCH);
            LongBuffer pQp = stack.mallocLong(1);
            check(vkCreateQueryPool(dev, qpInfo, null, pQp), "query pool");
            queryPool = pQp.get(0);
        }

        long cpuNanos = 0, waitNanos = 0, copyWaitNanos = 0, blasCount = 0;
        int batches = 0;
        int next = 0;
        while (next < items.size()) {
            long c0 = System.nanoTime();
            List<Item> batch = new ArrayList<>();
            List<VkAccelerationStructureGeometryKHR.Buffer> geometries = new ArrayList<>();
            List<VkAccelerationStructureBuildRangeInfoKHR.Buffer> rangeInfos = new ArrayList<>();
            VkAccelerationStructureBuildGeometryInfoKHR.Buffer infos = null;
            PointerBuffer ranges = null;
            long scratchUsed = 0;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                while (next < items.size() && batch.size() < MAX_BATCH) {
                    Item item = items.get(next);
                    var geoms = geometriesFor(item, addressOf, dev, indexBuffer, indexAddress, transformAddress);
                    long need;
                    try (MemoryStack inner = stack.push()) {
                    var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(inner).sType$Default()
                            .type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                            .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
                                    | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_COMPACTION_BIT_KHR)
                            .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
                            .geometryCount(geoms.remaining()).pGeometries(geoms);
                    IntBuffer counts = inner.mallocInt(geoms.remaining());
                    for (int i = 0; i < geoms.remaining(); i++) counts.put(i, item.ranges.get(i).count() / 2);
                    var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(inner).sType$Default();
                    vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info,
                            counts, sizes);
                    need = align(sizes.buildScratchSize(), scratchAlign);
                    item.size = align(sizes.accelerationStructureSize(), 256);
                    }
                    if (need > SCRATCH_CAP) {
                        geoms.free();
                        next++;
                        skipped[0]++;
                        continue;
                    }
                    if (!batch.isEmpty() && scratchUsed + need > SCRATCH_CAP) {
                        geoms.free();
                        break;
                    }
                    item.scratch = scratchUsed;
                    scratchUsed += need;
                    geometries.add(geoms);
                    batch.add(item);
                    next++;
                }
                if (batch.isEmpty()) continue;

                for (Item item : batch) {
                    long[] b = createBuffer(allocator, item.size, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                            | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
                    item.buffer = b[0];
                    item.allocation = b[1];
                    item.as = createStructure(dev, item.buffer, item.size, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
                    flight(item.size);
                }

                infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(batch.size());
                ranges = MemoryUtil.memAllocPointer(batch.size());
                for (int i = 0; i < batch.size(); i++) {
                    Item item = batch.get(i);
                    var geoms = geometries.get(i);
                    var rinfo = VkAccelerationStructureBuildRangeInfoKHR.calloc(geoms.remaining());
                    for (int g = 0; g < geoms.remaining(); g++)
                        rinfo.get(g).primitiveCount(item.ranges.get(g).count() / 2);
                    rangeInfos.add(rinfo);
                    infos.get(i).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                            .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
                                    | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_COMPACTION_BIT_KHR)
                            .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
                            .dstAccelerationStructure(item.as).geometryCount(geoms.remaining()).pGeometries(geoms);
                    infos.get(i).scratchData().deviceAddress(scratchAddress + item.scratch);
                    ranges.put(i, rinfo.address());
                }

                var cb = DeviceManager.getGraphicsQueue().beginCommands();
                vkCmdResetQueryPool(cb.handle, queryPool, 0, MAX_BATCH);
                vkCmdBuildAccelerationStructuresKHR(cb.handle, infos, ranges);
                buildBarrier(cb.handle);
                LongBuffer handles = stack.mallocLong(batch.size());
                for (int i = 0; i < batch.size(); i++) handles.put(i, batch.get(i).as);
                vkCmdWriteAccelerationStructuresPropertiesKHR(cb.handle, handles,
                        VK_QUERY_TYPE_ACCELERATION_STRUCTURE_COMPACTED_SIZE_KHR, queryPool, 0);
                cpuNanos += System.nanoTime() - c0;
                long w0 = System.nanoTime();
                DeviceManager.getGraphicsQueue().submitCommands(cb);
                DeviceManager.getGraphicsQueue().waitIdle();
                waitNanos += System.nanoTime() - w0;
                blasCount += batch.size();

                LongBuffer sizes = stack.mallocLong(batch.size());
                check(vkGetQueryPoolResults(dev, queryPool, 0, batch.size(), sizes, 8,
                        VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT), "query results");

                for (int i = 0; i < batch.size(); i++) {
                    Item item = batch.get(i);
                    item.compactedSize = sizes.get(i);
                    item.compactedBytes = align(Math.max(256, item.compactedSize), 256);
                    long[] b = createBuffer(allocator, item.compactedBytes,
                            VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
                    item.compactedBuffer = b[0];
                    item.compactedAllocation = b[1];
                    item.compactedAs = createStructure(dev, item.compactedBuffer, item.compactedBytes,
                            VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
                    flight(item.compactedBytes);
                }
                long c1 = System.nanoTime();
                var cb2 = DeviceManager.getGraphicsQueue().beginCommands();
                for (Item item : batch) {
                    try (MemoryStack inner = stack.push()) {
                        var copy = VkCopyAccelerationStructureInfoKHR.calloc(inner).sType$Default().src(item.as)
                                .dst(item.compactedAs).mode(VK_COPY_ACCELERATION_STRUCTURE_MODE_COMPACT_KHR);
                        vkCmdCopyAccelerationStructureKHR(cb2.handle, copy);
                    }
                }
                buildBarrier(cb2.handle);
                cpuNanos += System.nanoTime() - c1;
                long w1 = System.nanoTime();
                DeviceManager.getGraphicsQueue().submitCommands(cb2);
                DeviceManager.getGraphicsQueue().waitIdle();
                copyWaitNanos += System.nanoTime() - w1;

                for (Item item : batch) {
                    vkDestroyAccelerationStructureKHR(dev, item.as, null);
                    Vma.vmaDestroyBuffer(allocator, item.buffer, item.allocation);
                    flight(-item.size);
                    flight(-item.compactedBytes);
                    steady += item.compactedBytes;
                    item.address = structureAddress(dev, item.compactedAs);
                }
                batches++;
                peak = Math.max(peak, steady + inFlight);
            } finally {
                if (infos != null) infos.free();
                if (ranges != null) MemoryUtil.memFree(ranges);
                geometries.forEach(VkAccelerationStructureGeometryKHR.Buffer::free);
                rangeInfos.forEach(VkAccelerationStructureBuildRangeInfoKHR.Buffer::free);
            }
        }
        out.put("rangesSkipped", skipped[0]);

        // 3. Top level: one instance per structure, world space, rebased on a 1,024-block grid
        Map<String, Object> tlas = new LinkedHashMap<>();
        long tlasAs, tlasBuffer, tlasAllocation, instBuffer, instAllocation, tlasScratchBuffer, tlasScratchAllocation;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            List<Item> built = items.stream().filter(i -> i.compactedAs != 0).toList();
            int n = built.size();
            var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
            long ox = Math.floorDiv(cam.getX(), REBASE) * REBASE, oy = Math.floorDiv(cam.getY(), REBASE) * REBASE,
                    oz = Math.floorDiv(cam.getZ(), REBASE) * REBASE;
            long instanceBytes = Math.max(64L, n * 64L);
            long[] ib = createBuffer(allocator, instanceBytes,
                    VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                            | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            instBuffer = ib[0];
            instAllocation = ib[1];
            for (int i = 0; i < n; i++) {
                Item item = built.get(i);
                long p = ib[2] + i * 64L;
                float[] mtx = {1, 0, 0, item.ox - ox, 0, 1, 0, item.oy - oy, 0, 0, 1, item.oz - oz};
                for (int k = 0; k < 12; k++) MemoryUtil.memPutFloat(p + k * 4L, mtx[k]);
                MemoryUtil.memPutInt(p + 48, (i & 0xFFFFFF) | (item.water ? 2 : 1) << 24);
                MemoryUtil.memPutInt(p + 52, VK_GEOMETRY_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT_KHR << 24);
                MemoryUtil.memPutLong(p + 56, item.address);
            }
            var geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_INSTANCES_KHR).flags(VK_GEOMETRY_OPAQUE_BIT_KHR);
            geometry.get(0).geometry().instances().sType$Default().arrayOfPointers(false)
                    .data().deviceAddress(bufferAddress(dev, instBuffer));
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack);
            info.get(0).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR)
                    .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geometry);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info.get(0),
                    stack.ints(n), sizes);
            long tlasBytes = align(sizes.accelerationStructureSize(), 256);
            long tlasScratch = align(sizes.buildScratchSize(), 256) + 4096;
            long[] tb = createBuffer(allocator, tlasBytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            tlasBuffer = tb[0];
            tlasAllocation = tb[1];
            tlasAs = createStructure(dev, tlasBuffer, tlasBytes, VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR);
            long[] sb = createBuffer(allocator, tlasScratch, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            tlasScratchBuffer = sb[0];
            tlasScratchAllocation = sb[1];
            flight(tlasScratch);
            info.get(0).dstAccelerationStructure(tlasAs);
            info.get(0).scratchData().deviceAddress(align(bufferAddress(dev, tlasScratchBuffer), Math.max(scratchAlign, 256)));
            var range = VkAccelerationStructureBuildRangeInfoKHR.calloc(1, stack).primitiveCount(n);
            var cb = DeviceManager.getGraphicsQueue().beginCommands();
            long b0 = System.nanoTime();
            vkCmdBuildAccelerationStructuresKHR(cb.handle, info, stack.pointers(range.address()));
            buildBarrier(cb.handle);
            DeviceManager.getGraphicsQueue().submitCommands(cb);
            DeviceManager.getGraphicsQueue().waitIdle();
            tlas.put("instances", n);
            tlas.put("buildWaitMs", Math.round((System.nanoTime() - b0) * 1e-4) / 100.0);
            tlas.put("asMB", mb(tlasBytes));
            tlas.put("instanceBufferMB", mb(instanceBytes));
            tlas.put("scratchMB", mb(tlasScratch));
            steady += tlasBytes + instanceBytes;
            flight(-tlasScratch);
        }
        long driverAfter = driverBytes();

        // 4. Report
        Map<String, Group> groups = new TreeMap<>();
        for (Item item : items) {
            if (item.compactedAs == 0) continue;
            Group g = groups.computeIfAbsent(item.group + (item.water ? " water" : " solid"), k -> new Group());
            for (RenderSection s : item.sections) if (g.seen.add(s)) g.sections++;
            g.blas++;
            g.geometries += item.ranges.size();
            g.triangles += item.triangles;
            g.vertexBytes += item.vertexBytes;
            g.uncompacted += item.size;
            g.compacted += item.compactedBytes;
        }
        Map<String, Object> perGroup = new LinkedHashMap<>();
        Group all = new Group();
        groups.forEach((name, g) -> {
            perGroup.put(name, describe(g));
            add(all, g);
        });
        Map<String, Object> perCensus = new LinkedHashMap<>();
        for (String c : new String[]{"surface", "cave", "sealed", "other"}) {
            Group g = new Group();
            groups.forEach((name, x) -> {
                if (name.startsWith(c + " ")) add(g, x);
            });
            if (g.blas > 0) perCensus.put(c, describe(g));
        }
        out.put("perCensusGroup", perCensus);
        out.put("perGroupAndLayer", perGroup);
        out.put("total", describe(all));
        out.put("tlas", tlas);
        Map<String, Object> memory = new LinkedHashMap<>();
        memory.put("steadyMB", mb(steady));
        memory.put("steadyBlasMB", mb(all.compacted));
        memory.put("uncompactedWouldBeMB", mb(all.uncompacted));
        memory.put("compactionRatio", all.uncompacted == 0 ? 0 : Math.round(100.0 * all.compacted / all.uncompacted) / 100.0);
        memory.put("scratchCapMB", mb(SCRATCH_CAP));
        memory.put("peakMB", mb(peak));
        memory.put("peakInFlightMB", mb(peak - steady));
        memory.put("driverBeforeMB", driverBefore >> 20);
        memory.put("driverAfterMB", driverAfter >> 20);
        memory.put("driverDeltaMB", (driverAfter - driverBefore) >> 20);
        out.put("memory", memory);
        Map<String, Object> time = new LinkedHashMap<>();
        time.put("batches", batches);
        time.put("recordCpuMs", Math.round(cpuNanos * 1e-4) / 100.0);
        time.put("recordCpuUsPerBlas", blasCount == 0 ? 0 : Math.round(cpuNanos * 1e-3 / blasCount * 10) / 10.0);
        time.put("buildAndQueryWaitMs", Math.round(waitNanos * 1e-4) / 100.0);
        time.put("compactCopyWaitMs", Math.round(copyWaitNanos * 1e-4) / 100.0);
        time.put("totalWallMs", Math.round((System.nanoTime() - t0) * 1e-4) / 100.0);
        out.put("time", time);

        // 5. Free everything: the spike keeps nothing
        long free0 = System.nanoTime();
        vkDeviceWaitIdle(dev);
        vkDestroyAccelerationStructureKHR(dev, tlasAs, null);
        Vma.vmaDestroyBuffer(allocator, tlasBuffer, tlasAllocation);
        Vma.vmaDestroyBuffer(allocator, instBuffer, instAllocation);
        Vma.vmaDestroyBuffer(allocator, tlasScratchBuffer, tlasScratchAllocation);
        for (Item item : items) {
            if (item.compactedAs == 0) continue;
            vkDestroyAccelerationStructureKHR(dev, item.compactedAs, null);
            Vma.vmaDestroyBuffer(allocator, item.compactedBuffer, item.compactedAllocation);
        }
        Vma.vmaDestroyBuffer(allocator, scratchBuffer, scratchAllocation);
        Vma.vmaDestroyBuffer(allocator, transformBuffer, transformAllocation);
        vkDestroyQueryPool(dev, queryPool, null);
        out.put("freeMs", Math.round((System.nanoTime() - free0) * 1e-4) / 100.0);
        out.put("driverAfterFreeMB", driverBytes() >> 20);
        return out;
    }

    /** Joins small structures of one chunk column (same kind and census group) up to a triangle cap per structure. */
    private static List<Item> merge(List<Item> items, int small) {
        final int cap = 40000;
        List<Item> result = new ArrayList<>();
        Map<String, List<Item>> columns = new LinkedHashMap<>();
        for (Item it : items) {
            if (it.triangles > small) {
                result.add(it);
                continue;
            }
            String key = Math.floorDiv(it.ox, 16) + "," + Math.floorDiv(it.oz, 16) + "," + it.water + "," + it.group;
            columns.computeIfAbsent(key, k -> new ArrayList<>()).add(it);
        }
        for (List<Item> list : columns.values()) {
            Item cur = null;
            for (Item it : list) {
                if (cur == null || cur.triangles + it.triangles > cap) {
                    cur = new Item();
                    cur.water = it.water;
                    cur.group = it.group;
                    cur.ox = Math.floorDiv(it.ox, 16) * 16;
                    cur.oy = 0;
                    cur.oz = Math.floorDiv(it.oz, 16) * 16;
                    result.add(cur);
                }
                for (Range r : it.ranges) {
                    r.dx = it.ox - cur.ox;
                    r.dy = it.oy - cur.oy;
                    r.dz = it.oz - cur.oz;
                    cur.ranges.add(r);
                }
                cur.sections.addAll(it.sections);
                cur.triangles += it.triangles;
                cur.vertexBytes += it.vertexBytes;
            }
        }
        return result;
    }

    private static void add(Group to, Group g) {
        to.sections += g.sections;
        to.blas += g.blas;
        to.geometries += g.geometries;
        to.triangles += g.triangles;
        to.vertexBytes += g.vertexBytes;
        to.uncompacted += g.uncompacted;
        to.compacted += g.compacted;
    }

    private static Map<String, Object> describe(Group g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sections", g.sections);
        m.put("blas", g.blas);
        m.put("geometries", g.geometries);
        m.put("triangles", g.triangles);
        m.put("vertexMB", mb(g.vertexBytes));
        m.put("uncompactedMB", mb(g.uncompacted));
        m.put("compactedMB", mb(g.compacted));
        m.put("bytesPerTriangle", g.triangles == 0 ? 0 : Math.round(10.0 * g.compacted / g.triangles) / 10.0);
        m.put("kbPerBlas", g.blas == 0 ? 0 : Math.round(10.0 * g.compacted / g.blas / 1024) / 10.0);
        return m;
    }

    private static double mb(long bytes) {
        return Math.round(bytes / 104857.6) / 10.0;
    }

    private static long align(long v, long a) {
        return (v + a - 1) / a * a;
    }

    private static void check(int result, String what) {
        if (result != VK_SUCCESS) throw new IllegalStateException("G0 spike: " + what + " failed: " + result);
    }

    private static void buildBarrier(VkCommandBuffer cb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR)
                    .dstAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_READ_BIT_KHR | VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,
                    VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR, 0, barrier, null, null);
        }
    }

    private static VkAccelerationStructureGeometryKHR.Buffer geometriesFor(Item item, Map<Long, Long> addressOf,
            VkDevice dev, IndexBuffer indexBuffer, long indexAddress, long transformAddress) {
        var geoms = VkAccelerationStructureGeometryKHR.calloc(item.ranges.size());
        for (int i = 0; i < item.ranges.size(); i++) {
            Range r = item.ranges.get(i);
            long base = addressOf.computeIfAbsent(r.buffer(), b -> bufferAddress(dev, b));
            var g = geoms.get(i).sType$Default().geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR)
                    .flags(r.layer() == TerrainRenderType.SOLID ? VK_GEOMETRY_OPAQUE_BIT_KHR : 0);
            var tri = g.geometry().triangles().sType$Default()
                    .vertexFormat(VK_FORMAT_R16G16B16A16_SNORM).vertexStride(VERTEX_STRIDE)
                    .maxVertex(r.count() - 1).indexType(indexBuffer.indexType.value);
            tri.vertexData().deviceAddress(base + (long) r.first() * VERTEX_STRIDE);
            tri.indexData().deviceAddress(indexAddress);
            tri.transformData().deviceAddress(transformAddress + r.idx * 48L);
        }
        return geoms;
    }

    private static long bufferAddress(VkDevice dev, long buffer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return vkGetBufferDeviceAddress(dev, VkBufferDeviceAddressInfo.calloc(stack).sType$Default().buffer(buffer));
        }
    }

    private static long structureAddress(VkDevice dev, long as) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return vkGetAccelerationStructureDeviceAddressKHR(dev,
                    VkAccelerationStructureDeviceAddressInfoKHR.calloc(stack).sType$Default().accelerationStructure(as));
        }
    }

    private static long createStructure(VkDevice dev, long buffer, long size, int type) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var info = VkAccelerationStructureCreateInfoKHR.calloc(stack).sType$Default().buffer(buffer).offset(0)
                    .size(size).type(type);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateAccelerationStructureKHR(dev, info, null, p), "create structure");
            return p.get(0);
        }
    }

    /** {buffer, allocation, mapped pointer (host-visible buffers only)}. */
    private static long[] createBuffer(long allocator, long size, int usage, boolean host) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var bi = VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            var ai = VmaAllocationCreateInfo.calloc(stack);
            if (host) ai.usage(Vma.VMA_MEMORY_USAGE_AUTO).flags(Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
                    | Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT);
            else ai.usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pb = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            var info = VmaAllocationInfo.calloc(stack);
            check(Vma.vmaCreateBuffer(allocator, bi, ai, pb, pa, info), "create buffer");
            return new long[]{pb.get(0), pa.get(0), info.pMappedData()};
        }
    }

    /** What the driver says this process uses on device-local heaps (zero without VK_EXT_memory_budget). */
    private static long driverBytes() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
            var properties = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget.address());
            vkGetPhysicalDeviceMemoryProperties2(DeviceManager.physicalDevice, properties);
            long driver = 0;
            var memory = properties.memoryProperties();
            for (int i = 0; i < memory.memoryHeapCount(); i++)
                if ((memory.memoryHeaps(i).flags() & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) driver += budget.heapUsage(i);
            return driver;
        }
    }
}
