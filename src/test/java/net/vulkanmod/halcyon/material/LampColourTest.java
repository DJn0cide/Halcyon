package net.vulkanmod.halcyon.material;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LampColourTest {
    @Test
    void strengthIsThatOfTheGlowingTexels() {
        assertEquals(0xFF8000, LampColour.pack(new float[]{1f, 0.502f, 0f, 1f, 1f}));
        // a tenth of the texture, glowing fully: as strong as if all of it did
        assertEquals(0xFF8000, LampColour.pack(new float[]{0.1f, 0.0502f, 0f, 0.1f, 0.1f}));
        // all of it at half strength
        assertEquals(0x804000, LampColour.pack(new float[]{0.5f, 0.251f, 0f, 0.5f, 0.25f}));
    }

    @Test
    void darkColoursKeepTheirHue() {
        assertEquals(0x4000FF, LampColour.pack(new float[]{0.025f, 0f, 0.1f, 1f, 1f}));
        assertEquals(0, LampColour.pack(new float[]{0f, 0f, 0f, 1f, 1f}));
    }
}
