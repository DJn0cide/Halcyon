package net.vulkanmod.halcyon.rt;

import com.farfield.core.FarTile;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** FarLayout and RunPool: what the shader reads of a far tile is the tile. */
class FarLayoutTest {
    private static final int FLOOR = -512;

    private static FarTile tile(Random r, int[][] top) {
        var b = new FarTile.Builder().begin();
        for (int c = 0; c < 4096; c++) {
            int y = 60 + r.nextInt(30);
            b.tints(c, 0, 0, 0);
            b.run(c, FLOOR, y - 3, 1);
            b.run(c, y - 3, y, 2);
            top[c & 63][c >> 6] = y;
            if (r.nextInt(4) == 0) { b.run(c, y + 5, y + 9, 3); top[c & 63][c >> 6] = y + 9; }      // a crown over air
        }
        return b.build(2, 5, -7);
    }

    /** The colour at a height as the shader finds it. */
    private static int at(FarLayout f, int x, int z, int y) {
        int w = f.columns[FarLayout.morton(x, z)], n = w >>> 20, r = w & 0xFFFFF, colour = 0;
        for (int i = 0; i < n; i++) if ((f.runs[r + i] & 4095) + FLOOR > y) colour = f.runs[r + i] >>> 12;
        return colour;
    }

    @Test void whatCanBeSeenIsKept() {
        int[][] top = new int[64][64];
        FarTile t = tile(new Random(1), top);
        FarLayout f = new FarLayout(t, FLOOR, (state, tints) -> state);
        int kept = 0;
        for (int c = 0; c < 4096; c++) {
            int x = c & 63, z = c >> 6;
            assertEquals(0, at(f, x, z, top[x][z]), "air above the highest block");
            kept += f.columns[FarLayout.morton(x, z)] >>> 20;
            for (int i = t.start[c]; i < t.start[c + 1]; i++) {
                int y = t.top[i] - 1, seen = at(f, x, z, y), is = t.palette[t.block[i]];
                boolean edge = x == 0 || z == 0 || x == 63 || z == 63;
                if (edge || is == 3 || is == 2) assertEquals(is, seen, "column " + x + " " + z + " at " + y);
            }
        }
        assertTrue(kept < 2 * t.runs());
    }

    @Test void theBedUnderWaterIsKept() {
        var b = new FarTile.Builder().begin();
        for (int c = 0; c < 4096; c++) { b.tints(c, 0, 0, 0); b.run(c, FLOOR, 40, 1); b.run(c, 40, 64, 4); }
        FarTile t = b.build(0, 0, 0);
        FarLayout.Look look = new FarLayout.Look() {
            @Override public int colour(int state, int[] tints) { return state; }
            @Override public boolean clear(int colour) { return colour == 4; }
        };
        FarLayout f = new FarLayout(t, FLOOR, look), solid = new FarLayout(t, FLOOR, (state, tints) -> state);
        assertEquals(4, at(f, 30, 30, 50));
        assertEquals(1, at(f, 30, 30, 39));
        assertEquals(4, at(solid, 30, 30, 39));      // without it the run above goes on down
    }

    @Test void highestBlocksCoverTheirSquares() {
        int[][] top = new int[64][64];
        FarLayout f = new FarLayout(tile(new Random(2), top), FLOOR, (state, tints) -> state);
        int[] base = {0, 4096, 5120, 5376, 5440, 5456};
        int most = 0;
        for (int m = 0; m < 6; m++) for (int z = 0; z < 64 >> m; z++) for (int x = 0; x < 64 >> m; x++) {
            int want = 0;
            for (int j = 0; j < 1 << 2 * m; j++) want = Math.max(want, top[(x << m) + (j & (1 << m) - 1)][(z << m) + (j >> m)] - FLOOR);
            int i = base[m] + FarLayout.morton(x, z), got = f.heights[i >> 1] >>> (i & 1) * 16 & 0xFFFF;
            assertEquals(want, got, "square of " + (1 << m) + " at " + x + " " + z);
            most = Math.max(most, want);
        }
        assertEquals(most, f.highest);
    }

    @Test void rangesNeverOverlapAndComeBack() {
        RunPool p = new RunPool(10_000);
        Random r = new Random(3);
        var held = new java.util.ArrayList<int[]>();
        for (int i = 0; i < 5000; i++) {
            if (held.size() > 40 || !held.isEmpty() && r.nextBoolean()) { int[] h = held.remove(r.nextInt(held.size())); p.give(h[0], h[1]); continue; }
            int n = 1 + r.nextInt(400), at = p.take(n);
            if (at < 0) { p.grow(p.size() + 1000); continue; }
            for (int[] h : held) assertTrue(at + n <= h[0] || h[0] + h[1] <= at);
            assertTrue(at + n <= p.size());
            held.add(new int[]{at, n});
        }
        for (int[] h : held) p.give(h[0], h[1]);
        assertEquals(0, p.used());
        assertEquals(0, p.take(p.size()));
    }
}
