package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.vulkanmod.halcyon.material.LampColour;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;

/**
 * The glowing blocks of every loaded chunk, kept in a {@link LightTree} for the shading pass (docs/plans/M5/lights.md, 5.1). A chunk is searched once
 * when it arrives (one palette test says whether a section holds a glowing block at all), a section again when a block in it changes, in time for the
 * next frame. Each frame slot has its own copy of the tree and gets only the pages that changed. Render thread only, except
 * {@link #blockChanged} and {@link #chunkLoaded}.
 */
public final class LightList {
    /** -Dhalcyon.rt.blockLights=0: no block light at all. */
    private static final boolean ON = Integer.getInteger("halcyon.rt.blockLights", 1) != 0;
    /** -Dhalcyon.rt.blockLightPower: intensity of one level-15 block of white light; 14 lights a white wall 2 blocks from a torch to radiance 1. */
    static final float POWER = Float.parseFloat(System.getProperty("halcyon.rt.blockLightPower", "14"));
    /** Buffer layout, in vec4 (shade.comp): root (address, length, reach, number of held lights), origin of the scene wrapped as the tree is + power of a level 1 block, colours, their strength, the held lights, the tree. */
    private static final int COLOURS = 1024, HELD_AT = (2 + COLOURS / 2) * 16, POOL_BYTES = HELD_AT + HeldLights.BYTES;
    /** Chunks looked at per frame while some may be new, and when a whole round found none; time for searching new ones. */
    private static final int LOOKS = 128, IDLE_LOOKS = 12;
    private static final long NANOS = 1_000_000;

    private static final LightTree TREE = new LightTree(POWER);
    private static final int[] colours = new int[COLOURS];
    private static final Map<Integer, Integer> COLOUR_INDEX = new HashMap<>();
    private static final Map<BlockState, Integer> STATE_COLOUR = new HashMap<>();

    /** A chunk in the tree. {@code open}: sections with a glowing block at the border of a chunk that was not there yet, searched again when it comes. */
    private static final class Column {
        final LevelChunk chunk;
        final Set<Integer> lit = new HashSet<>(), open = new HashSet<>();
        Column(LevelChunk chunk) { this.chunk = chunk; }
    }
    private static final Map<Long, Column> COLUMNS = new HashMap<>();
    private static final Set<Long> CHANGED = new HashSet<>();
    private static final Set<Long> ARRIVED = new HashSet<>();
    private static final ArrayList<Long> waiting = new ArrayList<>();   // farthest first: taken from the end
    private static boolean sort;
    private static int[] around = {};   // chunk offsets, nearest first
    private static int cursor, quiet, lastX, lastZ, lastR = -1;
    private static ClientLevel lastLevel;
    private static volatile boolean recolour;
    private static int used;   // colours in the table

    private static final class Slot { long buffer, allocation, pointer, bytes; int version; }
    private static Slot[] slots = {};

    private static int rescans;
    private static double scanMsTotal, scanMsMax;
    private static long frames;
    private static final int[] found = new int[4096], IDS = new int[4096];
    private static final byte[] KINDS = new byte[4096];
    private static final int[] TINTS = new int[4096];                 // colour + 1 of each kind of block in the section, 0: not asked yet

    private LightList() {}

