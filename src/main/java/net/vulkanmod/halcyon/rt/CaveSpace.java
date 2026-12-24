package net.vulkanmod.halcyon.rt;

import java.util.Arrays;

/** What a tile of caves has in place of the table of highest blocks and of the lamps' light per column: open space to cross in one step, and light in a grid. */
final class CaveSpace {
    private static final int N = FarLayout.N, COLUMNS = FarLayout.COLUMNS;
    /** Places of light: 9 x 9 at the corners of squares of 8 columns, 101 above each other, 20 blocks apart. */
    static final int ACROSS = 9, UP = 101, RISE = 20;
    /** Blocks light goes: from the floor of a hall to its roof. Never beyond the tiles that are asked ({@link #around}): at a border both sides must know the same lamps. */
    private static final int REACH = 128;
    /** Is the middle column of a square of 8 x 8 open, for each 8 blocks of height. */
    private static final int ROWS = 260, LONGS = 5;

    private CaveSpace() {}

    /** How many tiles to every side a tile's light depends on. */
    static int around(int level) { return com.farfield.core.FarTile.plain(level) == 0 ? 2 : 1; }

    /**
     * For squares of 2, 4 .. 32 columns, in the order of FarLayout's table: the two highest slabs in which all their columns are open, lowest block and the one
     * above the highest, 16 bits each.
     */
    static int[] slabs(int[] run, int[] start) {
        int[] out = new int[FarLayout.HEIGHT_WORDS];
        int[] a = new int[256], b = new int[256];
        for (int s = 0; s < COLUMNS / 4; s++) {
            int x = 2 * even(s), z = 2 * even(s >> 1), n = 0;
            for (int j = 0; j < 4; j++) {
                int c = (z + (j >> 1)) * N + x + (j & 1), m = 0;
                for (int k = start[c + 1] - 1; k >= start[c]; k--)          // from below
                    if (run[k] >>> 12 == 0 && k + 1 < start[c + 1]) { b[m++] = run[k + 1] & 4095; b[m++] = run[k] & 4095; }
                if (j == 0) { System.arraycopy(b, 0, a, 0, m); n = m; } else n = both(a, n, b, m);
            }
            keep(a, n, out, 2 * s);
        }
        for (int size = COLUMNS / 16, from = 0, at = COLUMNS / 4; size >= 4; from = at, at += size, size /= 4) for (int s = 0; s < size; s++) {
            int n = 0;
            for (int j = 0; j < 4; j++) {
                int m = 0;
                for (int i = 0; i < 2; i++) { int w = out[2 * (from + 4 * s + j) + i]; if (w != 0) { b[m++] = w & 0xFFFF; b[m++] = w >>> 16; } }
                if (j == 0) { System.arraycopy(b, 0, a, 0, m); n = m; } else n = both(a, n, b, m);
            }
            keep(a, n, out, 2 * (at + s));
        }
        return out;
    }

    /** What is open in both lists (pairs from below), left in a. */
    private static int both(int[] a, int n, int[] b, int m) {
        int[] r = new int[Math.min(256, n + m)];
        int c = 0;
        for (int i = 0, j = 0; i < n && j < m; ) {
            int lo = Math.max(a[i], b[j]), hi = Math.min(a[i + 1], b[j + 1]);
            if (lo < hi) { r[c++] = lo; r[c++] = hi; }
            if (a[i + 1] < b[j + 1]) i += 2; else j += 2;
        }
        System.arraycopy(r, 0, a, 0, c);
        return c;
    }

    private static void keep(int[] a, int n, int[] out, int at) {
        int first = -1, second = -1;
        for (int i = 0; i < n; i += 2) {
            int h = a[i + 1] - a[i];
            if (first < 0 || h > a[first + 1] - a[first]) { second = first; first = i; } else if (second < 0 || h > a[second + 1] - a[second]) second = i;
        }
        // the lower one first: tiles that arrive in order from below pack no better otherwise, and tests can compare them
        if (second >= 0 && second < first) { int t = first; first = second; second = t; }
        out[at] = first < 0 ? 0 : a[first] | a[first + 1] << 16;
        out[at + 1] = second < 0 ? 0 : a[second] | a[second + 1] << 16;
    }

    private static int even(int v) { v &= 0x5555; v = (v | v >> 1) & 0x3333; v = (v | v >> 2) & 0x0F0F; return (v | v >> 4) & 0xFF; }

    static long[] open(int[] run, int[] start) {
        long[] o = new long[64 * LONGS];
        for (int q = 0; q < 64; q++) {
            int c = ((q >> 3) * 8 + 4) * N + (q & 7) * 8 + 4;
            for (int k = start[c]; k + 1 < start[c + 1]; k++) if (run[k] >>> 12 == 0)
                for (int r = Math.max(0, (run[k + 1] & 4095) + 3 >> 3); r < ROWS && r * 8 + 4 < (run[k] & 4095); r++) o[q * LONGS + (r >> 6)] |= 1L << r;
        }
        return o;
    }

