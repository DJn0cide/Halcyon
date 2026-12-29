package net.vulkanmod.halcyon.rt;

import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.memory.buffer.IndexBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.*;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * Builds and keeps the bottom-level structures of the chunks (docs/plans/M2, 2.4), inside the frame's command buffer.
 *
 * <p><b>Keys.</b> A section with more than SMALL triangles in a kind (solid+cutout, or water+glass) has a structure of
 * its own. Smaller ones join the structure of their chunk column's vertical bucket (BUCKET sections high), so an edit
 * rebuilds at most one bucket. Every geometry carries its section's offset as its transform; the instance origin is
 * the section, or the bucket's column.
 *
 * <p><b>Events.</b> Mesh uploads and frees (docs/base hooks) call meshChanged, which re-files the section and marks the
 * keys it touched dirty. Nothing scans the world.
 *
 * <p><b>Frame.</b> In the slot's command buffer, outside any render pass: (a) copies recorded one slot cycle ago have
 * finished, so compacted versions replace the uncompacted ones; (b) compaction sizes recorded one slot cycle ago are
 * read and the copies recorded; (c) dirty keys are rebuilt nearest first, as one batched build call, under limits:
 * builds per frame, CPU time, scratch (64 MB across slots) and uncompacted memory in flight (128 MB). A rebuilt
 * structure goes into the top level at once, uncompacted; the compacted copy replaces it later. Replaced versions are
 * freed after the frames that might still use them.
 */
public final class AccelScheduler implements AccelSource {
    static final int BUCKET = Math.max(1, Integer.getInteger("halcyon.rt.accelBucket", 8));
    static final int SMALL = Integer.getInteger("halcyon.rt.accelMerge", 3000);
    static final long SCRATCH_CAP = 64L << 20;
    static final long UNCOMPACTED_CAP = 128L << 20;
    static final int QUERIES = 256;
    static final int MAX_BUILDS = Math.min(QUERIES, Integer.getInteger("halcyon.rt.accelMaxBuilds", 48));
    static final double CPU_BUDGET_MS = Double.parseDouble(System.getProperty("halcyon.rt.accelCpuMs", "0.6"));
    static final int TRANSFORMS = 8192;
    static final int VERTEX_STRIDE = 20;
    static final long NONE = Long.MIN_VALUE;

    /** One acceleration structure and its buffer. */
    private static final class Version {
        long as, buffer, allocation, bytes, address, retireAt;
        long[] geom;        // first vertex address of each geometry, in order (for shading)
        boolean compacted;
        FoliageSway.Source source;   // foliage structures only: what the moving copy is made from
    }

    /** A key's structure: its members, and the version that is in the top level. */
    private static final class Blas {
        final long key;
        final boolean water, own;
        boolean foliage;
        final ArrayList<RenderSection> members = new ArrayList<>();
        int ox, oy, oz;
        double cx, cy, cz;
        Version current;
        long dirtyAtNanos;
        int customIndex;
        AccelInstance made;      // as last given to the scene, for this origin
        int placed = -1;         // where in the list of those that are drawn
        long madeX, madeY, madeZ;
        /** Sections whose mesh was filed elsewhere since this was built, and what was known of them then. */
        final IdentityHashMap<RenderSection, Info> handedOn = new IdentityHashMap<>();

        Blas(long key, boolean water, boolean own) {
            this.key = key;
            this.water = water;
            this.own = own;
        }
    }

    private static final class Info {
        long solidKey = NONE, waterKey = NONE, foliageKey = NONE;
        boolean hasFoliage, split;   // split: near enough to sway, so its foliage has a structure of its own
    }

    private record Pending(Blas blas, Version version) {}
    private record Copy(Blas blas, Version from, Version to) {}
    private record Rec(long buffer, int area, int first, int count, boolean opaque, int dx, int dy, int dz) {}

    private final VkDevice dev = Vulkan.getVkDevice();
    private final long allocator = Vulkan.getAllocator();
    private final int frames = Math.max(1, Renderer.getFramesNum());
    private final IdentityHashMap<RenderSection, Info> infos = new IdentityHashMap<>();
    private final HashMap<Long, Blas> blases = new HashMap<>();
    private final LinkedHashSet<Blas> dirty = new LinkedHashSet<>();
    /** Structures without a member, traced until the ones that take their place are built. Never in the build queue: there they waited behind everything nearer. */
    private final LinkedHashSet<Blas> emptied = new LinkedHashSet<>();
    private final ArrayDeque<Version> retiring = new ArrayDeque<>();
    private final FoliageSway sway = new FoliageSway();
    private static final long FOLIAGE_KEY = 1L << 60;
    private double splitX, splitY, splitZ;
    private float splitRadius;
    private final long[] scratchBuf, scratchAlloc, scratchAddr, xfBuf, xfAlloc, xfPtr, xfAddr, queryPool;
    private final long slotScratch;
    @SuppressWarnings("unchecked")
    private final List<Pending>[] pendingQueries = new List[8];
    @SuppressWarnings("unchecked")
    private final List<Copy>[] pendingCopies = new List[8];
    private long frameIndex;
    /** The structures that can sway, so a frame need not look through all of them. */
    private final Set<Blas> foliageBlases = new LinkedHashSet<>();
    private boolean initialized, tlasDirty;
    private int nextCustom;

