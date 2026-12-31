package net.vulkanmod.halcyon.rt;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;

import java.util.Arrays;

import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * The height of the ground (highest solid block, {@link CaveCut#ground}) of every column around the camera, for the shading pass: a ray that found
 * nothing brings sky light only when it ends above ground. Without it every ray stopped by "Bounced light distance", or that left the loaded
 * chunks through a cave, lit dark caves blue (docs/plans/M5/repairs.md, R2). One 16-bit number per column, wrapped around every SIZE blocks, so
 * walking rewrites only new chunks. Behind them the water of every column (WaterColumn), 32 bits each. All frames share the buffer: a number changes when a chunk arrives or its blocks do, and either value is fine.
 */
final class GroundMap {
    static final int SIZE = 1024, CHUNKS = SIZE / 16;
    static final long WATER_AT = SIZE * SIZE * 2L, BYTES = WATER_AT + SIZE * SIZE * 4L;
    /** Columns whose height is unknown count as open. */
    private static final short UNKNOWN = Short.MIN_VALUE;
    /** Chunks looked at per frame, and time for measuring new ones (about 20 us each). */
    private static final int LOOKS = 64;
    private static final long NANOS = 150_000;

    private static final LevelChunk[] HAVE = new LevelChunk[CHUNKS * CHUNKS];
    private static long buffer, allocation, pointer, address;
    private static int cursor;
    private static ClientLevel lastLevel;

    private GroundMap() {}

    static long buffer() {
        if (buffer == 0) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            buffer = b[0]; allocation = b[1]; pointer = b[2];
            address = AccelUtil.bufferAddress(Vulkan.getVkDevice(), buffer);
            clear();
        }
        return buffer;
    }

    /** Where a shader finds the water of the columns (waterWord). */
    static long waterAddress() { buffer(); return address + WATER_AT; }

    /** Blocks from the camera's chunk within which heights can be asked for. */
    static int reach(int renderDistance) { return Math.min(renderDistance, CHUNKS / 2 - 1) * 16; }

    /** Once per frame, render thread. Chunks up to two beyond the render distance can be drawn (as in FarPass): below them it is dark, too. */
    static void update(ClientLevel level, int renderDistance, double camX, double camZ) {
        buffer();
        if (level != lastLevel) {
            lastLevel = level;
            clear();
        }
        int r = Math.min(renderDistance + 2, CHUNKS / 2 - 1), side = 2 * r + 1, cx = (int) Math.floor(camX) >> 4, cz = (int) Math.floor(camZ) >> 4;
        long end = System.nanoTime() + NANOS;
        for (int i = 0; i < LOOKS; i++) {
            if (++cursor >= side * side) cursor = 0;
            int x = cx - r + cursor % side, z = cz - r + cursor / side, slot = slot(x, z);
            LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (HAVE[slot] == chunk) continue;
            write(x, z, chunk);
            HAVE[slot] = chunk;
            if (System.nanoTime() > end) return;
        }
    }

    /** A block changed there: measured again when it is next looked at. */
    static void forget(int chunkX, int chunkZ) { HAVE[slot(chunkX, chunkZ)] = null; }

    /** A chunk has just arrived: its water at once, before its first mesh is lit. Not known, the bed of the sea got full sun for some frames, and the radiance cache kept it for minutes. */
    static void arrived(ClientLevel level, int chunkX, int chunkZ) {
        forget(chunkX, chunkZ);
        if (level == null || !RtSupport.enabled()) return;
        buffer();
        if (level != lastLevel) {
            lastLevel = level;
            clear();
        }
        LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        if (chunk != null) water(chunkX, chunkZ, chunk);
    }

    static int slot(int chunkX, int chunkZ) { return (chunkZ & CHUNKS - 1) * CHUNKS + (chunkX & CHUNKS - 1); }

    /** Byte offset of a column's number; shade.comp's openSky reads the same place. */
    static long offset(int x, int z) { return ((z & SIZE - 1) * (long) SIZE + (x & SIZE - 1)) * 2; }

    private static void write(int chunkX, int chunkZ, LevelChunk chunk) {
        short[] ground = chunk == null ? null : CaveCut.heights(chunk);
        for (int z = 0; z < 16; z++) {
            long row = pointer + offset(chunkX << 4, (chunkZ << 4) + z);      // a chunk's row never wraps
            for (int x = 0; x < 16; x++) MemoryUtil.memPutShort(row + 2 * x, ground == null ? UNKNOWN : ground[z << 4 | x]);
        }
        water(chunkX, chunkZ, chunk);
    }

    private static void water(int chunkX, int chunkZ, LevelChunk chunk) {
        int[] water = chunk == null ? null : WaterColumn.of(chunk);
        int none = chunk == null ? WaterColumn.UNKNOWN : WaterColumn.NONE;
        for (int z = 0; z < 16; z++) {
            long row = pointer + WATER_AT + 2 * offset(chunkX << 4, (chunkZ << 4) + z);
            for (int x = 0; x < 16; x++) MemoryUtil.memPutInt(row + 4 * x, water == null ? none : water[z << 4 | x]);
        }
    }

    private static void clear() {
        Arrays.fill(HAVE, null);
        MemoryUtil.memSet(pointer + WATER_AT, 0xFF, BYTES - WATER_AT);
        for (long i = 0; i < WATER_AT; i += 2) MemoryUtil.memPutShort(pointer + i, UNKNOWN);
        cursor = 0;
    }

    static void close() {
        if (buffer == 0) return;
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer, allocation);
        buffer = 0;
        lastLevel = null;
        Arrays.fill(HAVE, null);
    }
}
