package net.vulkanmod.halcyon.rt;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Vertices stay in place, and an area keeps its number, for as long as any structure was built from them. */
class VertexPinsTest {
    @Test
    void aSegmentIsHeldUntilTheLastStructureLetsGo() {
        VertexPins pins = new VertexPins();
        long[] geometry = {AreaAddresses.encode(3, 0), AreaAddresses.encode(900, 640)};
        pins.hold(geometry);
        pins.hold(geometry);   // the compacted copy of the same structure
        pins.release(geometry);
        assertTrue(pins.held(3, 0));
        assertTrue(pins.held(900, 640));
        assertFalse(pins.held(900, 0));
        assertTrue(pins.areaHeld(900));
        pins.release(geometry);
        assertFalse(pins.held(3, 0));
        assertFalse(pins.areaHeld(900));
        assertEquals(0, pins.size());
    }

    @Test
    void anAreaNumberIsUsedAgainOnlyWhenNothingPointsAtIt() {
        int area = AreaAddresses.register();
        AreaAddresses.set(area, 77);
        AreaAddresses.free(area);
        assertEquals(0, AreaAddresses.handle(area));
        AreaAddresses.recycle(a -> a == area);        // still held
        int other = AreaAddresses.register();
        assertNotEquals(area, other);
        AreaAddresses.recycle(a -> false);
        assertEquals(area, AreaAddresses.register());
        int count = AreaAddresses.count();
        for (int i = 0; i < 100; i++) {               // a long flight: areas come and go, the table does not grow
            AreaAddresses.free(AreaAddresses.register());
            AreaAddresses.recycle(a -> false);
        }
        assertTrue(AreaAddresses.count() <= count + 1);
    }
}
