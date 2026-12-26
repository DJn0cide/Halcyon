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

    /** The gusts of sway.glsl, for what has to sway with the plants: none in smooth air, carried along by the wind, the same every 1,024 blocks. */
    @Test
    void gustsAreThoseOfThePlants() {
        assertEquals(1, SwayWind.gust(100, 200, 0, 0, 0), 1e-9);
        double here = SwayWind.gust(100, 200, 0, 0, 1);
        assertEquals(here, SwayWind.gust(103, 196, 3, -4, 1), 1e-9);
        assertEquals(here, SwayWind.gust(100 + 1024, 200, 0, 0, 1), 1e-6);
        double least = 9, most = 0;
        for (int x = 0; x < 1024; x += 3) for (int z = 0; z < 1024; z += 7) {
            double g = SwayWind.gust(x, z, 0, 0, 1);
            least = Math.min(least, g);
            most = Math.max(most, g);
        }
        assertEquals(0.05, least, 1e-9);
        assertTrue(most > 1.8 && most < 2.5, "" + most);
    }

    /** Rain leans by the wind over its fall speed, and no farther than a limit, in the wind's direction. */
    @Test
    void rainLeansWithTheWind() {
        float[] out = new float[2];
        RainPass.lean(out, 3, 0, 6, 1);
        assertEquals(0.5f, out[0], 1e-6f);
        assertEquals(0f, out[1], 1e-6f);
        RainPass.lean(out, 60, 60, 6, 1);
        assertEquals(1f, (float) Math.hypot(out[0], out[1]), 1e-5f);
        assertEquals(out[0], out[1], 1e-6f);
    }

    /** A drizzle hardly mists, a downpour mists twice as much as a heavy rain. */
    @Test
    void mistGrowsWithTheRain() {
        assertEquals(0, RainPass.mistOf(0.05f), 1e-6);
        assertTrue(RainPass.mistOf(0.2f) < 0.1f);
        assertEquals(1, RainPass.mistOf(0.7f), 1e-6);
        assertTrue(RainPass.mistOf(1) > 2);
    }

    /** Rain turns to snow around the freezing point; its mist stays in rooms near the land and not down in caves. */
    @Test
    void thunderstormsHaveMuchThickerMist() {
        float rain = RainPass.mistOf(RainPass.misty(0.7f, 0)), thunder = RainPass.mistOf(RainPass.misty(0.7f, 1));
        assertTrue(thunder > 7 * rain && thunder < 12 * rain, "heavy rain " + rain + ", thunderstorm " + thunder);
    }

    @Test
    void theGroundSoaksInAMinuteAndSplashesGrowWithTheRain() {
        float wet = 0;
        for (int i = 0; i < 30; i++) wet = RainPass.soaking(wet, 1, 0.7f, 1);
        assertEquals(0.5f, wet, 1e-4, "half soaked after half a minute of heavy rain");
        for (int i = 0; i < 30; i++) wet = RainPass.soaking(wet, 0, 0, 1);
        assertEquals(0.4f, wet, 1e-4, "a tenth dried in half a minute");
        assertTrue(RainPass.splashStrength(0.25f, 0) < 0.1f * RainPass.splashStrength(1, 0));
        assertTrue(RainPass.splashStrength(1, 1) > RainPass.splashStrength(1, 0));
    }

    @Test
    void snowByTheColdAndNoRainMistInCaves() {
        assertEquals(0, RainPass.snowShare(8), 1e-6);
        assertEquals(1, RainPass.snowShare(-4), 1e-6);
        assertEquals(0.5f, RainPass.snowShare(0.5f), 1e-6);
        assertEquals(1, RainPass.shallow(-30), 1e-6);
        assertEquals(1, RainPass.shallow(6), 1e-6);
        assertEquals(0, RainPass.shallow(40), 1e-6);
    }
}