    // memory accounting (physical, bytes)
    private long uncompactedBytes, compactedBytes, peakUncompacted, peakTotal;

    // statistics
    private final Stats stats = new Stats();

    /** Counters for the bench report; reset when recording starts. */
    public static final class Stats {
        public long frames, builds, trianglesBuilt, compactions, rangesSkipped, oversize, maxBacklog, maxBuildsFrame,
                maxScratchUsed, throttledByMemory, throttledByScratch, throttledByCpu, throttledByTransforms;
        public double cpuMsSum, cpuMsMax, latencyMsSum, latencyMsMax;
        public long latencyCount, maxTrianglesOneBuild;
        public final double[] cpuHist = new double[4096];
        public int cpuHistN;
    }

    public AccelScheduler() {
        slotScratch = SCRATCH_CAP / frames;
        scratchBuf = new long[frames];
        scratchAlloc = new long[frames];
        scratchAddr = new long[frames];
        xfBuf = new long[frames];
        xfAlloc = new long[frames];
        xfPtr = new long[frames];
        xfAddr = new long[frames];
        queryPool = new long[frames];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int s = 0; s < frames; s++) {
                long[] sb = createBuffer(allocator, slotScratch + 4096, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                        | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
                scratchBuf[s] = sb[0];
                scratchAlloc[s] = sb[1];
                scratchAddr[s] = align(bufferAddress(dev, sb[0]), 256);
                long[] xb = createBuffer(allocator, TRANSFORMS * 48L,
                        VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                                | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
                xfBuf[s] = xb[0];
                xfAlloc[s] = xb[1];
                xfPtr[s] = xb[2];
                xfAddr[s] = bufferAddress(dev, xb[0]);
                LongBuffer p = stack.mallocLong(1);
                check(vkCreateQueryPool(dev, VkQueryPoolCreateInfo.calloc(stack).sType$Default()
                        .queryType(VK_QUERY_TYPE_ACCELERATION_STRUCTURE_COMPACTED_SIZE_KHR).queryCount(QUERIES), null, p),
                        "scheduler query pool");
                queryPool[s] = p.get(0);
                pendingQueries[s] = new ArrayList<>();
                pendingCopies[s] = new ArrayList<>();
            }
        }
    }

    public Stats stats() { return stats; }

    public void resetStats() {
        Stats s = stats;
        s.frames = s.builds = s.trianglesBuilt = s.compactions = s.rangesSkipped = s.oversize = s.maxBacklog =
                s.maxBuildsFrame = s.maxScratchUsed = s.throttledByMemory = s.throttledByScratch = s.throttledByCpu =
                        s.throttledByTransforms = s.latencyCount = s.maxTrianglesOneBuild = 0;
        s.cpuMsSum = s.cpuMsMax = s.latencyMsSum = s.latencyMsMax = 0;
        s.cpuHistN = 0;
        peakUncompacted = uncompactedBytes;
        peakTotal = uncompactedBytes + compactedBytes;
    }

    // ---- memory and structure counts for reports
    public long uncompactedBytes() { return uncompactedBytes; }
    public long compactedBytes() { return compactedBytes; }
    public long peakUncompactedBytes() { return peakUncompacted; }
    public long peakTotalBytes() { return peakTotal; }
    public int structureCount() { return blases.size(); }
    public int backlog() { return dirty.size(); }
    public long scratchTotalBytes() { return slotScratch * frames; }

    /** True when nothing is waiting: no dirty keys and no compaction work in flight. */
    public boolean idle() {
        if (!dirty.isEmpty() || !emptied.isEmpty()) return false;
        for (int s = 0; s < frames; s++) if (!pendingQueries[s].isEmpty() || !pendingCopies[s].isEmpty()) return false;
        return true;
    }

    /** True while a section's newest mesh is not in its structure yet. */
    boolean waiting(RenderSection section) {
        Info i = infos.get(section);
        return i != null && (waiting(i.solidKey) || waiting(i.waterKey) || waiting(i.foliageKey));
    }

