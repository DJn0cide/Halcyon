package net.vulkanmod.halcyon.bench;

import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The air flood that tells open caves from sealed ones. */
class SectionCensusTest {
    /** 5x5x5 of rock with a shaft from the top down to a gallery, and one buried pocket. */
    @Test
    void floodReachesConnectedAirOnly() {
        BitSet open = new BitSet();
        for (int y = 2; y < 5; y++) open.set(at(1, y, 1));
        open.set(at(2, 2, 1));
        open.set(at(4, 0, 4));
        BitSet reached = SectionCensus.flood(open, 5, 5, 5, false);
        assertTrue(reached.get(at(2, 2, 1)));
        assertEquals(4, reached.cardinality());
        assertFalse(reached.get(at(4, 0, 4)));
    }

    @Test
    void sidesCanCountAsAWayOut() {
        BitSet open = new BitSet();
        open.set(at(4, 0, 4));
        assertEquals(0, SectionCensus.flood(open, 5, 5, 5, false).cardinality());
        assertEquals(1, SectionCensus.flood(open, 5, 5, 5, true).cardinality());
    }

    private static int at(int x, int y, int z) {
        return (y * 5 + z) * 5 + x;
    }
}
