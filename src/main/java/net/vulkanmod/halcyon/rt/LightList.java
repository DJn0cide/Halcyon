package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.vulkanmod.halcyon.material.Materials;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Block lights for the shading pass (docs/plans/M3/lights.md, 3.3): the glowing blocks near the camera as a short list of
 * sphere lights. Sections are scanned lazily on the render thread (one palette test says whether a section holds any glowing
 * block at all), clustered by {@link LightClusters}, cached, and dropped when a block in them changes. Each frame the nearest
 * lights to the camera are copied into a buffer the shader loops over; it picks one per pixel. A frame's lights and counts
 * are only valid on the render thread.
 */
public final class LightList {
    /** -Dhalcyon.rt.blockLights: lights the shaded view uses (the nearest). The reference view always uses {@link #MAX}. */
    static final int CAP = Math.max(0, Math.min(1024, Integer.getInteger("halcyon.rt.blockLights", 256)));
    static final int MAX = 1024;
    /** -Dhalcyon.rt.blockLightPower: intensity of one level-15 block of white light; 14 lights a white wall 2 blocks from a torch to radiance 1. */
    static final float POWER = Float.parseFloat(System.getProperty("halcyon.rt.blockLightPower", "14"));
    /** -Dhalcyon.rt.blockLightRadius: blocks around the camera whose sections are scanned (a light reaches at most 17). */
    private static final int RADIUS = Integer.getInteger("halcyon.rt.blockLightRadius", 64);
    /** Buffer layout, in vec4: clusters first (3 each: centre + radius, colour x power + reach, first member + count + total weight),
     *  members from MEMBER_BASE on (position + weight). */
    static final int ENTRY_VEC4 = 3, MEMBER_BASE = MAX * ENTRY_VEC4, MAX_MEMBERS = 8192, HEADER_BYTES = 16;
    /** The grid after the members, in vec4: origin + cell, dims + valid, the cell words, the indices (LightGrid; shade.comp GRID). */
    static final int GRID_BASE = MEMBER_BASE + MAX_MEMBERS, CELLS_BASE = GRID_BASE + 2, INDEX_BASE = CELLS_BASE + LightGrid.MAX_CELLS / 4;
    static final int BUFFER_BYTES = HEADER_BYTES + (INDEX_BASE + LightGrid.MAX_INDICES / 4) * 16;
    private static final boolean GRID = !Boolean.getBoolean("halcyon.rt.noLightGrid");
    private static final LightGrid grid = new LightGrid();
    private static final float[] spheres = new float[4 * 1024];
    private static final long SCAN_NANOS = 1_000_000L;   // per frame

    private static final Map<Long, List<LightClusters.Light>> SECTIONS = new HashMap<>();
    private static final Map<BlockState, Integer> COLOURS = new HashMap<>();
    private static Level lastLevel;
    private static int used, clusters, sectionsWithLights, rescans;
    private static double scanMsTotal;
    private static long frames;
    private static final List<LightClusters.Light> NEAR = new ArrayList<>();

    /** The list is rebuilt only when a section's lights, the camera's place (REBUILD_BLOCKS), the origin or the cap changed; each
     *  frame slot's buffer is written once per version. A still camera costs nothing (was 0.22 ms of CPU per frame). */
    private static final double REBUILD_BLOCKS = 2;
    private static final Map<Long, Long> WRITTEN = new HashMap<>();   // buffer address -> version it holds
    private static long version;
    private static boolean dirty = true, scanned;
    private static int scanX, scanY, scanZ, builtCap;
    private static double builtX, builtY, builtZ, builtOx, builtOy, builtOz;

    private LightList() {}

    /** A block changed: its section is scanned again when it is next in range. */
    public static void blockChanged(int x, int y, int z) {
        synchronized (SECTIONS) {
            if (SECTIONS.remove(SectionPos.asLong(x >> 4, y >> 4, z >> 4)) != null) scanned = false;
        }
    }

    public static int used() { return used; }
    public static int clusterCount() { return clusters; }
    static int sectionsWithLights() { return sectionsWithLights; }
    static int rescans() { return rescans; }
    static double scanMsPerFrame() { return frames == 0 ? 0 : scanMsTotal / frames; }
    static void resetStats() { frames = 0; scanMsTotal = 0; rescans = 0; }