    private boolean waiting(long key) {
        if (key == NONE) return false;
        Blas b = blases.get(key);
        return b != null && (b.current == null || dirty.contains(b));
    }

    // ---- AccelSource
    @Override
    public String name() { return "chunks"; }

    @Override
    public boolean consumeDirty() {
        boolean d = tlasDirty;
        tlasDirty = false;
        return d;
    }

    /** The vertices the structures were built from: they stay in place while a structure is traced or in flight. */
    private final VertexPins pins = new VertexPins();

    /** May this freed vertex segment go to another section? Not while a structure is still built from it (MemoryManager). */
    boolean needsVertices(int area, long byteOffset) { return pins.held(area, byteOffset); }

    @Override
    public void collect(List<AccelInstance> out, long rx, long ry, long rz) {
        for (Blas b : placed) {
            Version v = b.current;
            long moving = b.foliage ? sway.addressFor(v.geom) : 0, address = moving != 0 ? moving : v.address;
            AccelInstance in = b.made;
            if (in == null || in.blas() != address || in.geoms() != v.geom || in.customIndex() != b.customIndex || b.madeX != rx || b.madeY != ry || b.madeZ != rz) {
                in = b.made = new AccelInstance(address, new float[]{1, 0, 0, b.ox - rx, 0, 1, 0, b.oy - ry, 0, 0, 1, b.oz - rz},
                        b.water ? SceneAccel.MASK_WATER : SceneAccel.MASK_SOLID, b.customIndex, v.geom, AccelInstance.STRIDE_CHUNK);
                b.madeX = rx; b.madeY = ry; b.madeZ = rz;
            }
            out.add(in);
        }
    }

    /** Those with a version, each where it was: the scene writes only what is new at its place. */
    private final ArrayList<Blas> placed = new ArrayList<>();

    private void show(Blas b, Version v) {
        b.current = v;
        if (b.placed >= 0) return;
        b.placed = placed.size();
        placed.add(b);
    }

    private void hide(Blas b) {
        b.current = null;
        if (b.placed < 0) return;
        Blas last = placed.removeLast();
        if (last != b) placed.set(last.placed = b.placed, last);
        b.placed = -1;
    }

    @Override
    public boolean moved() { return sway.moved(); }

    // ---- section events (main thread)
    private static long key(int cx, int cz, int idx, boolean water, boolean own) {
        return ((long) (cx & 0x3FFFFF) << 34) | ((long) (cz & 0x3FFFFF) << 12) | ((long) ((idx + 512) & 0x3FF) << 2)
                | (water ? 2L : 0L) | (own ? 1L : 0L);
    }

    private long keyFor(RenderSection s, int tris, boolean water, boolean foliage) {
        if (tris <= 0) return NONE;
        int cx = Math.floorDiv(s.xOffset(), 16), cz = Math.floorDiv(s.zOffset(), 16), sy = Math.floorDiv(s.yOffset(), 16);
        long kind = foliage ? FOLIAGE_KEY : 0;
        if (tris > SMALL) return key(cx, cz, sy, water, true) | kind;
        return key(cx, cz, Math.floorDiv(sy, BUCKET), water, false) | kind;
    }

    /** Called after a section's mesh was uploaded, replaced or freed. */
    public void meshChanged(RenderSection section) {
        if (!initialized) return;
        if (!section.hasMesh() && !infos.containsKey(section)) return;       // it had nothing and has nothing: most of what moves when the camera crosses into another chunk
        PrimaryPass.resetAccumulation();   // the reference must not average the old blocks in
        int[] tris = new int[3];   // solid, water, foliage
        Info info = infos.computeIfAbsent(section, k -> new Info());
        var area = section.getChunkArea();   // null while a section is being moved
        if (area != null)
            area.getDrawBuffers().forEachRange(section, (layer, foliage, vb, ar, first, count) ->
                    tris[layer == TerrainRenderType.TRANSLUCENT ? 1 : foliage ? 2 : 0] += count / 2);
        // foliage is only kept apart where it can move: elsewhere it stays with the solids (separate structures cost the rays)
        info.hasFoliage = tris[2] > 0;
        info.split = info.hasFoliage && swayNear(section, info.split);
        if (!info.split) {
            tris[0] += tris[2];
            tris[2] = 0;
        }
        long ns = keyFor(section, tris[0], false, false), nw = keyFor(section, tris[1], true, false);
        long oldSolid = info.solidKey, oldWater = info.waterKey, oldFoliage = info.foliageKey;
        info.solidKey = refile(section, info, info.solidKey, ns, false);
        info.waterKey = refile(section, info, info.waterKey, nw, true);
        info.foliageKey = refile(section, info, info.foliageKey, keyFor(section, tris[2], false, true), false);
        if (info.solidKey == NONE && info.waterKey == NONE && info.foliageKey == NONE) {
            infos.remove(section);
            // its chunk left or it is air now: a structure nothing is left in goes at once, or it would be traced without its vertices (grey)
            for (long k : new long[]{oldSolid, oldWater, oldFoliage}) {
                Blas b = blases.get(k);
                if (b != null && b.members.isEmpty()) removeBlas(b);
            }
        }
    }

