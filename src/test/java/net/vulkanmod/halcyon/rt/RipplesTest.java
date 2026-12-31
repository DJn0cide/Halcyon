package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RipplesTest {
    @Test void aColumnKeepsItsLevel() {
        for (double h : new double[]{-60.111, 62.889, 63, 319.5}) {
            assertEquals(h, Ripples.height(Ripples.code(h, true)), 1 / 64.0);
            assertEquals(h, Ripples.height(Ripples.code(h, false)), 1 / 64.0);
        }
        assertTrue(Ripples.code(62.9, false) > 0 && Ripples.code(62.9, false) < Ripples.OPEN);
        assertTrue((Ripples.code(62.9, true) & Ripples.OPEN) != 0);
    }

    @Test void aBodyPushesByWhatStandsInTheWater() {
        assertEquals(0, Ripples.deep(63, 63.2, 1.8), 1e-9);        // over it
        assertEquals(0.4, Ripples.deep(63, 62.6, 0.56), 1e-9);     // a boat
        assertEquals(1, Ripples.deep(63, 61.5, 1.8), 1e-9);        // a swimmer: no more than a block
        assertEquals(0, Ripples.deep(63, 50, 1.8), 1e-9);          // a diver leaves none
        assertTrue(Ripples.deep(63, 60.9, 1.8) < 1);
    }

    /** Further than a wave may run in a step the square blows up: at any setting and at 60 frames a second there is a step to spare; much slower, time is cut. */
    @Test void stepsStayShort() {
        assertEquals(0, Ripples.stepsFor(0, 0.125));
        assertEquals(1, Ripples.stepsFor(1 / 60.0, 0.125));
        assertEquals(Ripples.STEPS, Ripples.stepsFor(0.25, 0.03125));
        for (int points : new int[]{256, 512, 1024}) for (int reach : new int[]{16, 32, 64}) assertTrue(Ripples.stepsFor(1 / 60.0, 2.0 * reach / points) < Ripples.STEPS, points + " " + reach);
    }

    @Test void theShaderKnowsTheSameSizes() throws Exception {
        String s = new String(getClass().getResourceAsStream("/assets/vulkanmod/halcyon/waves.glsl").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(s.contains("COLUMNS = " + Ripples.COLUMNS + ";"));
        assertTrue(s.contains("vec4 bodies[" + 3 * Ripples.MOST + "];"));
        assertEquals(4 * 16 + 48 * Ripples.MOST + 4 * Ripples.COLUMNS * Ripples.COLUMNS, Ripples.BYTES);
    }
}
