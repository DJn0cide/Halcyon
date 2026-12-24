package net.vulkanmod.halcyon.rt;

/**
 * What the lamps of far land throw on the columns around them, worked out once per tile and kept for each column (farLamps in farlight.glsl). Nothing
 * stands in the way of this light: a lamp under a roof is left out instead ({@link FarLayout}). Distances count in columns of the tile's level.
 */
final class FarLamps {
    static final int N = FarLayout.N, WORDS = 2 * FarLayout.COLUMNS;
    /** More than this many in a tile are taken together in squares of 4 or 8 columns: lava. */
    private static final int MANY = 256;

    private FarLamps() {}

    /** A lamp is two ints: column (6 + 6 bits), height above the floor (12); its colour and level as {@link FarLayout.Look#lamp}. */
    static int place(int x, int z, int y) { return x | z << 6 | y << 12; }

    /** In a world without a sky lamps are all the light there is: seas of lava are to reach the walls around them. */
    static int reach(int level, boolean roofed) { return Math.max(roofed ? 8 : 4, (int) Math.round((roofed ? 32 : 20) / Math.sqrt(1 << level))); }

    static int[] light(int[][] around, int level) { return light(around, level, false); }

    /**
     * @param around the lamps of the tile and its neighbours, 3 x 3, the tile itself in the middle; null where there are none
     * @return two words a column in Morton order: colour (3 x 8 bits, the strongest 255) and strength (8 bits, eighths of a doubling from 2^-20);
     *         the lamps' height (12 bits) and how far away they are, squared, in eighths. Null when all is dark.
     */
    static int[] light(int[][] around, int level, boolean roofed) {
        int reach = reach(level, roofed);
        float[] sum = new float[FarLayout.COLUMNS * 5];
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            if (around[i] == null) continue;
            int ox = (i % 3 - 1) * N, oz = (i / 3 - 1) * N;
            float[] lamps = together(around[i]);
            for (int l = 0; l < lamps.length; l += 6) any |= add(sum, lamps, l, ox + lamps[l], oz + lamps[l + 1], reach, 1f / (1 << level));
        }
        if (!any) return null;
        int[] out = new int[WORDS];
        for (int c = 0; c < FarLayout.COLUMNS; c++) {
            float r = sum[c * 5], g = sum[c * 5 + 1], b = sum[c * 5 + 2], most = Math.max(r, Math.max(g, b));
            int e = most <= 0 ? 0 : (int) Math.round((Math.log(most) / Math.log(2) + 20) * 8);
            if (e <= 0) continue;
            int at = 2 * FarLayout.morton(c & 63, c >> 6);
            out[at] = Math.round(r / most * 255) << 16 | Math.round(g / most * 255) << 8 | Math.round(b / most * 255) | Math.min(e, 255) << 24;
            out[at + 1] = Math.round(sum[c * 5 + 3] / most) | Math.round(sum[c * 5 + 4] / most * 8) << 12;
        }
        return out;
    }

    private static boolean add(float[] sum, float[] lamps, int l, float x, float z, int reach, float power) {
        int x0 = Math.max(0, (int) Math.ceil(x - reach)), x1 = Math.min(N - 1, (int) Math.floor(x + reach));
        int z0 = Math.max(0, (int) Math.ceil(z - reach)), z1 = Math.min(N - 1, (int) Math.floor(z + reach));
        float r = lamps[l + 3], g = lamps[l + 4], b = lamps[l + 5], most = Math.max(r, Math.max(g, b)), far = 1f / (reach * reach);
        if (x0 > x1 || z0 > z1 || most <= 0) return false;
        for (int cz = z0; cz <= z1; cz++) for (int cx = x0; cx <= x1; cx++) {
            float d2 = (cx - x) * (cx - x) + (cz - z) * (cz - z), q = d2 * far;
            if (q >= 1) continue;
            float win = 1 - q * q, near = d2 + 0.6f, w = power * win * win / near;
            int c = (cz * N + cx) * 5;
            sum[c] += r * w; sum[c + 1] += g * w; sum[c + 2] += b * w;
            sum[c + 3] += most * w * lamps[l + 2];
            sum[c + 4] += most * w * near;
        }
        return true;
    }

    /** x, z, height, red, green, blue of each. */
    private static float[] together(int[] lamps) {
        int n = lamps.length / 2, shift = n <= MANY ? 0 : n <= 4 * MANY ? 2 : 3, wide = N >> shift;
        float[] out = new float[6 * (shift == 0 ? n : wide * wide)];
        float[] weight = shift == 0 ? null : new float[wide * wide];
        for (int i = 0; i < n; i++) {
            int at = lamps[2 * i], c = lamps[2 * i + 1], x = at & 63, z = at >> 6 & 63, level = c >>> 24;
            float p = level * level / 225f, r = p * (c >> 16 & 255) / 255f, g = p * (c >> 8 & 255) / 255f, b = p * (c & 255) / 255f;
            int o = shift == 0 ? i : (z >> shift) * wide + (x >> shift);
            float w = 1;
            if (weight != null) { w = Math.max(r, Math.max(g, b)); weight[o] += w; }
            out[o * 6] += w * x; out[o * 6 + 1] += w * z; out[o * 6 + 2] += w * (at >>> 12);
            out[o * 6 + 3] += r; out[o * 6 + 4] += g; out[o * 6 + 5] += b;
        }
        if (weight != null) for (int o = 0; o < weight.length; o++) if (weight[o] > 0) for (int j = 0; j < 3; j++) out[o * 6 + j] /= weight[o];
        return out;
    }
}