    /** The game throws all its sections away (render distance, settings, another dimension): so do we. The new ones report their meshes. */
    void discardAll() {
        for (Blas b : blases.values()) {
            retire(b.current);
            b.current = null;   // a compaction still under way must not retire it a second time
            b.placed = -1;
        }
        placed.clear();
        blases.clear();
        foliageBlases.clear();
        dirty.clear();
        emptied.clear();
        infos.clear();
        tlasDirty = true;
    }

    private long refile(RenderSection s, Info info, long oldKey, long newKey, boolean water) {
        if (oldKey != newKey) {
            if (oldKey != NONE) {
                Blas b = blases.get(oldKey);
                if (b != null) {
                    b.members.remove(s);
                    b.handedOn.put(s, info);
                    if (b.members.isEmpty()) {
                        dirty.remove(b);
                        emptied.add(b);
                    } else markDirty(b);
                }
            }
            if (newKey != NONE) {
                Blas b = blases.computeIfAbsent(newKey, k -> new Blas(k, water, (k & 1L) != 0));
                b.foliage = (newKey & FOLIAGE_KEY) != 0;
                if (b.foliage) foliageBlases.add(b);
                if (!b.members.contains(s)) b.members.add(s);
                b.handedOn.remove(s);
                emptied.remove(b);
                recenter(b);
                markDirty(b);
            }
        } else if (newKey != NONE) {
            Blas b = blases.get(newKey);
            if (b != null) markDirty(b);
        }
        return newKey;
    }

    /** Drops the emptied structures whose meshes stand in their new ones by now, and those with a mesh that is gone. */
    private void dropEmptied() {
        if (emptied.isEmpty()) return;
        List<Blas> gone = null;
        for (Blas b : emptied) {
            boolean wait = false;
            for (var e : b.handedOn.entrySet()) {
                if (infos.get(e.getKey()) != e.getValue()) { wait = false; break; }
                wait |= waiting(e.getKey());
            }
            if (!wait) (gone == null ? gone = new ArrayList<>() : gone).add(b);
        }
        if (gone != null) gone.forEach(this::removeBlas);
    }

    private void markDirty(Blas b) {
        if (dirty.add(b)) b.dirtyAtNanos = System.nanoTime();
    }

    private void recenter(Blas b) {
        double x = 0, y = 0, z = 0;
        for (RenderSection s : b.members) {
            x += s.xOffset() + 8;
            y += s.yOffset() + 8;
            z += s.zOffset() + 8;
        }
        int n = Math.max(1, b.members.size());
        b.cx = x / n;
        b.cy = y / n;
        b.cz = z / n;
        if (b.own) {
            RenderSection s = b.members.isEmpty() ? null : b.members.get(0);
            if (s != null) {
                b.ox = s.xOffset();
                b.oy = s.yOffset();
                b.oz = s.zOffset();
            }
        } else if (!b.members.isEmpty()) {
            RenderSection s = b.members.get(0);
            b.ox = Math.floorDiv(s.xOffset(), 16) * 16;
            b.oy = 0;
            b.oz = Math.floorDiv(s.zOffset(), 16) * 16;
        }
    }

    /** Enters at the sway distance plus 8 blocks, leaves at plus 24, so a section on the edge is not rebuilt back and forth. */
    private boolean swayNear(RenderSection s, boolean already) {
        float r = SwayClock.radius;
        if (r <= 0) return false;
        double dx = FoliageSway.out(splitX, s.xOffset(), s.xOffset() + 16), dy = FoliageSway.out(splitY, s.yOffset(), s.yOffset() + 16),
                dz = FoliageSway.out(splitZ, s.zOffset(), s.zOffset() + 16);
        double edge = r + (already ? 24 : 8);
        return dx * dx + dy * dy + dz * dz < edge * edge;
    }