    /** x, z in squares from the corner of the first of side x side tiles, y in blocks. A tile that is not there is rock. */
    private static boolean isOpen(long[][] open, int side, int x, int y, int z) {
        if (x < 0 || z < 0 || x >= 8 * side || z >= 8 * side || y < 0) return false;
        long[] o = open[(z >> 3) * side + (x >> 3)];
        int r = y >> 3;
        return o != null && r < ROWS && (o[((z & 7) * 8 + (x & 7)) * LONGS + (r >> 6)] >>> r & 1) != 0;
    }

    /**
     * The light at every place of the grid, colour (3 x 8 bits, the strongest 255) and strength (8 bits, as {@link FarLamps#light}); 0 where there is rock.
     * Light goes straight, and not through rock. Null when it is dark everywhere.
     *
     * @param lamps, open of 3 x 3 or 5 x 5 tiles ({@link #around}), the tile itself in the middle; null where there is none
     */
    static int[] light(int[][] lamps, long[][] open, int level) {
        level = com.farfield.core.FarTile.plain(level);
        int side = 2 * around(level) + 1, squares = 8 * side, first = 8 * around(level);
        int wide = 8 << level;                                       // blocks a square
        float[] g = new float[squares * squares * UP * 4], high = new float[squares * squares * UP];
        boolean any = false;
        for (int t = 0; t < side * side; t++) if (lamps[t] != null) for (int i = 0; i < lamps[t].length; i += 2) {
            int at = lamps[t][i], c = lamps[t][i + 1], y = at >>> 12, l = c >>> 24;
            int q = (Math.min(y / RISE, UP - 1) * squares + t / side * 8 + (at >> 9 & 7)) * squares + t % side * 8 + (at >> 3 & 7);
            float p = l * l / 225f / 255f;
            g[4 * q] += p * (c >> 16 & 255); g[4 * q + 1] += p * (c >> 8 & 255); g[4 * q + 2] += p * (c & 255); g[4 * q + 3] += p; high[q] += p * y;
            any = true;
        }
        if (!any) return null;
        int n = 0;
        float[] s = new float[6 * 256];
        for (int q = 0; q < high.length; q++) if (g[4 * q + 3] > 0) {
            if (6 * n + 6 > s.length) s = Arrays.copyOf(s, 2 * s.length);
            s[6 * n] = (q % squares + 0.5f) * wide; s[6 * n + 1] = high[q] / g[4 * q + 3]; s[6 * n + 2] = (q / squares % squares + 0.5f) * wide;
            for (int i = 0; i < 3; i++) s[6 * n + 3 + i] = g[4 * q + i] * (1 << 2 * level);          // a wide column stands for as many lamps as columns
            n++;
        }
        int[] out = new int[FarLamps.WORDS];
        float far = 1f / (REACH * REACH), soft = 0.5f * wide * wide;
        boolean lit = false;
        for (int j = 0; j < UP; j++) for (int k = 0; k < ACROSS; k++) for (int i = 0; i < ACROSS; i++) {
            int y = j * RISE, from = -1;
            for (int b = 0; b < 4 && from < 0; b++) for (int up = 0; up < 3; up++) if (isOpen(open, side, first - 1 + i + (b & 1), y + (up == 0 ? 0 : up == 1 ? 8 : -8), first - 1 + k + (b >> 1))) { from = b << 2 | up; break; }
            if (from < 0) continue;
            float px = (first - 0.5f + i + (from >> 2 & 1)) * wide, pz = (first - 0.5f + k + (from >> 3)) * wide, py = y + ((from & 3) == 0 ? 0 : (from & 3) == 1 ? 8 : -8);
            float cr = 0, cg = 0, cb = 0;
            for (int l = 0; l < n; l++) {
                float dx = s[6 * l] - px, dy = s[6 * l + 1] - py, dz = s[6 * l + 2] - pz, d2 = dx * dx + dy * dy + dz * dz, q = d2 * far;
                if (q >= 1) continue;
                float seen = seen(open, side, px, py, pz, dx, dy, dz, d2, wide);
                if (seen == 0) continue;
                float win = 1 - q * q, w = seen * win * win / (d2 + soft);
                cr += w * s[6 * l + 3]; cg += w * s[6 * l + 4]; cb += w * s[6 * l + 5];
            }
            float most = Math.max(cr, Math.max(cg, cb));
            int e = most <= 0 ? 1 : Math.clamp((int) Math.round((Math.log(most) / Math.log(2) + 20) * 8), 1, 255);
            lit |= e > 1;
            out[(j * ACROSS + k) * ACROSS + i] = e << 24 | (most <= 0 ? 0 : Math.round(cr / most * 255) << 16 | Math.round(cg / most * 255) << 8 | Math.round(cb / most * 255));
        }
        return lit ? out : null;
    }

    /** One look a square or 16 blocks of height, without the ends: they lie in walls, floors and roofs. */
    private static float seen(long[][] open, int side, float x, float y, float z, float dx, float dy, float dz, float d2, int wide) {
        int looks = Math.min(12, (int) (Math.sqrt(d2) / Math.min(wide, 16))), shut = 0;
        for (int i = 1; i < looks; i++) {
            float t = (float) i / looks;
            if (!isOpen(open, side, (int) ((x + t * dx) / wide), (int) (y + t * dy), (int) ((z + t * dz) / wide)) && ++shut > 1) return 0;
        }
        return shut == 0 ? 1 : 0.4f;
    }
}
