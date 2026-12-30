package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
class ShaderAheadTest {
    /** Entering a world stood still for ten seconds: a small shader needed at once waited behind the large ones for later. */
    @Test void neededNowDoesNotWaitItsTurn() {
        CountDownLatch end = new CountDownLatch(1);
        var large = new ShaderAhead.Job<>(() -> { try { end.await(); } catch (InterruptedException e) { throw new RuntimeException(e); } return "large"; }).ahead();
        var small = new ShaderAhead.Job<>(() -> Thread.currentThread().getName()).ahead();
        assertEquals(Thread.currentThread().getName(), small.get("small"));
        end.countDown();
        assertEquals("large", large.get("large"));
    }

    @Test void builtOnce() {
        AtomicInteger times = new AtomicInteger();
        var job = new ShaderAhead.Job<>(times::incrementAndGet).ahead();
        for (int i = 0; i < 5; i++) assertEquals(1, job.get("job"));
        assertEquals(1, job.drop());
        assertEquals(1, times.get());
    }

    @Test void droppedBeforeItBeganIsNeverBuilt() {
        AtomicInteger times = new AtomicInteger();
        var job = new ShaderAhead.Job<>(times::incrementAndGet);
        assertNull(job.drop());
        job.run();
        assertEquals(0, times.get());
    }

    @Test void anErrorReachesTheOneWhoNeedsIt() {
        var job = new ShaderAhead.Job<String>(() -> { throw new IllegalStateException("bad shader"); }).ahead();
        assertEquals("bad shader", assertThrows(IllegalStateException.class, () -> job.get("job")).getMessage());
        assertNull(job.drop());
    }
}