    /**
     * Scans what is due, picks the nearest {@code cap} lights to the camera and writes them to {@code dst} (HEADER_BYTES, then
     * ENTRY_BYTES each: sphere centre + radius, colour times power + reach), positions relative to the TLAS origin.
     */
    static void upload(long dst, int cap, double camX, double camY, double camZ, double originX, double originY, double originZ) {
        long t0 = System.nanoTime();
        ByteBuffer bb = MemoryUtil.memByteBuffer(dst, BUFFER_BYTES).order(ByteOrder.nativeOrder());
        Level level = Minecraft.getInstance().level;
        if (level == null || cap == 0) {
            bb.putInt(0, 0);
            bb.putInt(HEADER_BYTES + (GRID_BASE + 1) * 16 + 12, 0);
            used = 0;
            dirty = true;
            WRITTEN.clear();
            return;
        }
        synchronized (SECTIONS) {
            if (level != lastLevel) {
                SECTIONS.clear();
                lastLevel = level;
                scanned = false;
                dirty = true;
            }
            int sx = SectionPos.blockToSectionCoord(camX), sy = SectionPos.blockToSectionCoord(camY), sz = SectionPos.blockToSectionCoord(camZ);
            if (!scanned || sx != scanX || sy != scanY || sz != scanZ) {
                scanX = sx; scanY = sy; scanZ = sz;
                scanned = scan(level, camX, camY, camZ);
            }
            double mx = camX - builtX, my = camY - builtY, mz = camZ - builtZ;
            if (dirty || cap != builtCap || originX != builtOx || originY != builtOy || originZ != builtOz
                    || mx * mx + my * my + mz * mz > REBUILD_BLOCKS * REBUILD_BLOCKS) {
                version++;
                dirty = false;
                builtCap = cap;
                builtX = camX; builtY = camY; builtZ = camZ;
                builtOx = originX; builtOy = originY; builtOz = originZ;
            }
            Long has = WRITTEN.put(dst, version);
            if (has != null && has == version) {
                frames++;
                scanMsTotal += (System.nanoTime() - t0) / 1e6;
                return;
            }
            NEAR.clear();
            int sr = (RADIUS >> 4) + 1;
            int cx = SectionPos.blockToSectionCoord(camX), cy = SectionPos.blockToSectionCoord(camY), cz = SectionPos.blockToSectionCoord(camZ);
            clusters = 0;
            sectionsWithLights = 0;
            for (int x = cx - sr; x <= cx + sr; x++)
                for (int y = cy - sr; y <= cy + sr; y++)
                    for (int z = cz - sr; z <= cz + sr; z++) {
                        List<LightClusters.Light> l = SECTIONS.get(SectionPos.asLong(x, y, z));
                        if (l == null || l.isEmpty()) continue;
                        sectionsWithLights++;
                        clusters += l.size();
                        NEAR.addAll(l);
                    }
        }
        NEAR.sort((a, b) -> Double.compare(dist2(a, camX, camY, camZ), dist2(b, camX, camY, camZ)));
        int limit = Math.min(cap, NEAR.size()), n = 0, members = 0;
        for (; n < limit; n++) {
            var l = NEAR.get(n);
            if (members + l.memberCount() > MAX_MEMBERS) break;   // nearest first: what is left is the farthest
            int o = HEADER_BYTES + n * ENTRY_VEC4 * 16;
            bb.putFloat(o, (float) (l.x() - originX)).putFloat(o + 4, (float) (l.y() - originY)).putFloat(o + 8, (float) (l.z() - originZ))
                    .putFloat(o + 12, l.radius()).putFloat(o + 16, l.r()).putFloat(o + 20, l.g()).putFloat(o + 24, l.b())
                    .putFloat(o + 28, l.reach()).putInt(o + 32, members).putInt(o + 36, l.memberCount()).putInt(o + 40, 0)
                    .putFloat(o + 44, l.totalWeight());
            float[] m = l.members();
            for (int k = 0; k < l.memberCount(); k++) {
                int mo = HEADER_BYTES + (MEMBER_BASE + members + k) * 16;
                bb.putFloat(mo, (float) (m[4 * k] - originX)).putFloat(mo + 4, (float) (m[4 * k + 1] - originY))
                        .putFloat(mo + 8, (float) (m[4 * k + 2] - originZ)).putFloat(mo + 12, m[4 * k + 3]);
            }
            members += l.memberCount();
            spheres[4 * n] = (float) (l.x() - originX);
            spheres[4 * n + 1] = (float) (l.y() - originY);
            spheres[4 * n + 2] = (float) (l.z() - originZ);
            spheres[4 * n + 3] = l.reach();
        }
        bb.putInt(0, n);
        writeGrid(bb, n);
        used = n;
        frames++;
        scanMsTotal += (System.nanoTime() - t0) / 1e6;
    }

