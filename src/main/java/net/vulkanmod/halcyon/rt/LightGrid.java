package net.vulkanmod.halcyon.rt;

/**
 * Which cluster lights can reach each cell of a grid around them, so a shaded point looks at the few near it and not the whole list
 * (docs/plans/M4/optimise.md). A cell lists every cluster whose reach sphere touches it, in list order, so the shader's weighted pick
 * comes out as it would over the full list. The grid covers all reach spheres: outside it no block light arrives. Pure arithmetic.
 */
final class LightGrid {
    static final int MAX_DIM = 32, MAX_CELLS = MAX_DIM * MAX_DIM * MAX_DIM, MAX_INDICES = 131072, MAX_PER_CELL = 1023;
    private static final float CELL = 8f;

    float originX, originY, originZ, cell;
    int dimX, dimY, dimZ;
    /** Per cell: first index << 10 | count. */
    final int[] cells = new int[MAX_CELLS];
    final int[] indices = new int[MAX_INDICES];
    private final int[] count = new int[MAX_CELLS];

    /** spheres: x, y, z, reach of n clusters. False when the lists do not fit (the shader then loops over all). */
    boolean build(float[] spheres, int n) {
        dimX = dimY = dimZ = 0;
        cell = CELL;
        originX = originY = originZ = 0;
        if (n == 0) return true;
        float x0 = Float.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
        for (int i = 0; i < n; i++) {
            float x = spheres[4 * i], y = spheres[4 * i + 1], z = spheres[4 * i + 2], r = spheres[4 * i + 3];
            x0 = Math.min(x0, x - r);
            y0 = Math.min(y0, y - r);
            z0 = Math.min(z0, z - r);
            x1 = Math.max(x1, x + r);
            y1 = Math.max(y1, y + r);
            z1 = Math.max(z1, z + r);
        }
        cell = Math.max(CELL, Math.max(x1 - x0, Math.max(y1 - y0, z1 - z0)) / (MAX_DIM - 1));
        originX = x0;
        originY = y0;
        originZ = z0;
        dimX = Math.min(MAX_DIM, (int) ((x1 - x0) / cell) + 1);
        dimY = Math.min(MAX_DIM, (int) ((y1 - y0) / cell) + 1);
        dimZ = Math.min(MAX_DIM, (int) ((z1 - z0) / cell) + 1);
        int total = dimX * dimY * dimZ;
        java.util.Arrays.fill(count, 0, total, 0);
        visit(spheres, n, false);
        int start = 0;
        for (int c = 0; c < total; c++) {
            if (count[c] > MAX_PER_CELL || start + count[c] > MAX_INDICES) return false;
            cells[c] = start << 10 | count[c];
            start += count[c];
            count[c] = 0;
        }
        visit(spheres, n, true);
        return true;
    }

    private void visit(float[] spheres, int n, boolean fill) {
        for (int i = 0; i < n; i++) {
            float x = spheres[4 * i] - originX, y = spheres[4 * i + 1] - originY, z = spheres[4 * i + 2] - originZ, r = spheres[4 * i + 3];
            int ax = Math.max(0, (int) ((x - r) / cell)), bx = Math.min(dimX - 1, (int) ((x + r) / cell));
            int ay = Math.max(0, (int) ((y - r) / cell)), by = Math.min(dimY - 1, (int) ((y + r) / cell));
            int az = Math.max(0, (int) ((z - r) / cell)), bz = Math.min(dimZ - 1, (int) ((z + r) / cell));
            for (int cz = az; cz <= bz; cz++)
                for (int cy = ay; cy <= by; cy++)
                    for (int cx = ax; cx <= bx; cx++) {
                        float dx = out(x, cx), dy = out(y, cy), dz = out(z, cz);
                        if (dx * dx + dy * dy + dz * dz > r * r) continue;
                        int c = cx + dimX * (cy + dimY * cz);
                        if (fill) indices[(cells[c] >>> 10) + count[c]] = i;
                        count[c]++;
                    }
        }
    }

    /** How far v is outside cell index c on one axis. */
    private float out(float v, int c) {
        float lo = c * cell, hi = lo + cell;
        return v < lo ? lo - v : v > hi ? v - hi : 0f;
    }
}
