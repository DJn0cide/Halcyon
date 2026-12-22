package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LightGridTest {
    /** Every cluster that reaches a point is in that point's cell, and the cell lists them in ascending order. */
    @Test
    void cellsHoldEveryClusterThatReachesThem() {
        Random random = new Random(7);
        int n = 200;
        float[] s = new float[4 * n];
        for (int i = 0; i < n; i++) {
            for (int a = 0; a < 3; a++) s[4 * i + a] = random.nextFloat() * 128 - 64;
            s[4 * i + 3] = 6 + random.nextFloat() * 16;
        }
        LightGrid g = new LightGrid();
        assertTrue(g.build(s, n));
        for (int t = 0; t < 20000; t++) {
            float x = random.nextFloat() * 200 - 100, y = random.nextFloat() * 200 - 100, z = random.nextFloat() * 200 - 100;
            int cx = (int) Math.floor((x - g.originX) / g.cell), cy = (int) Math.floor((y - g.originY) / g.cell),
                    cz = (int) Math.floor((z - g.originZ) / g.cell);
            boolean inside = cx >= 0 && cy >= 0 && cz >= 0 && cx < g.dimX && cy < g.dimY && cz < g.dimZ;
            int e = inside ? g.cells[cx + g.dimX * (cy + g.dimY * cz)] : 0;
            int first = e >>> 10, count = e & 1023;
            for (int k = 1; k < count; k++) assertTrue(g.indices[first + k] > g.indices[first + k - 1]);
            for (int i = 0; i < n; i++) {
                double d = Math.sqrt(Math.pow(x - s[4 * i], 2) + Math.pow(y - s[4 * i + 1], 2) + Math.pow(z - s[4 * i + 2], 2));
                if (d >= s[4 * i + 3]) continue;
                boolean found = false;
                for (int k = 0; k < count; k++) found |= g.indices[first + k] == i;
                assertTrue(found, "cluster " + i + " reaches a point whose cell does not list it");
            }
        }
    }
}
