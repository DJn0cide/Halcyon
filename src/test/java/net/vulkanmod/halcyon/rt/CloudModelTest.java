package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;
import org.junit.jupiter.api.Test;

import static net.vulkanmod.halcyon.api.WeatherSource.*;
import static org.junit.jupiter.api.Assertions.*;

class CloudModelTest {
    private static final double GROUND_Y = 100;

    private static float[] air(Object... kv) {
        float[] v = new float[WeatherSource.VALUES];
        v[TEMPERATURE] = 18; v[DEW_POINT] = 10; v[HUMIDITY_LOW] = 0.5f; v[GROUND] = v[LOWLAND] = (float) GROUND_Y;
        for (int i = 0; i < kv.length; i += 2) v[(Integer) kv[i]] = ((Number) kv[i + 1]).floatValue();
        return v;
    }
    private static float[] cloud(Object... kv) {
        float[] out = new float[CloudModel.VALUES];
        CloudModel.cloud(air(kv), 0, out, 0);
        return out;
    }

    @Test void heightsFollowTheCurve() {
        double[][] want = {{0, 0}, {1000, 400}, {3500, 900}, {8000, 1500}, {12000, 1900}};
        for (double[] w : want) assertEquals(w[1], CloudModel.blocks(w[0]), 1e-6);
        for (int m = 100; m < 12000; m += 100) assertTrue(CloudModel.blocks(m) > CloudModel.blocks(m - 100));
    }
    @Test void drierAirHasAHigherBase() {
        assertTrue(cloud(DEW_POINT, 4)[CloudModel.BASE] > cloud(DEW_POINT, 12)[CloudModel.BASE] + 50);
        assertEquals(GROUND_Y + 400, cloud(DEW_POINT, 10)[CloudModel.BASE], 1);          // 8 degrees: 1 km
    }
    /** A range does not carry its clouds up with it: 500 blocks over the plain it stands above an ordinary layer. */
    @Test void mountainsRiseThroughClouds() {
        float[] c = cloud(DEW_POINT, 14, HUMIDITY_LOW, 0.8, GROUND, GROUND_Y + 500);
        assertTrue(c[CloudModel.BASE] + c[CloudModel.THICK] < GROUND_Y + 600, "top " + (c[CloudModel.BASE] + c[CloudModel.THICK]));
        assertTrue(c[CloudModel.BASE] < GROUND_Y + 400);
    }
    @Test void baseNeverBelow110() { assertEquals(GROUND_Y + 110, cloud(DEW_POINT, 18)[CloudModel.BASE], 0.01); }
    @Test void dampAirCloses() { assertEquals(1, cloud(HUMIDITY_LOW, 1)[CloudModel.COVER], 1e-6); }
    @Test void dryNightIsClear() { assertEquals(0, cloud(HUMIDITY_LOW, 0.3, RISING, -0.5)[CloudModel.COVER], 0); }
    @Test void heapsNeedRisingAir() {
        float[] calm = cloud(HUMIDITY_LOW, 0.3, RISING, -0.2), rising = cloud(HUMIDITY_LOW, 0.3, RISING, 0.5);
        assertEquals(0, calm[CloudModel.COVER], 0);
        assertTrue(rising[CloudModel.COVER] > 0.15 && rising[CloudModel.COVER] < 0.5);
        assertTrue(rising[CloudModel.INSTABLE] > 0.3);
    }
    @Test void stormReachesTheTop() {
        float[] c = cloud(HUMIDITY_LOW, 1, STORM, 1, WeatherSource.INSTABILITY, 1, RISING, 0.8);
        assertEquals(GROUND_Y + 1900, c[CloudModel.BASE] + c[CloudModel.THICK], 95);
        assertEquals(1, c[CloudModel.INSTABLE], 1e-6);
    }
    /** What Geoforge promises where it rains: the air at the height of low cloud is full, and rises (its WeatherTest, noRainWithoutCloud). */
    @Test void rainHasThickCloud() {
        for (double t : new double[]{-15, 5, 28}) for (double d : new double[]{0, 6, 15}) for (double inst : new double[]{0, 0.3, 1}) for (double storm : new double[]{0, 0.5, 1})
            for (double lid : new double[]{0, 200, 2000}) for (double strong : new double[]{0, 1}) for (double rain : new double[]{0.01, 0.4, 1}) for (double up : new double[]{0.2, 1}) {
                float[] c = cloud(TEMPERATURE, t, DEW_POINT, t - d, HUMIDITY_LOW, 1, RISING, up, WeatherSource.INSTABILITY, inst, STORM, storm, LID_HEIGHT, lid, LID_STRENGTH, strong, RAIN, rain);
                assertEquals(1, c[CloudModel.COVER], 1e-6);
                assertTrue(c[CloudModel.THICK] >= 90, "thickness " + c[CloudModel.THICK]);
            }
    }
    @Test void leanIsBounded() {
        float[] c = cloud(WIND_HIGH_X, 100, WIND_HIGH_Z, -100);
        assertTrue(Math.hypot(c[CloudModel.LEAN_X], c[CloudModel.LEAN_Z]) <= CloudModel.LEAN_MOST + 1e-6);
        assertTrue(c[CloudModel.LEAN_X] > 0 && c[CloudModel.LEAN_Z] < 0);
    }
    /** Without damp air up there nothing is up there: the scenes of low clouds alone stay as they are. */
    @Test void dryAboveHasNoLayers() {
        float[] c = cloud(HUMIDITY_LOW, 0.8, RISING, 0.5);
        assertEquals(0, c[CloudModel.MID_COVER], 0);
        assertEquals(0, c[CloudModel.HIGH_COVER], 0);
    }
    @Test void layersAboveFollowTheirAir() {
        assertEquals(1, cloud(HUMIDITY_MID, 0.98)[CloudModel.MID_COVER], 1e-6);
        assertEquals(1, cloud(RAIN, 0.5)[CloudModel.MID_COVER], 1e-6);          // rain falls from deep cloud
        assertTrue(cloud(HUMIDITY_MID, 0.72)[CloudModel.MID_RESTLESS] > 0.9);
        assertEquals(0, cloud(HUMIDITY_MID, 0.95)[CloudModel.MID_RESTLESS], 1e-6);        // a closed layer is a sheet
        assertTrue(cloud(HUMIDITY_HIGH, 0.8)[CloudModel.HIGH_COVER] > 0.3);
    }
    @Test void layersAboveAreCarriedByTheirWind() {
        float[] c = cloud(CARRY_X, 2, CARRY_HIGH_X, 10, CARRY_HIGH_Z, 4);
        assertEquals(10, c[CloudModel.HIGH_X], 1e-6);
        assertEquals(6, c[CloudModel.MID_X], 1e-6);
        assertEquals(2, c[CloudModel.MID_Z], 1e-6);
    }
    @Test void neighboursAreSmooth() {
        int[] of = {TEMPERATURE, DEW_POINT, HUMIDITY_LOW, RISING, WeatherSource.INSTABILITY, STORM, LID_HEIGHT, LID_STRENGTH, RAIN};
        double[][] span = {{-20, 35}, {-25, 25}, {0, 1}, {-1, 1}, {0, 1}, {0, 1}, {200, 2000}, {0, 1}, {0, 1}};
        double[] most = new double[CloudModel.VALUES];
        most[CloudModel.COVER] = 1; most[CloudModel.BASE] = 1900; most[CloudModel.THICK] = 1900; most[CloudModel.INSTABLE] = 1; most[CloudModel.LID] = 1; most[CloudModel.WET] = 1; most[CloudModel.STORMY] = 1;
        var r = new java.util.Random(5);
        for (int n = 0; n < 20000; n++) {
            float[] a = air();
            for (int i = 0; i < of.length; i++) a[of[i]] = (float) (span[i][0] + r.nextDouble() * (span[i][1] - span[i][0]));
            a[DEW_POINT] = Math.min(a[DEW_POINT], a[TEMPERATURE]);
            int i = r.nextInt(of.length);
            float[] b = a.clone(), ca = new float[CloudModel.VALUES], cb = new float[CloudModel.VALUES];
            b[of[i]] = (float) Math.min(span[i][1], b[of[i]] + 0.01 * (span[i][1] - span[i][0]));
            CloudModel.cloud(a, 0, ca, 0);
            CloudModel.cloud(b, 0, cb, 0);
            for (int k = 0; k < most.length; k++) if (most[k] > 0) assertTrue(Math.abs(ca[k] - cb[k]) <= 0.05 * most[k], "input " + of[i] + " moves output " + k + " from " + ca[k] + " to " + cb[k]);
        }
    }
}
