package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SwayWindTest {
    private static float[] after(double speed) {
        SwayWind w = new SwayWind();
        w.at(10, speed, 0, 0.5);
        float[] v = new float[SwayWind.VALUES];
        w.write(v);
        return v;
    }

    /** More wind bends, swings and rustles more, nothing moves by itself in still air but a little life, and even a hurricane keeps plants in their place. */
    @Test
    void moreWindMovesMore() {
        float[] last = after(0);
        assertEquals(0, last[4], 1e-9);
        assertTrue(last[6] < 0.01 && last[7] == 0);
        for (double s = 1; s <= 40; s++) {
            float[] v = after(s);
            assertTrue(v[4] >= last[4] && v[6] >= last[6] && v[7] >= last[7], "at " + s);
            last = v;
        }
        assertTrue(last[4] < 0.33 && last[6] < 0.07 && last[7] < 0.03);
        assertTrue(after(3)[4] < 0.07, "a light breeze: " + after(3)[4]);
        assertTrue(after(14)[4] > 0.25, "a storm: " + after(14)[4]);
    }

    /** They lean with the wind, whatever its direction. */
    @Test
    void leansDownwind() {
        SwayWind w = new SwayWind();
        w.at(3, -4, 3, 0);
        float[] v = new float[SwayWind.VALUES];
        w.write(v);
        assertTrue(v[4] < 0 && v[5] > 0);
        assertEquals(-0.75, v[5] / v[4], 1e-5);
        assertEquals(1024 - 12, v[0], 1e-3);
        assertEquals(9, v[1], 1e-3);
    }

    /** The wind turns and freshens at once (a front, /time set): between two frames a plant moves no more than it could by itself. */
    @Test
    void noJumps() {
        SwayWind w = new SwayWind();
        float[] a = new float[SwayWind.VALUES], b = new float[SwayWind.VALUES];
        for (int i = 0; i < 600; i++) w.step(1 / 60.0, 3, 0, 0.3);
        w.write(a);
        for (int i = 0; i < 600; i++) {
            w.step(1 / 60.0, -15, 9, 1);
            w.write(b);
            assertTrue(Math.hypot(b[4] - a[4], b[5] - a[5]) < 0.006, "lean " + i);
            assertTrue(Math.abs(b[3] - a[3]) < 0.01 && Math.abs(b[6] - a[6]) < 0.002);
            double drift = Math.hypot(near(b[0] - a[0], 1024), near(b[1] - a[1], 1024));
            assertTrue(drift < 0.31, "gusts travel with the wind: " + drift);
            assertTrue(Math.abs(near(b[2] - a[2], 2 * Math.PI)) < 0.02);
            System.arraycopy(b, 0, a, 0, a.length);
        }
        assertTrue(a[4] < -0.2);
    }

    private static double near(double d, double by) { return d - Math.rint(d / by) * by; }

    @Test
    void turbulence() {
        assertTrue(SwayWind.turbulence(0, 0, 0) < SwayWind.turbulence(1, 0, 0));
        assertTrue(SwayWind.turbulence(1, 1, 0) < SwayWind.turbulence(1, 1, 1));
        assertEquals(1, SwayWind.turbulence(1, 1, 1), 1e-9);
    }
}
