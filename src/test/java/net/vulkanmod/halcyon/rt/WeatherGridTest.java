package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WeatherGridTest {
    /** Damp air at one time of the clock, drier at another: amount tells the time asked for. */
    private static final WeatherGrid.Ask BY_TIME = (seconds, x0, z0, step, across, out) -> {
        for (int i = 0; i < across * across; i++) out[i * WeatherSource.VALUES + WeatherSource.GROUND] = (float) seconds;
    };
    private static float ground(WeatherGrid.Grids g) { return g.haze()[2]; }

    @Test
    void marks() {
        assertEquals(-1, WeatherGrid.mark(-0.1));
        assertEquals(2, WeatherGrid.mark(20));
        assertEquals(0, WeatherGrid.mark(9.99));
    }

    @Test
    void corners() {
        for (double eye : new double[]{0, 7, -7, 123_456.7, -1e6}) {
            double c = WeatherGrid.corner(eye, 256);
            assertEquals(0, c % 256, 1e-9);
            assertTrue(eye - c >= 32 * 256 && eye - c < 33 * 256, "off the middle: " + (eye - c));
        }
    }

    /** The clock runs: what is shown is exactly in time, between the mark before and the one after. */
    @Test
    void inTime() {
        WeatherGrid g = new WeatherGrid(Runnable::run);
        for (double t = 100; t < 160; t += 0.05) {
            g.update(t, t, 0, 0, BY_TIME);
            if (t < 111) continue;
            double shown = ground(g.before()) + g.weight() * (ground(g.after()) - ground(g.before()));
            assertEquals(t, shown, 0.06);
        }
        assertEquals(1, g.on(), 1e-6);
    }

    /** The clock is set: the old picture stays until the new grids are there, then two seconds of blending, and nothing outside the two. */
    @Test
    void jump() {
        java.util.ArrayDeque<Runnable> waiting = new java.util.ArrayDeque<>();
        boolean[] slow = {false};
        WeatherGrid g = new WeatherGrid(r -> { if (slow[0]) waiting.add(r); else r.run(); });
        double t = 100;
        for (; t < 130; t += 0.05) g.update(t, t, 0, 0, BY_TIME);
        slow[0] = true;
        double last = 0;
        for (int i = 0; i < 10; i++, t += 0.05) { g.update(t + 5000, t, 0, 0, BY_TIME); last = ground(g.after()); }
        assertTrue(last < 200, "the old picture stays: " + last);
        slow[0] = false;
        while (!waiting.isEmpty()) waiting.poll().run();
        double prev = 0, began = t;
        for (; t < began + 2.5; t += 0.05) {
            g.update(t + 5000, t, 0, 0, BY_TIME);
            assertTrue(g.weight() >= prev - 1e-6 && g.weight() - prev < 0.06, "no flash: " + prev + " to " + g.weight());
            prev = g.weight();
        }
        assertEquals(1, g.weight(), 1e-6);
        assertEquals(WeatherGrid.mark(t + 5000) * 10 + 10, ground(g.after()), 10.01);
    }

    /** The clock stands (doDaylightCycle off) and a command changes the air: it is seen within seconds, and the moment shown stays the same. */
    @Test
    void standingClock() {
        WeatherGrid g = new WeatherGrid(Runnable::run);
        double[] air = {1};
        WeatherGrid.Ask ask = (seconds, x0, z0, step, across, out) -> {
            for (int i = 0; i < across * across; i++) out[i * WeatherSource.VALUES + WeatherSource.GROUND] = (float) (seconds + air[0]);
        };
        double wall = 0;
        for (; wall < 3; wall += 0.05) g.update(100, wall, 0, 0, ask);
        double before = ground(g.after());
        air[0] = 1001;
        for (; wall < 20; wall += 0.05) g.update(100, wall, 0, 0, ask);
        assertEquals(before + 1000, ground(g.after()), 1e-3);
        assertEquals(1, g.weight(), 1e-6);
    }

    /** Nobody knows the weather: nothing of it is drawn, and it comes and goes over two seconds. */
    @Test
    void notReady() {
        WeatherGrid g = new WeatherGrid(Runnable::run);
        for (double t = 0; t < 5; t += 0.05) g.update(t, t, 0, 0, null);
        assertEquals(0, g.on());
        g.update(5, 5, 0, 0, BY_TIME);
        for (double t = 5.05; t < 6; t += 0.05) g.update(t, t, 0, 0, BY_TIME);
        assertEquals(0.5, g.on(), 0.05);
        for (double t = 6; t < 8; t += 0.05) g.update(t, t, 0, 0, BY_TIME);
        assertEquals(1, g.on(), 1e-6);
        for (double t = 8; t < 9; t += 0.05) g.update(t, t, 0, 0, null);
        assertEquals(0.5, g.on(), 0.05);
    }

    /** Flying keeps the eye inside the finest grid. */
    @Test
    void flight() {
        WeatherGrid g = new WeatherGrid(Runnable::run);
        for (double t = 0; t < 120; t += 0.05) {
            double x = t * 200;
            g.update(t, t, x, 0, BY_TIME);
            if (t < 11) continue;
            assertNotNull(g.before(), "switched without blending at " + x);
            for (WeatherGrid.Grids s : new WeatherGrid.Grids[]{g.before(), g.after()}) assertTrue(x - s.corners()[0] > 256 && x - s.corners()[0] < 63 * 256, "left the grid at " + x);
        }
    }

    @Test
    void failing() {
        WeatherGrid g = new WeatherGrid(Runnable::run);
        for (double t = 0; t < 3; t += 0.05) g.update(t, t, 0, 0, (s, x, z, step, across, out) -> { throw new IllegalStateException("test"); });
        assertEquals(0, g.on());
    }
}
