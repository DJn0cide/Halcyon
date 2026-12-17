package net.vulkanmod.halcyon.prof;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The numbers every result is judged on (docs/profiler). */
class FrameStatsTest {
    @Test
    void averageMaxAndOnePercentLow() {
        FrameStats s = new FrameStats();
        for (int i = 0; i < 198; i++) s.add(10);
        s.add(30);
        s.add(50);
        assertEquals(10.3, s.average(), 1e-9);
        assertEquals(40, s.low1(), 1e-9);   // mean of the slowest 1% (2 of 200 frames)
        assertEquals(50, s.max(), 1e-9);
        assertEquals(200, s.count());
    }

    @Test
    void fewerThanAHundredFramesStillUsesOne() {
        FrameStats s = new FrameStats();
        s.add(5);
        s.add(7);
        assertEquals(7, s.low1(), 1e-9);
    }

    @Test
    void emptyIsZero() {
        FrameStats s = new FrameStats();
        assertEquals(0, s.average());
        assertEquals(0, s.low1());
        assertEquals(0, s.max());
    }
}
