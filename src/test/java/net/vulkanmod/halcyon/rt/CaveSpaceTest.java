package net.vulkanmod.halcyon.rt;

import com.farfield.core.FarTile;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CaveSpaceTest {
    private static final FarLayout.Look LOOK = new FarLayout.Look() {
        @Override public int colour(int state, int[] tints) { return state; }
        @Override public int lamp(int colour) { return colour == 9 ? 0x0FFFFFFF : 0; }
    };

    /** One hall that bends up and down, with smaller caves under it; a lamp under its roof every 16 columns. */
    private static FarTile caves(int level) {
        var b = new FarTile.Builder().begin();
        Random r = new Random(5);
        for (int c = 0; c < FarTile.COLUMNS; c++) {
            int x = c & 63, z = c >> 6, floor = 300 + (int) (12 * Math.sin(x / 9.0) + 8 * Math.cos(z / 7.0)), low = 100 + r.nextInt(3);
            if (c == 0) b.tints(0, 0, 0, 0);
            b.run(c, 0, low, 1);
            b.run(c, low + 5 + r.nextInt(9), floor, 2);
            boolean lamp = (x & 15) == 8 && (z & 15) == 8;
            if (lamp) b.run(c, floor + 78, floor + 80, 9);
            b.run(c, floor + 80, 2000, 1);
        }
        return b.build(FarTile.CAVES + level, 0, 0);
    }

    @Test void aSlabIsOpenInAllItsColumns() {
        FarTile t = caves(0);
        FarLayout f = new FarLayout(t, 0, LOOK);
        int found = 0;
        for (int m = 1, from = 0; m <= 5; from += 4096 >> 2 * m, m++) for (int s = 0; s < 4096 >> 2 * m; s++) for (int i = 0; i < 2; i++) {
            int w = f.heights[2 * (from + s) + i], lo = w & 0xFFFF, hi = w >>> 16;
            if (w == 0) continue;
            found++;
            assertTrue(lo < hi);
            for (int c = 0; c < FarTile.COLUMNS; c++) {
                if (FarLayout.morton(c & 63, c >> 6) >> 2 * m != s) continue;
                for (int k = t.start[c]; k < t.start[c + 1]; k++) assertTrue(t.top[k] <= lo || t.bottom[k] >= hi, "rock in slab " + s + " of size " + (1 << m));
            }
        }
        assertTrue(found > 1364, "the hall is open at every size: " + found);
    }

    @Test void lightStaysInItsHall() {
        FarLayout f = new FarLayout(caves(0), 0, LOOK);
        assertNotNull(f.lamps);
        int[][] lamps = new int[25][];
        long[][] open = new long[25][];
        for (int i = 0; i < 25; i++) { lamps[i] = f.lamps; open[i] = f.open; }
        int[] light = CaveSpace.light(lamps, open, 8);
        int middle = 4 * 9 + 4;
        assertTrue(light[17 * 81 + middle] >>> 24 > 100, "in the hall, at 340");
        assertEquals(0, light[10 * 81 + middle], "rock at 200");
        assertEquals(1, light[5 * 81 + middle] >>> 24, "the low cave is dark");
        assertNull(CaveSpace.light(new int[25][], open, 8));
    }
}