    /** A block changed: its section, and those it touches, are searched again before the next frame if light can change there. */
    public static void blockChanged(int x, int y, int z, BlockState before, BlockState after) {
        if (before == after) return;
        boolean glow = net.vulkanmod.halcyon.material.Materials.light(before) > 0 || net.vulkanmod.halcyon.material.Materials.light(after) > 0;
        // only a change of brightness: a glow berry vine that grows is a new state of the same lamp, and that happens all the time
        if (net.vulkanmod.halcyon.material.Materials.light(before) != net.vulkanmod.halcyon.material.Materials.light(after)) RadianceCache.lampChanged(x, y, z, Math.max(net.vulkanmod.halcyon.material.Materials.light(before), net.vulkanmod.halcyon.material.Materials.light(after)));
        else if (before.canOcclude() != after.canOcclude() || opened(before, after)) RadianceCache.changed(x, y, z, 8, 12);
        synchronized (CHANGED) {
            for (int d = -1; d < 6; d++) {   // the block's own section, then its neighbours': a block that covers a light next door counts too
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), ny = y + (d == 2 ? 1 : d == 3 ? -1 : 0), nz = z + (d == 4 ? 1 : d == 5 ? -1 : 0);
                if (d >= 0 && nx >> 4 == x >> 4 && ny >> 4 == y >> 4 && nz >> 4 == z >> 4) continue;
                if (d < 0 && glow || TREE.has(nx >> 4, ny >> 4, nz >> 4)) CHANGED.add(SectionPos.asLong(nx >> 4, ny >> 4, nz >> 4));
            }
        }
    }

    /** A chunk's blocks arrived, perhaps into a chunk object that was there before. */
    public static void chunkLoaded(net.minecraft.client.multiplayer.ClientLevel level, int x, int z) {
        synchronized (ARRIVED) { ARRIVED.add(ChunkPos.asLong(x, z)); }
        GroundMap.arrived(level, x, z);
    }

    /** Glowing blocks in the tree. */
    public static int used() { return TREE.emitters; }
    /** Entries the tree takes (16 bytes each). */
    public static int entries() { return TREE.usedUnits; }
    static int rescans() { return rescans; }
    static double scanMsPerFrame() { return frames == 0 ? 0 : scanMsTotal / frames; }
    static double scanMsMax() { return scanMsMax; }
    static void resetStats() { frames = 0; scanMsTotal = scanMsMax = 0; rescans = 0; }

    /** Brings the tree and this frame slot's copy of it up to date. */
    static void update(int slot, ClientLevel level, int distance, double camX, double camZ, double originX, double originY, double originZ) {
        long t0 = System.nanoTime();
        if (recolour) {
            recolour = false;
            forget();
            STATE_COLOUR.clear();
            HeldLights.recolour();
            COLOUR_INDEX.clear();
            used = 0;
            RadianceCache.restart();
        }
        if (level != lastLevel) {
            forget();
            lastLevel = level;
        }
        if (level != null && ON) search(level, distance, (int) Math.floor(camX) >> 4, (int) Math.floor(camZ) >> 4, t0 + NANOS);
        TREE.commit();
        upload(slot, originX, originY, originZ);
        frames++;
        double ms = (System.nanoTime() - t0) / 1e6;
        scanMsTotal += ms;
        scanMsMax = Math.max(scanMsMax, ms);
    }

    static int version() { return TREE.version; }
    static long buffer(int slot) { return slots[slot].buffer; }
    static long bytes(int slot) { return slots[slot].bytes; }

    private static void upload(int slot, double originX, double originY, double originZ) {
        if (slot >= slots.length) {
            int had = slots.length;
            slots = Arrays.copyOf(slots, slot + 1);
            for (int i = had; i <= slot; i++) slots[i] = new Slot();
        }
        Slot s = slots[slot];
        long need = POOL_BYTES + TREE.words.length * 4L;
        if (s.bytes < need) {   // the slot's last frame is done: nothing reads the old one
            if (s.buffer != 0) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), s.buffer, s.allocation);
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), need, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, true);
            s.buffer = b[0]; s.allocation = b[1]; s.pointer = b[2];
            s.bytes = need;
            s.version = 0;
        }
        long p = s.pointer;
        MemoryUtil.memPutInt(p, TREE.rootAt);
        MemoryUtil.memPutInt(p + 4, TREE.rootCount);
        float reach = TraceQuality.reach();
        MemoryUtil.memPutFloat(p + 8, reach > 0 ? reach : 1e6f);
        HeldLights.update(lastLevel, originX, originY, originZ);
        MemoryUtil.memPutInt(p + 12, ON ? HeldLights.count() : 0);
        HeldLights.write(p + HELD_AT);
        MemoryUtil.memPutFloat(p + 16, wrap(originX));
        MemoryUtil.memPutFloat(p + 20, wrap(originY));
        MemoryUtil.memPutFloat(p + 24, wrap(originZ));
        MemoryUtil.memPutFloat(p + 28, POWER / 225f);
        if (s.version == TREE.version) return;
        for (int i = 0; i < COLOURS; i++) {
            MemoryUtil.memPutInt(p + 32 + 4L * i, colours[i]);
            MemoryUtil.memPutFloat(p + 32 + 4L * (COLOURS + i), TREE.colourPower[i]);
        }
        for (int page = 0, n = TREE.size() / LightTree.PAGE; page < n; page++) {
            if (TREE.pageVersion[page] <= s.version) continue;
            long at = p + POOL_BYTES + page * LightTree.PAGE * 4L;
            for (int i = 0; i < LightTree.PAGE; i++) MemoryUtil.memPutInt(at + 4L * i, TREE.words[page * LightTree.PAGE + i]);
        }
        s.version = TREE.version;
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), s.allocation, 0, s.bytes);
    }

    /** Held lights for the air: see HeldLights.writeAir. How many. */
    static int heldForAir(java.nio.ByteBuffer b, double[] eye) {
        if (!ON) return 0;
        float reach = TraceQuality.reach();
        HeldLights.writeAir(b, eye, POWER / 225f, reach > 0 ? reach : 1e6f);
        return HeldLights.count();
    }

    private static float wrap(double v) { return (float) (v - Math.floor(v / LightTree.WRAP) * LightTree.WRAP); }

    // ---- finding the glowing blocks

    private static void search(ClientLevel level, int distance, int cx, int cz, long end) {
        int r = distance + 1;
        if (cx != lastX || cz != lastZ || r != lastR) {
            if (r != lastR) around = offsets(r);
            lastX = cx; lastZ = cz; lastR = r;
            cursor = quiet = 0;
            sort = true;
            COLUMNS.entrySet().removeIf(e -> {
                if (Math.abs(ChunkPos.getX(e.getKey()) - cx) <= r && Math.abs(ChunkPos.getZ(e.getKey()) - cz) <= r) return false;
                drop(e.getKey(), e.getValue());
                return true;
            });
        }
        List<Long> changed = List.of();
        synchronized (CHANGED) {
            if (!CHANGED.isEmpty()) {
                changed = new ArrayList<>(CHANGED);
                CHANGED.clear();
            }
        }
        for (long key : changed) {
            Column c = COLUMNS.get(ChunkPos.asLong(SectionPos.x(key), SectionPos.z(key)));
            if (c != null) section(level, c, SectionPos.y(key));
        }
        // chunks that arrived, nearest first
        synchronized (ARRIVED) {
            if (!ARRIVED.isEmpty()) {
                for (long key : ARRIVED) if (!waiting.contains(key)) waiting.add(key);
                ARRIVED.clear();
                sort = true;
            }
        }
        if (sort) {
            waiting.sort((a, b) -> Long.compare(distance(b, cx, cz), distance(a, cx, cz)));
            sort = false;
        }
        while (!waiting.isEmpty()) {
            column(level, waiting.removeLast(), r, cx, cz);
            if (System.nanoTime() > end) return;
        }
        // and a slow look around for chunks that left, or were there before anyone listened
        int side = around.length / 2;
        for (int i = 0; i < Math.min(quiet > side ? IDLE_LOOKS : LOOKS, side); i++) {
            if (cursor >= side) cursor = 0;
            int x = cx + around[2 * cursor], z = cz + around[2 * cursor + 1];
            cursor++;
            Column c = COLUMNS.get(ChunkPos.asLong(x, z));
            LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (c == null ? chunk == null : c.chunk == chunk) { quiet++; continue; }
            quiet = 0;
            column(level, ChunkPos.asLong(x, z), r, cx, cz);
            if (System.nanoTime() > end) return;
        }
    }

    private static long distance(long key, int cx, int cz) {
        long x = ChunkPos.getX(key) - cx, z = ChunkPos.getZ(key) - cz;
        return x * x + z * z;
    }

    /** Searches a chunk from top to bottom, or drops it when it is gone. */
    private static void column(ClientLevel level, long key, int r, int cx, int cz) {
        int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
        Column c = COLUMNS.remove(key);
        if (c != null) drop(key, c);
        if (Math.abs(x - cx) > r || Math.abs(z - cz) > r) return;
        LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
        if (chunk == null) return;
        c = new Column(chunk);
        COLUMNS.put(key, c);
        for (int s = 0; s < chunk.getSectionsCount(); s++) section(level, c, level.getSectionYFromSectionIndex(s));
        for (int n = 0; n < 4; n++) {   // neighbours that had to guess what is on this side of their border
            Column o = COLUMNS.get(ChunkPos.asLong(x + (n == 0 ? 1 : n == 1 ? -1 : 0), z + (n == 2 ? 1 : n == 3 ? -1 : 0)));
            if (o != null && !o.open.isEmpty()) for (int sy : new ArrayList<>(o.open)) section(level, o, sy);
        }
    }

    private static int[] offsets(int r) {
        List<int[]> l = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) l.add(new int[]{x, z});
        l.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        int[] out = new int[2 * l.size()];
        for (int i = 0; i < l.size(); i++) { out[2 * i] = l.get(i)[0]; out[2 * i + 1] = l.get(i)[1]; }
        return out;
    }

    private static void drop(long key, Column c) {
        for (int sy : c.lit) TREE.set(ChunkPos.getX(key), sy, ChunkPos.getZ(key), new int[0]);
    }

    private static void section(ClientLevel level, Column c, int sy) {
        int idx = level.getSectionIndexFromSectionY(sy), n = 0;
        if (idx < 0 || idx >= c.chunk.getSectionsCount()) return;
        LevelChunkSection section = c.chunk.getSection(idx);
        boolean open = false;
        if (!section.hasOnlyAir() && section.maybeHas(s -> net.vulkanmod.halcyon.material.Materials.light(s) > 0)) {
            rescans++;
            var data = section.getStates().data;
            Palette<BlockState> palette = data.palette();
            data.storage().unpack(IDS);
            int size = palette.getSize();
            byte[] what = size > KINDS.length ? null : KINDS;             // null: the game's own list of all blocks, asked block by block
            if (what != null) for (int i = 0; i < size; i++) { what[i] = kind(palette.valueFor(i)); TINTS[i] = 0; }
            for (int i = 0; i < 4096; i++) {                              // y, z, x
                int k = what != null ? what[IDS[i]] : kind(palette.valueFor(IDS[i]));
                if (k <= 1) continue;
                int x = i & 15, y = i >> 8, z = i >> 4 & 15;
                // inside the section the six around it are six numbers: most of a lake of lava is told by them
                if (what != null && x > 0 && x < 15 && y > 0 && y < 15 && z > 0 && z < 15) {
                    if (what[IDS[i + 256]] != 0 && what[IDS[i - 256]] != 0 && what[IDS[i + 1]] != 0 && what[IDS[i - 1]] != 0 && what[IDS[i + 16]] != 0 && what[IDS[i - 16]] != 0) continue;
                } else {
                    int hidden = buried(level, c, section, size, idx, x, y, z);
                    if (hidden == 1) continue;
                    open |= hidden == 2;
                }
                int tint;
                if (what == null) tint = colour(palette.valueFor(IDS[i]));
                else {
                    int id = IDS[i];
                    if (TINTS[id] == 0) TINTS[id] = colour(palette.valueFor(id)) + 1;
                    tint = TINTS[id] - 1;
                }
                found[n++] = LightTree.pack(x, y, z, k - 1, tint);
            }
        }
        if (open) c.open.add(sy);
        else c.open.remove(sy);
        if (n > 0) c.lit.add(sy);
        else if (!c.lit.remove(sy)) return;   // nothing there, nothing before
        TREE.set(c.chunk.getPos().x, sy, c.chunk.getPos().z, Arrays.copyOf(found, n));
    }

    /** 0: light passes; 1: closed; from 2 on its light level + 1. */
    private static byte kind(BlockState s) {
        int light = net.vulkanmod.halcyon.material.Materials.light(s);
        return (byte) (light > 0 ? Math.min(light, 15) + 1 : s.canOcclude() ? 1 : 0);
    }

    /** 1: a glowing or solid block on all six sides, so it can not be seen. 2: it would be, but for a chunk that is not loaded. 0: seen. */
    private static int buried(ClientLevel level, Column c, LevelChunkSection section, int size, int idx, int x, int y, int z) {
        boolean unknown = false;
        for (int d = 0; d < 6; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), ny = y + (d == 2 ? 1 : d == 3 ? -1 : 0), nz = z + (d == 4 ? 1 : d == 5 ? -1 : 0);
            LevelChunkSection s = section;
            if (ny < 0 || ny > 15) {
                int i = idx + (ny < 0 ? -1 : 1);
                if (i < 0) continue;   // the bottom of the world
                if (i >= c.chunk.getSectionsCount()) return 0;
                s = c.chunk.getSection(i);
            } else if (nx < 0 || nx > 15 || nz < 0 || nz > 15) {
                LevelChunk o = (LevelChunk) level.getChunkSource().getChunk(c.chunk.getPos().x + (nx >> 4), c.chunk.getPos().z + (nz >> 4), ChunkStatus.FULL, false);
                if (o == null) { unknown = true; continue; }
                s = o.getSection(idx);
            }
            if (s == section && size <= KINDS.length) {
                if (KINDS[IDS[(ny << 4 | nz) << 4 | nx]] == 0) return 0;
            } else if (kind(s.getBlockState(nx & 15, ny & 15, nz & 15)) == 0) return 0;
        }
        return unknown ? 2 : 1;
    }

    private static int colour(BlockState s) {
        return STATE_COLOUR.computeIfAbsent(s, k -> {
            int rgb = LampColour.of(k);
            Integer i = COLOUR_INDEX.get(rgb);
            if (i == null) {
                if (used < COLOURS) {
                    i = used++;
                    colours[i] = rgb;
                    TREE.colour(i, rgb);
                } else i = nearest(rgb);   // the table is full
                COLOUR_INDEX.put(rgb, i);
            }
            return i;
        });
    }

    private static int nearest(int rgb) {
        int best = 0, least = Integer.MAX_VALUE;
        for (int i = 0; i < COLOURS; i++) {
            int r = (colours[i] >> 16 & 255) - (rgb >> 16 & 255), g = (colours[i] >> 8 & 255) - (rgb >> 8 & 255), b = (colours[i] & 255) - (rgb & 255);
            if (r * r + g * g + b * b < least) { least = r * r + g * g + b * b; best = i; }
        }
        return best;
    }

    /** What lamps look like may have changed (resource packs): every chunk is searched again. */
    public static void recolour() { recolour = true; }

    private static void forget() {
        TREE.clear();
        COLUMNS.clear();
        synchronized (CHANGED) { CHANGED.clear(); }
        waiting.clear();
        lastR = -1;
    }

    static void clear() {
        forget();
        lastLevel = null;
        for (Slot s : slots) if (s.buffer != 0) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), s.buffer, s.allocation);
        slots = new Slot[0];
    }

    /** A door, trapdoor or gate opened or closed. */
    private static boolean opened(BlockState before, BlockState after) {
        var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        return before.hasProperty(open) && after.hasProperty(open) && before.getValue(open) != after.getValue(open);
    }
}
