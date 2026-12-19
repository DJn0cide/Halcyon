package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which unseen sections are left out, and when the camera counts as underground. */
class CaveCutTest {
    @Test
    void cutsOnlyFarSectionsWhollyBelowTheGround() {
        assertTrue(CaveCut.cut(8, 9, 47, 64));
        assertFalse(CaveCut.cut(8, 8, 47, 64), "within the radius");
        assertFalse(CaveCut.cut(8, 9, 63, 64), "within the margin below ground");
        assertFalse(CaveCut.cut(0, 30, -40, 64), "0 turns it off");
    }

    @Test
    void undergroundHasHysteresis() {
        assertFalse(CaveCut.underground(false, 66.6, 64), "standing on the ground");
        assertFalse(CaveCut.underground(false, 63.5, 64), "not yet");
        assertTrue(CaveCut.underground(false, 62, 64));
        assertTrue(CaveCut.underground(true, 64.5, 64), "stays until clearly out");
        assertFalse(CaveCut.underground(true, 65, 64));
    }
}
