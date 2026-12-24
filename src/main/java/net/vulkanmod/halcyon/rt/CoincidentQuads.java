package net.vulkanmod.halcyon.rt;

import org.lwjgl.system.MemoryUtil;

/**
 * Takes layers of a mob apart that are drawn at the very same place. The game draws a villager's skin, clothes and trade one over the other with the same
 * model; the raster keeps the last one drawn, but a ray that meets several surfaces at one distance gets any of them, so the clothes flickered. Each quad
 * whose four corners were already drawn this frame is moved out along its face by {@link #STEP} per layer: the last one drawn is the outermost, as in the game.
 */
final class CoincidentQuads {
    /** Blocks between two layers: far above the rounding of positions a few hundred blocks away, far too small to see. */
    static final float STEP = 1f / 2048f;
    private static final int VERTEX = EntityCapture.VERTEX;

    private long[] keys = new long[1 << 12];
    private int[] stamps = new int[1 << 12], layers = new int[1 << 12];
    private int stamp = 1, used;

    /** Forgets the last frame's quads. */
    void clear() {
        stamp++;
        used = 0;
    }

    /** Looks at {@code quads} quads of {@link EntityCapture}'s vertices from {@code at} on and moves those drawn on top of an earlier one. */
    void part(long at, int quads) {
        for (int q = 0; q < quads; q++, at += 4L * VERTEX) {
            int below = count(key(at));
            if (below > 0) lift(at, below * STEP);
        }
    }

    /** The same for the same four corners in any order (a flat part is drawn from both sides), from their exact bits. */
    private static long key(long quad) {
        long sum = 0;
        for (int i = 0; i < 4; i++) {
            long v = quad + (long) i * VERTEX;
            long h = MemoryUtil.memGetInt(v) * 0x9E3779B97F4A7C15L + MemoryUtil.memGetInt(v + 4);
            h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L + MemoryUtil.memGetInt(v + 8);
            h = (h ^ h >>> 32) * 0x94D049BB133111EBL;
            sum += h ^ h >>> 31;
        }
        return sum;
    }

    /** How many quads with this key came before, this one then counted. */
    private int count(long key) {
        if (used * 2 >= keys.length) grow();
        int slot = slot(key);
        if (stamps[slot] == stamp) return ++layers[slot];
        stamps[slot] = stamp;
        keys[slot] = key;
        layers[slot] = 0;
        used++;
        return 0;
    }

    private int slot(long key) {
        int mask = keys.length - 1, slot = (int) (key ^ key >>> 32) & mask;
        while (stamps[slot] == stamp && keys[slot] != key) slot = slot + 1 & mask;
        return slot;
    }

    private void grow() {
        long[] k = keys;
        int[] s = stamps, l = layers;
        int now = stamp;
        keys = new long[k.length * 2];
        stamps = new int[k.length * 2];
        layers = new int[k.length * 2];
        for (int i = 0; i < k.length; i++) {
            if (s[i] != now) continue;
            int slot = slot(k[i]);
            keys[slot] = k[i];
            stamps[slot] = now;
            layers[slot] = l[i];
        }
    }

    /** Moves a quad along its face normal: the cross product of its diagonals, which points out of the side it is drawn for. */
    private static void lift(long quad, float by) {
        long a = quad, b = quad + VERTEX, c = quad + 2L * VERTEX, d = quad + 3L * VERTEX;
        float ux = x(c, 0) - x(a, 0), uy = x(c, 4) - x(a, 4), uz = x(c, 8) - x(a, 8);
        float vx = x(d, 0) - x(b, 0), vy = x(d, 4) - x(b, 4), vz = x(d, 8) - x(b, 8);
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(len > 1e-9f)) return;
        by /= len;
        for (int i = 0; i < 4; i++) {
            long p = quad + (long) i * VERTEX;
            MemoryUtil.memPutFloat(p, x(p, 0) + nx * by);
            MemoryUtil.memPutFloat(p + 4, x(p, 4) + ny * by);
            MemoryUtil.memPutFloat(p + 8, x(p, 8) + nz * by);
        }
    }

    private static float x(long vertex, int offset) { return MemoryUtil.memGetFloat(vertex + offset); }
}
