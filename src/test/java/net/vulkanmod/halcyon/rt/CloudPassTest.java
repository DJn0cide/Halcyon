package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CloudPassTest {
    /** The clouds' picture at each resolution: of 2560 and of an odd width, rounded up so that no row of the screen is left without. */
    @Test void pictureSizes() {
        assertEquals(1280, SkyQuality.CloudRes.HALF.of(2560));
        assertEquals(1920, SkyQuality.CloudRes.THREE_QUARTERS.of(2560));
        assertEquals(2560, SkyQuality.CloudRes.FULL.of(2560));
        assertEquals(854, SkyQuality.CloudRes.HALF.of(1707));
        assertEquals(1281, SkyQuality.CloudRes.THREE_QUARTERS.of(1707));
        assertEquals(2f, SkyQuality.CloudRes.HALF.per());
        assertEquals(4f / 3, SkyQuality.CloudRes.THREE_QUARTERS.per());
        assertEquals(SkyQuality.CloudRes.THREE_QUARTERS, SkyQuality.CloudRes.parse("three_quarters"));
        assertEquals(SkyQuality.CloudRes.THREE_QUARTERS, SkyQuality.CloudRes.parse(null));
    }
    /** A place keeps its pixel wherever the camera is. */
    @Test void placesKeepTheirPixel() {
        double place = 771_949.3, w = CloudPass.WIDTH[0];
        for (double eye : new double[]{771_000, 773_500.5, 768_123.25}) {
            double u = CloudPass.within(eye, w) + (place - eye) / w;
            assertEquals(place / w - Math.floor(place / w), u - Math.floor(u), 1e-6);
        }
        assertEquals(0.75, CloudPass.within(-0.25 * w, w), 1e-6);
    }
    /** The noise volume repeats after 1: the eye's place in it wraps, so it may only be multiplied by whole numbers. At 0.29 all towers changed their shape every 1,024 blocks. */
    @Test void headsKeepTheirPlace() throws Exception {
        String glsl = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/vulkanmod/halcyon/cloud.glsl"));
        double[] repeats = {number(glsl, "BILLOWS"), number(glsl, "WIDE")};
        assertEquals(CloudPass.BILLOWS, repeats[0]);
        assertEquals(CloudPass.WIDE, repeats[1]);
        assertEquals(0, repeats[0] / number(glsl, "DETAIL") % 1);
        assertFalse(java.util.regex.Pattern.compile("\\bn \\* [0-9.]").matcher(glsl).find(), "a wrapped place times a number that is not whole");
        for (double w : repeats) for (double place = -5000; place < 5000; place += 333.3) {
            double a = CloudPass.within(1018, w) + (place - 1018) / w, b = CloudPass.within(1030, w) + (place - 1030) / w;
            assertEquals(0, Math.IEEEremainder(a - b, 1), 1e-5);
        }
    }
    private static double number(String glsl, String name) {
        var m = java.util.regex.Pattern.compile("\\b" + name + " = ([0-9.]+)").matcher(glsl);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }
    /** What a row stands for may be as old as a whole round: at 2,000 blocks a second that is still beyond what is read. */
    @Test void edgesAreNeverRead() {
        double moved = 2000.0 / 60 * 2 * CloudPass.TURNS;           // the volume of light: made in one round, shown for the next
        assertTrue((0.5 - 0.46) * CloudPass.WIDTH[0] > moved * 0.6, "a margin of " + 0.04 * CloudPass.WIDTH[0] + " for " + moved);
    }
    /** Each life is born and dies unseen, and one of them is always there. */
    @Test void livesOverlap() {
        double last = CloudPass.share(-1);
        for (double t = 0; t < 4000; t += 1) {
            double s = CloudPass.share(t);
            assertEquals(last, s, 0.002);
            last = s;
        }
        assertEquals(0, CloudPass.share(CloudPass.LIFE / 2), 1e-9);        // the second one's birth
        assertEquals(1, CloudPass.share(CloudPass.LIFE), 1e-9);            // the first one's
        assertNotEquals(CloudPass.born(10, 0, 0), CloudPass.born(10 + CloudPass.LIFE, 0, 0));
        assertEquals(CloudPass.born(10, 1, 1), CloudPass.born(20, 1, 1));
    }
    /** The light passes a place and goes on toward the sun: both lie on one slanted column. */
    @Test void aColumnFollowsTheLight() {
        for (float up : new float[]{0.9f, 0.3f, 0.08f}) {
            float side = (float) Math.sqrt(1 - up * up), x = 0.6f * side, z = -0.8f * side;
            float[] s = CloudPass.slant(x, up, z);
            double far = 700, dy = far * up;
            assertEquals(0, far * x - s[0] * dy, 0.01);
            assertEquals(0, far * z - s[1] * dy, 0.01);
            assertEquals(far, s[2] * dy, 0.05);
        }
        assertTrue(CloudPass.slant(1, 0, 0)[0] < 15);
    }
    /** A closed deck leaves 15 to 40 % of the light of a clear noon, a thin one most of it. */
    @Test void sunGivesWayToTheMoonUnseen() {
        float low = CloudPass.turn(500), high = CloudPass.turn(2500);
        assertTrue(high < low && low < -0.04f && high > -0.2f, low + " " + high);          // the higher the clouds, the longer they keep the sun
        assertEquals(0, CloudPass.own(true, high, high), 1e-6);
        assertEquals(0, CloudPass.own(false, high, high), 1e-6);
        assertEquals(1, CloudPass.own(true, high + 0.021f, high), 1e-6);
        assertEquals(1, CloudPass.own(false, high - 0.041f, high), 1e-6);
        assertEquals(0, CloudPass.onLand(true, -0.04f, 1), 1e-6);
        assertEquals(1, CloudPass.onLand(true, 0.5f, 1), 1e-6);
    }

    @Test void greyLightIsLess() {
        assertTrue(CloudPass.through(250, 0.3f) > 0.15 && CloudPass.through(250, 0.3f) < 0.4);
        assertTrue(CloudPass.through(20, 0) > 0.85);
        assertTrue(CloudPass.through(370, 1) > 0.12);
    }
    @Test void aStormStandsAlone() {
        float[] v = HazeAir.parse("storm:1;inst:1;low:1;sx:-3000;sz:500;spot:700"), out = new float[net.vulkanmod.halcyon.api.WeatherSource.VALUES * 4];
        HazeAir.ask(null, v).fill(0, -3000, 500, 2000, 2, out);
        assertEquals(1, out[net.vulkanmod.halcyon.api.WeatherSource.STORM]);
        assertEquals(0, out[net.vulkanmod.halcyon.api.WeatherSource.VALUES + net.vulkanmod.halcyon.api.WeatherSource.STORM]);
    }
}
