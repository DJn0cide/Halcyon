package net.vulkanmod.halcyon.rt;

import com.farfield.core.FarTile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** FarLamps: light falls off evenly, does not stop at a tile's border, and lamps inside buildings throw none. */
class FarLampsTest {
    private static final int WHITE = 0xFFFFFF | 15 << 24;

    private static float at(int[] light, int x, int z) {
        int w = light[2 * FarLayout.morton(x, z)];
        return w == 0 ? 0 : (float) Math.pow(2, (w >>> 24) / 8.0 - 20);
    }

    private static int[][] one(int tile, int x, int z) {
        int[][] around = new int[9][];
        around[tile] = new int[]{FarLamps.place(x, z, 100), WHITE};
        return around;
    }

    @Test void fallsOffWithTheSquareOfTheDistance() {
        int[] light = FarLamps.light(one(4, 30, 30), 0);
        assertEquals(1 / 25.6f, at(light, 35, 30), 0.004f);
        assertEquals(at(light, 35, 30), at(light, 30, 25), 1e-6f);
        assertEquals(0, at(light, 30, 51));
        int w = light[2 * FarLayout.morton(33, 30) + 1];
        assertEquals(100, w & 4095);
        assertEquals(9.6f, (w >>> 12) / 8f, 0.1f);
    }

    @Test void goesOnInTheNextTile() {
        int[] here = FarLamps.light(one(4, 63, 20), 1), beside = FarLamps.light(one(3, 63, 20), 1);
        assertEquals(at(here, 60, 20), at(beside, 2, 20), 1e-6f);
        assertNull(FarLamps.light(one(0, 10, 10), 0));
    }

    @Test void lavaTakenTogetherIsAsBright() {
        int[] lava = new int[2 * 1024];
        for (int i = 0; i < 1024; i++) { lava[2 * i] = FarLamps.place(16 + (i & 31), 16 + (i >> 5), 64); lava[2 * i + 1] = WHITE; }
        int[][] whole = new int[9][], parts = new int[9][];
        whole[4] = lava;
        float sum = 0;
        for (int p = 0; p < 4; p++) { parts[4] = java.util.Arrays.copyOfRange(lava, p * 512, p * 512 + 512); sum += at(FarLamps.light(parts, 0), 54, 32); }
        assertEquals(sum, at(FarLamps.light(whole, 0), 54, 32), sum * 0.2f);
    }

    @Test void lampsInsideBuildingsAreLeftOut() {
        var b = new FarTile.Builder().begin();
        for (int c = 0; c < 4096; c++) {
            int x = c & 63, z = c >> 6;
            b.tints(c, 0, 0, 0);
            b.run(c, 0, 60, 1);
            boolean house = x > 9 && x < 21 && z > 9 && z < 21;
            if (x == 15 && z == 15 || x == 40 && z == 40) b.run(c, 60, 61, 9);
            if (house) b.run(c, 65, 66, 1);
        }
        FarLayout f = new FarLayout(b.build(0, 0, 0), 0, new FarLayout.Look() {
            @Override public int colour(int state, int[] tints) { return state; }
            @Override public int lamp(int colour) { return colour == 9 ? WHITE : 0; }
        });
        assertArrayEquals(new int[]{FarLamps.place(40, 40, 61), WHITE}, f.lamps);
    }
}
