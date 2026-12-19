package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The order chunk columns are built in when they are out of view. */
class OffViewMeshingTest {
    @Test
    void theBuildBudgetFollowsTimeNotFrames() {
        double atHighFrameRate = 0;
        for (int i = 0; i < 1000; i++) atHighFrameRate += OffViewMeshing.refill(0, 0.0005);
        assertEquals(500, atHighFrameRate, 1e-6);
        assertEquals(10, OffViewMeshing.refill(0, 0.01), 1e-6);
        assertEquals(16, OffViewMeshing.refill(10, 5), 1e-6, "a stall must not buy a burst");
    }

    @Test
    void aBlockChangeTouchesTheSectionsThatShareItsFaces() {
        assertEquals(1, OffViewMeshing.touched(8, 8, 8).size());
        assertEquals(2, OffViewMeshing.touched(0, 8, 8).size());
        assertEquals(8, OffViewMeshing.touched(15, 0, -1).size());
    }

    @Test
    void coversEveryColumnOnceNearestFirst() {
        int[][] order = OffViewMeshing.nearestFirst(3);
        assertEquals(49, order.length);
        assertArrayEquals(new int[]{0, 0}, order[0]);
        Set<String> seen = new HashSet<>();
        int last = 0;
        for (int[] o : order) {
            seen.add(o[0] + "," + o[1]);
            assertTrue(Math.abs(o[0]) <= 3 && Math.abs(o[1]) <= 3);
            int d = o[0] * o[0] + o[1] * o[1];
            assertTrue(d >= last, "not nearest first");
            last = d;
        }
        assertEquals(49, seen.size());
    }
}
