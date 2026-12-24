package net.vulkanmod.halcyon.rt;

import java.util.Arrays;

/**
 * Stable identity for chunk vertex buffers (docs/plans/M2/gbuffer.md, "Vertex addresses").
 *
 * A chunk area's vertex buffer is replaced when it grows (AreaBuffer.reallocate copies it to a bigger one at the same
 * offsets and frees the old one). The primary pass reads vertices live from those buffers, so the shading table stores
 * (area number, byte offset), never a device address, and the pass looks the address up in a table made each frame
 * from the area's current buffer.
 */
public final class AreaAddresses {
    private static long[] handles = new long[256];     // current VkBuffer of each area, 0 when freed
    private static long[] addresses = new long[256];   // device address of each, 0: not asked since the buffer was set
    private static int count;
    private static int[] idle = new int[64], gone = new int[64];   // numbers to hand out again; freed ones a structure may still use
    private static int idleCount, goneCount;

    private AreaAddresses() {}

    public static synchronized int register() {
        if (idleCount > 0) return idle[--idleCount];
        if (count == handles.length) {
            handles = Arrays.copyOf(handles, count * 2);
            addresses = Arrays.copyOf(addresses, count * 2);
        }
        return count++;
    }

    /** The area's vertex buffer is now this one (called on creation and on every reallocation). */
    public static synchronized void set(int area, long vkBuffer) {
        handles[area] = vkBuffer;
        addresses[area] = 0;       // also when the handle is the same again: it may be another buffer
    }

    /** The area's buffer is gone for good; its number is handed out again after recycle(). */
    public static synchronized void free(int area) {
        handles[area] = addresses[area] = 0;
        if (goneCount == gone.length) gone = Arrays.copyOf(gone, goneCount * 2);
        gone[goneCount++] = area;
    }

    /** Hands out again the freed numbers no structure uses any more, so a long flight does not fill the shader's table. */
    static synchronized void recycle(java.util.function.IntPredicate held) {
        int kept = 0;
        for (int i = 0; i < goneCount; i++) {
            if (held.test(gone[i])) {
                gone[kept++] = gone[i];
                continue;
            }
            if (idleCount == idle.length) idle = Arrays.copyOf(idle, idleCount * 2);
            idle[idleCount++] = gone[i];
        }
        goneCount = kept;
    }

    /** Copies the current device address of every area into dst (two ints each: low, high); returns the count. */
    public static synchronized int snapshot(java.nio.ByteBuffer dst, java.util.function.LongUnaryOperator addressOf) {
        int n = Math.min(count, dst.capacity() / 8);
        for (int i = 0; i < n; i++) {
            if (addresses[i] == 0 && handles[i] != 0) addresses[i] = addressOf.applyAsLong(handles[i]);
            dst.putLong(i * 8, addresses[i]);
        }
        return n;
    }

    /** The area's current vertex buffer, 0 when freed. */
    static synchronized long handle(int area) { return area < count ? handles[area] : 0; }

    /** The highest number of areas there were at once, about (the table size the shader may index). */
    public static synchronized int count() { return count; }

    /** Shading-table encoding of "byte offset in an area's vertex buffer": high word has bit 31 set. */
    public static long encode(int area, long byteOffset) {
        return ((long) (area | 0x80000000) << 32) | (byteOffset & 0xFFFFFFFFL);
    }
}
