package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Block lights (docs/plans/M3/lights.md): clusters keep the power and the place of what they replace. */
class LightClustersTest {
    private static final int WARM = 0xFF8C33, BLUE = 0x4DB3FF;

    @Test
    void aSingleTorchIsOneLightAtItsCentre() {
        var lights = LightClusters.cluster(List.of(new LightClusters.Emitter(3, 70, -5, 14, WARM)), 14f);
        assertEquals(1, lights.size());
        var l = lights.get(0);
        assertEquals(3.5f, l.x(), 1e-4);
        assertEquals(70.5f, l.y(), 1e-4);
        assertEquals(-4.5f, l.z(), 1e-4);
        assertEquals(0.4f, l.radius(), 1e-4);
        assertEquals(1, l.memberCount());
        assertEquals(14f * LightClusters.weight(14), l.r(), 1e-3);   // the red channel of 0xFF is 1
        assertEquals(16f + 0.4f, l.reach(), 1e-4);
    }

    @Test
    void aLavaLakeBecomesFewLightsAndKeepsItsTotalPower() {
        List<LightClusters.Emitter> lake = new ArrayList<>();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) lake.add(new LightClusters.Emitter(x, 10, z, 15, WARM));
        var lights = LightClusters.cluster(lake, 14f);
        assertEquals(16, lights.size(), "256 blocks in 4x4 cells of one layer");
        float total = 0;
        for (var l : lights) total += l.r();
        assertEquals(256 * 14f, total, 1e-2);
    }

    @Test
    void coloursAreNotMixed() {
        var lights = LightClusters.cluster(List.of(new LightClusters.Emitter(0, 0, 0, 15, WARM),
                new LightClusters.Emitter(1, 0, 0, 15, BLUE)), 10f);
        assertEquals(2, lights.size());
    }

    @Test
    void dimmerBlocksPullTheCentreLess() {
        var lights = LightClusters.cluster(List.of(new LightClusters.Emitter(0, 0, 0, 15, WARM),
                new LightClusters.Emitter(2, 0, 0, 5, WARM)), 10f);
        assertEquals(1, lights.size());
        // weights 1 and 1/9: centre at (0.5 + 2.5/9) / (1 + 1/9) = 0.7
        assertEquals(0.7f, lights.get(0).x(), 1e-3);
        assertEquals(0.4f + 1.8f, lights.get(0).radius(), 1e-3);   // the farthest member is 1.8 from the centre (2.5 - 0.7)
    }

    @Test
    void membersAreTheRealBlocksNotTheCentre() {
        // two lanterns 3 blocks apart in one cell: the centre is in the empty space between them, the members are not
        var lights = LightClusters.cluster(List.of(new LightClusters.Emitter(0, 0, 0, 15, WARM),
                new LightClusters.Emitter(3, 0, 0, 15, WARM)), 10f);
        assertEquals(1, lights.size());
        var l = lights.get(0);
        assertEquals(2, l.memberCount());
        assertEquals(2f, l.x(), 1e-4);
        assertEquals(0.5f, l.members()[0], 1e-4);
        assertEquals(3.5f, l.members()[4], 1e-4);
        assertEquals(2f, l.totalWeight(), 1e-4);
        assertEquals(1.5f + 0.4f, l.radius(), 1e-4);
    }
}