    /** When the camera has moved a few blocks or the sway distance changed, re-files the sections that crossed the edge. */
    private void updateSplit(double camX, double camY, double camZ) {
        if (SwayClock.radius == splitRadius && sq(camX - splitX) + sq(camY - splitY) + sq(camZ - splitZ) < 64) return;
        splitRadius = SwayClock.radius;
        splitX = camX;
        splitY = camY;
        splitZ = camZ;
        List<RenderSection> changed = new ArrayList<>();
        infos.forEach((s, i) -> { if (i.hasFoliage && swayNear(s, i.split) != i.split) changed.add(s); });
        changed.forEach(this::meshChanged);
    }

    // ---- the frame
    /** Records this frame's acceleration structure work into the command buffer; call outside any render pass. */
    public void record(VkCommandBuffer cb, int slot, double camX, double camY, double camZ) {
        long t0 = System.nanoTime();
        frameIndex++;
        if (!initialized) {
            initialized = true;
            splitX = camX;
            splitY = camY;
            splitZ = camZ;
            for (RenderSection s : WorldRenderer.getInstance().getSectionGrid().sections)
                if (s.isCompiled() && !s.isCompletelyEmpty()) meshChanged(s);
        }
        updateSplit(camX, camY, camZ);
        dropEmptied();
        finishCopies(slot);
        List<Copy> copies = readQueries(slot);
        retireDue();
        vkCmdResetQueryPool(cb, queryPool[slot], 0, QUERIES);
        List<Pending> pending = recordBuilds(cb, slot, camX, camY, camZ, t0);
        if (!copies.isEmpty()) {
            for (Copy c : copies) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    vkCmdCopyAccelerationStructureKHR(cb, VkCopyAccelerationStructureInfoKHR.calloc(stack).sType$Default()
                            .src(c.from.as).dst(c.to.as).mode(VK_COPY_ACCELERATION_STRUCTURE_MODE_COMPACT_KHR));
                }
            }
            stats.compactions += copies.size();
        }
        if (!pending.isEmpty() || !copies.isEmpty()) buildBarrier(cb);
        pendingQueries[slot] = pending;
        pendingCopies[slot] = copies;
        net.vulkanmod.halcyon.prof.GpuTimers.mark("accel");
        net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "structures of moving plants");
        recordSway(cb, camX, camY, camZ);
        net.vulkanmod.halcyon.prof.GpuTimers.mark("sway");
        stats.maxBacklog = Math.max(stats.maxBacklog, dirty.size());
        double ms = (System.nanoTime() - t0) * 1e-6;
        stats.frames++;
        stats.cpuMsSum += ms;
        stats.cpuMsMax = Math.max(stats.cpuMsMax, ms);
        if (stats.cpuHistN < stats.cpuHist.length) stats.cpuHist[stats.cpuHistN++] = ms;
        peakUncompacted = Math.max(peakUncompacted, uncompactedBytes);
        peakTotal = Math.max(peakTotal, uncompactedBytes + compactedBytes);
    }

    private void finishCopies(int slot) {
        for (Copy c : pendingCopies[slot]) {
            if (c.blas.current == c.from && !c.blas.members.isEmpty()) {
                c.blas.current = c.to;
                tlasDirty = true;
                retire(c.from);
            } else {
                retire(c.to);
            }
        }
        pendingCopies[slot] = new ArrayList<>();
    }

    private List<Copy> readQueries(int slot) {
        List<Pending> ps = pendingQueries[slot];
        List<Copy> copies = new ArrayList<>();
        if (ps.isEmpty()) return copies;
        LongBuffer res = MemoryUtil.memAllocLong(ps.size());
        try {
            check(vkGetQueryPoolResults(dev, queryPool[slot], 0, ps.size(), res, 8,
                    VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT), "compaction sizes");
            for (int i = 0; i < ps.size(); i++) {
                Pending p = ps.get(i);
                if (p.blas.current != p.version) continue; // rebuilt or removed since
                long cs = align(Math.max(256, res.get(i)), 256);
                if (cs >= p.version.bytes) continue;       // nothing to gain
                Version v2 = createVersion(cs, true);
                v2.geom = p.version.geom;
                pins.hold(v2.geom);
                v2.source = p.version.source;
                copies.add(new Copy(p.blas, p.version, v2));
            }
        } finally {
            MemoryUtil.memFree(res);
        }
        return copies;
    }

    private Version createVersion(long bytes, boolean compacted) {
        Version v = new Version();
        long[] b = createBuffer(allocator, bytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
        v.buffer = b[0];
        v.allocation = b[1];
        v.bytes = bytes;
        v.compacted = compacted;
        v.as = createStructure(dev, v.buffer, bytes, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
        v.address = structureAddress(dev, v.as);
        if (compacted) compactedBytes += bytes;
        else uncompactedBytes += bytes;
        return v;
    }

    private void retire(Version v) {
        if (v == null) return;
        v.retireAt = frameIndex + 2L * frames + 2;
        retiring.add(v);
    }

    private void retireDue() {
        while (!retiring.isEmpty() && retiring.peek().retireAt <= frameIndex) destroy(retiring.poll());
        AreaAddresses.recycle(pins::areaHeld);
    }

    private void destroy(Version v) {
        if (v.geom != null) pins.release(v.geom);
        vkDestroyAccelerationStructureKHR(dev, v.as, null);
        Vma.vmaDestroyBuffer(allocator, v.buffer, v.allocation);
        if (v.compacted) compactedBytes -= v.bytes;
        else uncompactedBytes -= v.bytes;
    }

    private List<Pending> recordBuilds(VkCommandBuffer cb, int slot, double camX, double camY, double camZ, long t0) {
        List<Pending> pending = new ArrayList<>();
        if (dirty.isEmpty()) return pending;
        int chosen = nearest(camX, camY, camZ);

        IndexBuffer indexBuffer = Renderer.getDrawer().getQuadsIndexBuffer().getIndexBuffer();
        long indexAddress = bufferAddress(dev, indexBuffer.getId());
        Map<Long, Long> addressOf = new HashMap<>();
        Map<Long, Integer> transformIndex = new HashMap<>();
        List<VkAccelerationStructureGeometryKHR.Buffer> geometries = new ArrayList<>();
        List<VkAccelerationStructureBuildRangeInfoKHR.Buffer> rangeInfos = new ArrayList<>();
        List<Blas> batch = new ArrayList<>();
        List<Version> versions = new ArrayList<>();
        List<Long> scratchOffsets = new ArrayList<>();
        long scratchUsed = 0, trisThisFrame = 0;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int o = 0; o < chosen; o++) {
                Blas b = order[o];
                if ((System.nanoTime() - t0) * 1e-6 > CPU_BUDGET_MS && !batch.isEmpty()) {
                    stats.throttledByCpu++;
                    break;
                }
                List<Rec> recs = gather(b, indexBuffer);
                if (recs.isEmpty()) {
                    dirty.remove(b);
                    if (b.current != null) {
                        retire(b.current);
                        hide(b);
                        tlasDirty = true;
                    }
                    continue;
                }
                if (transformIndex.size() + recs.size() > TRANSFORMS) {
                    stats.throttledByTransforms++;
                    break;
                }
                var geoms = VkAccelerationStructureGeometryKHR.calloc(recs.size());
                long[] firstVertex = new long[recs.size()];
                IntBuffer counts = MemoryUtil.memAllocInt(recs.size());
                long tris = 0;
                for (int i = 0; i < recs.size(); i++) {
                    Rec r = recs.get(i);
                    long base = addressOf.computeIfAbsent(r.buffer(), x -> bufferAddress(dev, x));
                    long tk = ((long) (r.dx() & 0xFFFFF) << 40) | ((long) (r.dy() & 0xFFFFF) << 20) | (r.dz() & 0xFFFFF);
                    int ti = transformIndex.computeIfAbsent(tk, k -> {
                        int idx = transformIndex.size();
                        float[] m = ChunkAccelMath.vertexTransform();
                        m[3] += r.dx();
                        m[7] += r.dy();
                        m[11] += r.dz();
                        for (int j = 0; j < 12; j++) MemoryUtil.memPutFloat(xfPtr[slot] + idx * 48L + j * 4L, m[j]);
                        return idx;
                    });
                    var g = geoms.get(i).sType$Default().geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR)
                            .flags(r.opaque() ? VK_GEOMETRY_OPAQUE_BIT_KHR
                                    : org.lwjgl.vulkan.KHRAccelerationStructure.VK_GEOMETRY_NO_DUPLICATE_ANY_HIT_INVOCATION_BIT_KHR);
                    var tri = g.geometry().triangles().sType$Default().vertexFormat(VK_FORMAT_R16G16B16A16_SNORM)
                            .vertexStride(VERTEX_STRIDE).maxVertex(r.count() - 1).indexType(indexBuffer.indexType.value);
                    firstVertex[i] = base + (long) r.first() * VERTEX_STRIDE;
                    tri.vertexData().deviceAddress(firstVertex[i]);
                    firstVertex[i] = AreaAddresses.encode(r.area(), (long) r.first() * VERTEX_STRIDE);   // what the shader keeps
                    tri.indexData().deviceAddress(indexAddress);
                    tri.transformData().deviceAddress(xfAddr[slot] + ti * 48L);
                    counts.put(i, r.count() / 2);
                    tris += r.count() / 2;
                }
                long need, size;
                try (MemoryStack inner = stack.push()) {
                    var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(inner).sType$Default()
                            .type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR).flags(buildFlags())
                            .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(recs.size())
                            .pGeometries(geoms);
                    var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(inner).sType$Default();
                    vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info,
                            counts, sizes);
                    need = align(sizes.buildScratchSize(), 256);
                    size = align(sizes.accelerationStructureSize(), 256);
                }
                MemoryUtil.memFree(counts);
                if (need > slotScratch) {
                    stats.oversize++;
                    dirty.remove(b);
                    geoms.free();
                    continue;
                }
                if (scratchUsed + need > slotScratch) {
                    stats.throttledByScratch++;
                    geoms.free();
                    break;
                }
                if (uncompactedBytes + size > UNCOMPACTED_CAP) {
                    stats.throttledByMemory++;
                    geoms.free();
                    break;
                }
                Version v = createVersion(size, false);
                v.geom = firstVertex;
                pins.hold(v.geom);
                if (b.foliage) v.source = source(b, recs, firstVertex);
                geometries.add(geoms);
                var rinfo = VkAccelerationStructureBuildRangeInfoKHR.calloc(recs.size());
                for (int i = 0; i < recs.size(); i++) rinfo.get(i).primitiveCount(recs.get(i).count() / 2);
                rangeInfos.add(rinfo);
                scratchOffsets.add(scratchUsed);
                scratchUsed += need;
                batch.add(b);
                versions.add(v);
                dirty.remove(b);
                stats.trianglesBuilt += tris;
                trisThisFrame += tris;
                stats.maxTrianglesOneBuild = Math.max(stats.maxTrianglesOneBuild, tris);
                double lat = (System.nanoTime() - b.dirtyAtNanos) * 1e-6;
                stats.latencyMsSum += lat;
                stats.latencyMsMax = Math.max(stats.latencyMsMax, lat);
                stats.latencyCount++;
            }
            if (batch.isEmpty()) return pending;

            var infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(batch.size());
            PointerBuffer ranges = MemoryUtil.memAllocPointer(batch.size());
            try {
                for (int i = 0; i < batch.size(); i++) {
                    var geoms = geometries.get(i);
                    infos.get(i).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR).flags(buildFlags())
                            .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).dstAccelerationStructure(versions.get(i).as)
                            .geometryCount(geoms.remaining()).pGeometries(geoms);
                    infos.get(i).scratchData().deviceAddress(scratchAddr[slot] + scratchOffsets.get(i));
                    ranges.put(i, rangeInfos.get(i).address());
                }
                vkCmdBuildAccelerationStructuresKHR(cb, infos, ranges);
                buildBarrier(cb);
                LongBuffer handles = stack.mallocLong(Math.min(batch.size(), MAX_BUILDS));
                for (int i = 0; i < batch.size(); i++) handles.put(i, versions.get(i).as);
                vkCmdWriteAccelerationStructuresPropertiesKHR(cb, handles,
                        VK_QUERY_TYPE_ACCELERATION_STRUCTURE_COMPACTED_SIZE_KHR, queryPool[slot], 0);
            } finally {
                infos.free();
                MemoryUtil.memFree(ranges);
                geometries.forEach(VkAccelerationStructureGeometryKHR.Buffer::free);
                rangeInfos.forEach(VkAccelerationStructureBuildRangeInfoKHR.Buffer::free);
            }
        }
        Vma.vmaFlushAllocation(allocator, xfAlloc[slot], 0, VK_WHOLE_SIZE);
        for (int i = 0; i < batch.size(); i++) {
            Blas b = batch.get(i);
            Version v = versions.get(i);
            retire(b.current);
            show(b, v);
            b.handedOn.clear();
            if (b.customIndex == 0) b.customIndex = ++nextCustom & 0xFFFFF;
            pending.add(new Pending(b, v));
        }
        tlasDirty = true;
        stats.builds += batch.size();
        stats.maxBuildsFrame = Math.max(stats.maxBuildsFrame, batch.size());
        stats.maxScratchUsed = Math.max(stats.maxScratchUsed, scratchUsed);
        return pending;
    }

    private final Blas[] order = new Blas[MAX_BUILDS];
    private final double[] orderAt = new double[MAX_BUILDS];

    /** The nearest of the waiting structures into {@link #order}, as many as a frame may build: how many. In a flight thousands wait, so they are not all sorted. */
    private int nearest(double camX, double camY, double camZ) {
        int n = 0;
        for (Blas b : dirty) {
            double d = sq(b.cx - camX) + sq(b.cy - camY) + sq(b.cz - camZ);
            if (n == MAX_BUILDS && d >= orderAt[n - 1]) continue;
            int i = n < MAX_BUILDS ? n++ : n - 1;
            for (; i > 0 && orderAt[i - 1] > d; i--) { orderAt[i] = orderAt[i - 1]; order[i] = order[i - 1]; }
            orderAt[i] = d;
            order[i] = b;
        }
        return n;
    }

    private static int buildFlags() {
        return VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
                | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_COMPACTION_BIT_KHR;
    }

    private static double sq(double v) { return v * v; }

    private void removeBlas(Blas b) {
        blases.remove(b.key);
        foliageBlases.remove(b);
        dirty.remove(b);
        emptied.remove(b);
        if (b.current != null) {
            retire(b.current);
            hide(b);
            tlasDirty = true;
        }
    }

    private List<Rec> gather(Blas b, IndexBuffer indexBuffer) {
        List<Rec> out = new ArrayList<>();
        for (RenderSection s : b.members) {
            if (!s.isCompiled()) continue;
            int dx = s.xOffset() - b.ox, dy = s.yOffset() - b.oy, dz = s.zOffset() - b.oz;
            if (s.getChunkArea() == null) continue;
            Info in = infos.get(s);
            boolean split = in != null && in.split;
            s.getChunkArea().getDrawBuffers().forEachRange(s, (layer, foliage, vb, area, first, count) -> {
                if ((layer == TerrainRenderType.TRANSLUCENT) != b.water || (foliage && split) != b.foliage) return;
                if (count % 4 != 0 || count == 0
                        || (indexBuffer.indexType == IndexBuffer.IndexType.UINT16 && count > 65536)) {
                    stats.rangesSkipped++;
                    return;
                }
                out.add(new Rec(vb, area, first, count, layer == TerrainRenderType.SOLID, dx, dy, dz));
            });
        }
        return out;
    }

    private static FoliageSway.Source source(Blas b, List<Rec> recs, long[] geom) {
        var ranges = new FoliageSway.Range[recs.size()];
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < ranges.length; i++) {
            Rec r = recs.get(i);
            ranges[i] = new FoliageSway.Range(r.area(), r.first(), r.count(), r.opaque(), r.dx(), r.dy(), r.dz());
            x0 = Math.min(x0, b.ox + r.dx());
            y0 = Math.min(y0, b.oy + r.dy());
            z0 = Math.min(z0, b.oz + r.dz());
            x1 = Math.max(x1, b.ox + r.dx() + 16);
            y1 = Math.max(y1, b.oy + r.dy() + 16);
            z1 = Math.max(z1, b.oz + r.dz() + 16);
        }
        return new FoliageSway.Source(geom, ranges, b.ox, b.oy, b.oz, x0, y0, z0, x1, y1, z1);
    }

    /** Moves the foliage near the camera (after this frame's builds, before the top level). */
    private void recordSway(VkCommandBuffer cb, double camX, double camY, double camZ) {
        List<FoliageSway.Source> sources = new ArrayList<>();
        for (Blas b : foliageBlases) if (b.current != null && b.current.source != null) sources.add(b.current.source);
        IndexBuffer index = Renderer.getDrawer().getQuadsIndexBuffer().getIndexBuffer();
        sway.record(cb, sources, camX, camY, camZ, bufferAddress(dev, index.getId()), index.indexType.value);
        if (sway.consumeMembership()) tlasDirty = true;
    }

    /** The moving foliage, for the bench report. */
    public Map<String, Object> swayReport() { return sway.report(); }

    /** Frees everything. Call with the device idle. */
    public void close() {
        vkDeviceWaitIdle(dev);
        sway.close();
        for (Blas b : blases.values()) if (b.current != null) destroy(b.current);
        for (int s = 0; s < frames; s++) {
            for (Copy c : pendingCopies[s]) destroy(c.to);
        }
        while (!retiring.isEmpty()) destroy(retiring.poll());
        placed.clear();
        blases.clear();
        foliageBlases.clear();
        dirty.clear();
        emptied.clear();
        infos.clear();
        for (int s = 0; s < frames; s++) {
            Vma.vmaDestroyBuffer(allocator, scratchBuf[s], scratchAlloc[s]);
            Vma.vmaDestroyBuffer(allocator, xfBuf[s], xfAlloc[s]);
            vkDestroyQueryPool(dev, queryPool[s], null);
        }
    }
}