    private static void writeGrid(ByteBuffer bb, int n) {
        boolean ok = GRID && grid.build(spheres, n);
        int g = HEADER_BYTES + GRID_BASE * 16;
        bb.putFloat(g, grid.originX).putFloat(g + 4, grid.originY).putFloat(g + 8, grid.originZ).putFloat(g + 12, grid.cell)
                .putInt(g + 16, grid.dimX).putInt(g + 20, grid.dimY).putInt(g + 24, grid.dimZ).putInt(g + 28, ok ? 1 : 0);
        if (!ok) return;
        int total = grid.dimX * grid.dimY * grid.dimZ, used = 0;
        for (int c = 0; c < total; c++) used += grid.cells[c] & 1023;
        bb.position(HEADER_BYTES + CELLS_BASE * 16);
        bb.asIntBuffer().put(grid.cells, 0, total);
        bb.position(HEADER_BYTES + INDEX_BASE * 16);
        bb.asIntBuffer().put(grid.indices, 0, used);
        bb.position(0);
    }

    private static double dist2(LightClusters.Light l, double x, double y, double z) {
        double dx = l.x() - x, dy = l.y() - y, dz = l.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Scans sections in range that have no entry yet, for at most {@link #SCAN_NANOS}; drops entries far outside the range. True when nothing is left to scan. */
    private static boolean scan(Level level, double camX, double camY, double camZ) {
        int sr = (RADIUS >> 4) + 1;
        int cx = SectionPos.blockToSectionCoord(camX), cy = SectionPos.blockToSectionCoord(camY), cz = SectionPos.blockToSectionCoord(camZ);
        long deadline = System.nanoTime() + SCAN_NANOS;
        var source = level.getChunkSource();
        boolean complete = true;
        for (int x = cx - sr; x <= cx + sr; x++)
            for (int z = cz - sr; z <= cz + sr; z++) {
                LevelChunk chunk = null;
                boolean looked = false;
                for (int y = cy - sr; y <= cy + sr; y++) {
                    long key = SectionPos.asLong(x, y, z);
                    if (SECTIONS.containsKey(key)) continue;
                    if (System.nanoTime() > deadline) return false;
                    if (!looked) {
                        chunk = (LevelChunk) source.getChunk(x, z, ChunkStatus.FULL, false);
                        looked = true;
                    }
                    if (chunk == null) {   // not loaded: tried again next frame
                        complete = false;
                        break;
                    }
                    int idx = level.getSectionIndexFromSectionY(y);
                    if (idx < 0 || idx >= chunk.getSectionsCount()) {
                        SECTIONS.put(key, List.of());
                        continue;
                    }
                    var found = scanSection(chunk.getSection(idx), x << 4, y << 4, z << 4);
                    SECTIONS.put(key, found);
                    dirty = true;   // even when empty: the lights of an edited section may be gone
                    rescans++;
                }
            }
        if (SECTIONS.size() > 4 * (2 * sr + 1) * (2 * sr + 1) * (2 * sr + 1)) {
            Set<Long> drop = new HashSet<>();
            for (long key : SECTIONS.keySet()) {
                if (Math.abs(SectionPos.x(key) - cx) > sr + 3 || Math.abs(SectionPos.y(key) - cy) > sr + 3
                        || Math.abs(SectionPos.z(key) - cz) > sr + 3) drop.add(key);
            }
            SECTIONS.keySet().removeAll(drop);
        }
        return complete;
    }

    private static List<LightClusters.Light> scanSection(LevelChunkSection section, int bx, int by, int bz) {
        if (section.hasOnlyAir() || !section.maybeHas(s -> s.getLightEmission() > 0)) return List.of();
        List<LightClusters.Emitter> found = new ArrayList<>();
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    BlockState s = section.getBlockState(x, y, z);
                    int level = s.getLightEmission();
                    if (level <= 0 || buried(section, x, y, z)) continue;
                    int rgb = COLOURS.computeIfAbsent(s, Materials::emissionColour);
                    found.add(new LightClusters.Emitter(bx + x, by + y, bz + z, level, rgb));
                }
        return found.isEmpty() ? List.of() : List.copyOf(LightClusters.cluster(found, POWER));
    }

    /** A glowing block with a glowing or solid block on all six sides inside the section can not be seen from outside. */
    private static boolean buried(LevelChunkSection section, int x, int y, int z) {
        if (x == 0 || y == 0 || z == 0 || x == 15 || y == 15 || z == 15) return false;
        return hides(section.getBlockState(x - 1, y, z)) && hides(section.getBlockState(x + 1, y, z))
                && hides(section.getBlockState(x, y - 1, z)) && hides(section.getBlockState(x, y + 1, z))
                && hides(section.getBlockState(x, y, z - 1)) && hides(section.getBlockState(x, y, z + 1));
    }

    private static boolean hides(BlockState s) {
        return s.getLightEmission() > 0 || s.canOcclude();
    }

    static void clear() {
        synchronized (SECTIONS) {
            SECTIONS.clear();
            WRITTEN.clear();
            dirty = true;
            lastLevel = null;
        }
    }
}
