package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** How much wind reaches water (docs/plans/V2/water.md, "Waves"). */
class ShelterTest {
    private static final int N = Shelter.SIZE, BASE = 1024, SEA = 63 + BASE;
    private final char[] level = new char[N * N];
    private final short[] high = new short[N * N];
    private final float[] wind = new float[N * N], way = new float[N * N];

    private void land(int y) { java.util.Arrays.fill(level, (char) 0); java.util.Arrays.fill(high, (short) y); }
    private void water(int x0, int z0, int x1, int z1, int y) { for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) { level[z * N + x] = (char) (y + BASE); high[z * N + x] = (short) y; } }
    private void measure(double wx, double wz) { Shelter.measure(level, high, wx, wz, SEA, wind, way); }
    private static int at(int x, int z) { return z * N + x; }

    @Test
    void openWaterHasAllTheWind() {
        land(70);
        water(0, 0, N - 1, N - 1, 63);
        measure(1, 0);
        assertEquals(1, wind[at(64, 64)], 1e-6);
        assertEquals(Shelter.SEA, way[at(64, 64)], 1e-6);
    }

    @Test
    void aRoofKeepsItOffAndAHoleInItLetsNoneIn() {
        land(130);                                  // a hall, its pool at 70 under the roof
        water(64, 64, 64, 64, 70);
        measure(1, 0);
        assertEquals(0, wind[at(60, 64)], 0);
        assertTrue(wind[at(64, 64)] < 0.02, "under the hole " + wind[at(64, 64)]);
    }

    @Test
    void theLeeOfAHillIsCalm() {
        land(100);
        water(40, 30, 90, 90, 80);
        measure(1, 0);
        float lee = wind[at(41, 60)], open = wind[at(88, 60)];
        assertTrue(lee < 0.35 && open > 0.75, lee + " " + open);
        assertTrue(way[at(88, 60)] > way[at(41, 60)] + 3);
        measure(-1, 0);
        assertTrue(wind[at(88, 60)] < 0.35);
    }

    @Test
    void aShipHardlyCalmsTheSea() {
        land(70);
        water(0, 0, N - 1, N - 1, 63);
        for (int z = 55; z <= 70; z++) for (int x = 60; x <= 63; x++) { level[z * N + x] = 0; high[z * N + x] = 100; }
        measure(1, 0);
        assertTrue(wind[at(64, 62)] > 0.65, "beside it " + wind[at(64, 62)]);
        assertTrue(way[at(64, 62)] > 5, "way " + way[at(64, 62)]);
    }

    @Test
    void aPondIsTooSmallForLongWaves() {
        land(64);
        water(60, 60, 62, 62, 63);
        measure(0.6, 0.8);
        assertTrue(way[at(61, 61)] < 4);
    }

    @Test
    void whatIsNotLoadedIsOpen() {
        java.util.Arrays.fill(level, (char) 0xFFFF);
        measure(1, 0);
        assertEquals(1, wind[at(5, 5)], 0);
    }
}
