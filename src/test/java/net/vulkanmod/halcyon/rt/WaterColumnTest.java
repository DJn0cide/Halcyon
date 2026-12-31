package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The water over a place: all of it, not only up to the next air. */
class WaterColumnTest {
    private static final int FLOOR = -64;

    /** Water from (included) to (left out), pairs; the top block of each stands 8/9 high. */
    private static int column(int... runs) {
        return WaterColumn.measure(new WaterColumn.Blocks() {
            @Override public float water(int y) {
                for (int i = 0; i < runs.length; i += 2) if (y >= runs[i] && y < runs[i + 1]) return 8 / 9f;
                return 0;
            }
            private boolean all(int y, boolean wet) {
                int from = FLOOR + (y - FLOOR & ~15);
                for (int k = from; k < from + 16; k++) if (water(k) > 0 != wet) return false;
                return true;
            }
            @Override public boolean dry(int y) { return all(y, false); }
            @Override public boolean full(int y) { return all(y, true); }
        }, FLOOR, 200);
    }
    private static void over(double want, int column, double y) { assertEquals(want, WaterColumn.over(column, y), 0.15); }

    @Test void openSea() {
        int c = column(-50, 63);
        over(-1, c, 63);
        over(0.9, c, 62);
        over(112.9, c, -50);
        over(112.9, c, -60);         // a cave under the bed: whatever comes down came through all of it
    }

    @Test void roomsInTheDeep() {
        int bed = column(-40, 63);         // a room on the bed, 10 high
        over(102.9, bed, -45);
        int half = column(-50, 0, 8, 63);  // one halfway down
        over(54.9, half, 4);               // in it: what lies over its roof
        over(82.9, half, -20);             // under it: as dark as beside it, not as under its floor
        over(112.9, half, -50);
    }

    @Test void waterHighInTheAir() {
        int c = column(50, 63, 90, 91);    // a channel on a bridge over a river
        over(0.9, c, 90);
        over(0.9, c, 70);
        over(3.9, c, 60);
    }

    @Test void noWater() {
        over(-1, column(), 0);
        over(-1, WaterColumn.UNKNOWN, 0);
        assertEquals(WaterColumn.NONE, column());
    }
}
