package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HazeSunTest {
    @Test
    void squares() {
        assertEquals(128, HazeSun.wideSpot(65_536));     // a quarter of the reach to each side: 32,768 / 256
        assertEquals(256, HazeSun.wideSpot(131_072));
        assertEquals(16, HazeSun.wideSpot(1_000));       // never finer than the near square
        for (double eye : new double[]{0, 5, -5, -100_000.5, 1e6}) {
            double c = HazeSun.corner(eye, 16);
            assertEquals(0, c % 256, 1e-9);              // moves 16 spots at a time
            assertTrue(eye - c >= 1_792 && eye - c < 2_304, "eye off the middle: " + (eye - c));
        }
    }
}
