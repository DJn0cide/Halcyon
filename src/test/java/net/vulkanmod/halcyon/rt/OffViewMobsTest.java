package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OffViewMobsTest {
    @Test
    void halfIsHalfTheSimulationDistance() {
        assertEquals(64 * 64, OffViewMobs.limitSqr(OffViewMobs.Range.HALF, 16, 8));
        assertEquals(48 * 48, OffViewMobs.limitSqr(OffViewMobs.Range.HALF, 6, 12));   // never past half of what is drawn
        assertEquals(Double.POSITIVE_INFINITY, OffViewMobs.limitSqr(OffViewMobs.Range.FULL, 16, 8));
    }

    @Test
    void unknownNamesGiveTheDefault() {
        assertEquals(OffViewMobs.Range.HALF, OffViewMobs.Range.parse("half"));
        assertEquals(OffViewMobs.Range.FULL, OffViewMobs.Range.parse(null));
        assertEquals(OffViewMobs.Range.FULL, OffViewMobs.Range.parse("some"));
    }
}
