package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HazeModelTest {
    private static float[] air(double t, double rh, double wind) {
        float[] v = new float[WeatherSource.VALUES];
        v[WeatherSource.TEMPERATURE] = (float) t;
        double g = Math.log(rh) + 17.62 * t / (243.12 + t);
        v[WeatherSource.DEW_POINT] = (float) (243.12 * g / (17.62 - g));
        v[WeatherSource.WIND_X] = (float) wind;
        v[WeatherSource.GROUND] = 80;
        return v;
    }
    private static float[] haze(float[] v) { float[] h = new float[4]; HazeModel.haze(v, 0, h, 0); return h; }

    @Test
    void dampIsHazier() {
        assertEquals(4.0, haze(air(20, 0.60, 0))[0], 0.08);
        assertEquals(13.9, haze(air(20, 0.95, 0))[0], 0.28);
        assertEquals(36.6, haze(air(20, 0.99, 0))[0], 0.73);
        assertEquals(haze(air(20, 0.99, 0))[0], haze(air(20, 1, 0))[0], 0.01);       // no more than that: fog is another matter
    }

    @Test
    void whatIsInTheAir() {
        float[] plants = air(20, 0.6, 0), storm = air(35, 0.15, 12), calm = air(35, 0.15, 0), frost = air(-10, 0.6, 0);
        plants[WeatherSource.PLANTS] = 1;
        assertEquals(1.4, haze(plants)[0] / haze(air(20, 0.6, 0))[0], 0.01);
        assertEquals(1.5, haze(storm)[0] / haze(calm)[0], 0.01);                     // dust
        assertEquals(0.5, haze(frost)[0] / haze(air(20, 0.6, 0))[0], 0.01);
        float[] sea = air(20, 0.6, 8);
        sea[WeatherSource.WATER] = 1;
        assertEquals(1.5, haze(sea)[0] / haze(air(20, 0.6, 8))[0], 0.01);            // spray
    }

    @Test
    void aLidHoldsItDown() {
        float[] v = air(20, 0.6, 0);
        assertEquals(1.5, haze(v)[1], 1e-5);
        v[WeatherSource.LID_STRENGTH] = 1;
        v[WeatherSource.LID_HEIGHT] = 250;
        assertEquals(0.25, haze(v)[1], 1e-5);
        assertEquals(80, haze(v)[2]);
        v[WeatherSource.LID_HEIGHT] = 0;
        assertTrue(haze(v)[1] >= 0.1f);
    }
}
