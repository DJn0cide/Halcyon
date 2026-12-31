package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The End's sky stands still, and the shaders look where the picture was painted. */
class EarthPassTest {
    private static double constant(String name) throws IOException {
        try (var in = EarthPassTest.class.getResourceAsStream("/assets/vulkanmod/halcyon/skylookup.glsl")) {
            var m = Pattern.compile("\\b" + name + " = (-?[0-9.]+)").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertTrue(m.find(), name);
            return Double.parseDouble(m.group(1));
        }
    }

    @Test
    void shadersKnowThePicture() throws IOException {
        assertEquals(EarthPass.HALF, constant("EARTH_HALF"), 1e-6);
        assertEquals(-Math.cos(Math.toRadians(65)), constant("EARTH_LIMB"), 1e-6);
        // the rim of the air, four times as high as ours, lies inside the picture and above the look-up's cut
        double air = Math.asin(1690.0 / 1590 * Math.sin(Math.toRadians(65)));
        assertTrue(air < EarthPass.HALF);
        assertTrue(-Math.cos(air) < -0.2);
    }

    @Test
    void sunLowMoonOpposite() {
        Astronomy a = EarthPass.sky(new Astronomy());
        assertEquals(12, Math.toDegrees(Math.asin(a.sun[1])), 1e-6);
        assertEquals(25, Math.toDegrees(Math.asin(a.moon[1])), 1e-6);
        assertTrue(a.sun[0] < 0 && a.moon[0] > 0, "sun in the west, moon in the east");
        double apart = 0, up = 0, long_ = 0;
        for (int i = 0; i < 3; i++) { apart += a.sun[i] * a.moon[i]; up += a.moon[i] * a.moonNorth[i]; long_ += a.moonNorth[i] * a.moonNorth[i]; }
        assertEquals(143, Math.toDegrees(Math.acos(apart)), 0.5);       // nine tenths lit
        assertEquals(0, up, 1e-9);
        assertEquals(1, long_, 1e-9);
    }
}
