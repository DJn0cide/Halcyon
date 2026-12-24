package net.vulkanmod.halcyon.rt;

import com.farfield.core.FarTile;
import com.farfield.core.FarView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FarQualityTest {
    @Test
    void everyDistanceIsReachedAtEveryDetail() {
        for (int half : new int[]{4, 8, 16}) for (int chunks : FarQuality.DISTANCES) {
            if (chunks == 0) continue;
            int levels = FarQuality.levels(half, chunks);
            assertEquals(chunks * 16, new FarView(half, levels).reach(), half + " " + chunks);
            assertTrue(levels <= FarQuality.MOST_LEVELS && levels < FarTile.CAVES);
            assertTrue(FarQuality.caveLevels(half) <= levels);
        }
        assertEquals(8, FarQuality.levels(8, FarQuality.USUAL));      // what everything was measured with
    }

    @Test
    void oddDistancesGoToOneThatIsOffered() {
        assertEquals(0, FarQuality.distance(0));
        assertEquals(0, FarQuality.distance(-5));
        assertEquals(256, FarQuality.distance(3));
        assertEquals(2048, FarQuality.distance(4000));
        assertEquals(8192, FarQuality.distance(1 << 30));
    }

    @Test
    void littleMemoryGivesLowDetail() {
        assertEquals(FarQuality.Detail.LOW, FarQuality.automatic(6L << 30));
        assertEquals(FarQuality.Detail.HIGH, FarQuality.automatic((8L << 30) - (300L << 20)));
    }
}
