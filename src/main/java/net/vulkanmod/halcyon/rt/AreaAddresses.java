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
    private static int count;

    private AreaAddresses() {}

    public static synchronized int register() {
        if (count == handles.length) handles = Arrays.copyOf(handles, count * 2);
        return count++;
    }

    /** The area's vertex buffer is now this one (called on creation and on every reallocation). */
    public static synchronized void set(int area, long vkBuffer) {
        handles[area] = vkBuffer;
    }

    /** Copies the current device address of every area into dst (two ints each: low, high); returns the count. */
    public static synchronized int snapshot(java.nio.ByteBuffer dst, java.util.function.LongUnaryOperator addressOf) {
        int n = Math.min(count, dst.capacity() / 8);
        for (int i = 0; i < n; i++) dst.putLong(i * 8, handles[i] == 0 ? 0 : addressOf.applyAsLong(handles[i]));
        return n;
    }

    /** The area's current vertex buffer, 0 when freed. */
    static synchronized long handle(int area) { return area < count ? handles[area] : 0; }

    /** Number of areas ever registered (the table size the shader may index). */
    public static synchronized int count() { return count; }

    /** Shading-table encoding of "byte offset in an area's vertex buffer": high word has bit 31 set. */
    public static long encode(int area, long byteOffset) {
        return ((long) (area | 0x80000000) << 32) | (byteOffset & 0xFFFFFFFFL);
    }
}
