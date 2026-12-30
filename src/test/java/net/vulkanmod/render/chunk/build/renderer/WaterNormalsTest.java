package net.vulkanmod.render.chunk.build.renderer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterNormalsTest {
    private static float part(int n, int shift) { return ((n >> shift & 255) - 128) / 127f; }

    @Test
    void levelWaterLooksStraightUp() {
        assertEquals(WaterNormals.UP, WaterNormals.corner(0.889f, 0.889f, 0.889f, 0.889f, 1, 1, true));
        assertEquals(WaterNormals.UP, WaterNormals.corner(0.889f, -1, 0.889f, -1, 1, -1, true), "a bank does not bend it");
        assertEquals(0, part(WaterNormals.UP, 0));
        assertEquals(1, part(WaterNormals.UP, 8));
    }

    /** The four blocks around a corner find the same normal there, so nothing folds. */
    @Test
    void neighboursAgree() {
        float a = 0.889f, b = 0.667f, c = 0.778f, d = 0.444f;         // a west north, b east north, c west south, d east south of the corner
        int n = WaterNormals.corner(a, b, c, d, 1, 1, true);
        assertEquals(n, WaterNormals.corner(b, a, d, c, -1, 1, true));
        assertEquals(n, WaterNormals.corner(c, d, a, b, 1, -1, true));
        assertEquals(n, WaterNormals.corner(d, c, b, a, -1, -1, true));
        assertTrue(part(n, 0) > 0.1f && part(n, 16) > 0.1f, "it leans the way the water runs");
    }

    @Test
    void anEdgeIsRoundAndAWallOfWaterLevel() {
        int edge = WaterNormals.corner(0.889f, 0, 0.889f, 0, 1, 1, true);
        assertTrue(part(edge, 0) > 0.5f && part(edge, 8) > 0.5f);
        assertEquals(edge, WaterNormals.side(edge, 1, 0, 0), "the side goes on where the top ends");
        int wall = WaterNormals.corner(1, 0, 1, 0, 1, 1, false);
        assertEquals(WaterNormals.pack(1, 0, 0), wall);
        assertEquals(WaterNormals.pack(1, 0, 0), WaterNormals.side(edge, 1, 0, -1), "flat against glass");
        assertEquals(WaterNormals.pack(0, 0, 1), WaterNormals.side(edge, 0, 1, 0));
    }
}
