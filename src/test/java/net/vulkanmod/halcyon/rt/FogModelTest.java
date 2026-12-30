package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FogModelTest {
    private static float valley(String air) { return FogModel.valley(HazeAir.parse(air), 0); }
    private static float steam(String air) { return FogModel.steam(HazeAir.parse(air), 0); }

    @Test
    void clearDampNightsFillHollows() {
        assertTrue(valley("temp:9;damp:0.97;plants:1;chill:7") > 0.9);
        assertEquals(0, valley("temp:9;damp:0.97;plants:1"), "no chill: day, wind or clouds");
        assertEquals(0, valley("temp:9;damp:0.5;plants:1;chill:7"), "dry air");
        assertEquals(0, valley("temp:9;damp:0.97;chill:7"), "bare ground");
    }

    @Test
    void warmWaterSteamsIntoColdStillAir() {
        assertTrue(steam("temp:4;lake:16;wind:1") > 0.9);
        assertEquals(0, steam("temp:15;lake:16;wind:1"));
        assertEquals(0, steam("temp:4;lake:16;wind:9"), "wind");
        assertEquals(0, steam("temp:-15;lake:-1;wind:1"), "ice");
    }

    @Test
    void theCardGetsBoth() {
        float[] v = HazeAir.parse("temp:4;damp:0.97;plants:1;chill:7;lake:16"), haze = new float[4], cloud = new float[CloudModel.VALUES];
        HazeModel.haze(v, 0, haze, 0);
        CloudModel.cloud(v, 0, cloud, 0);
        assertEquals(FogModel.valley(v, 0), haze[HazeModel.FOG]);
        assertEquals(FogModel.steam(v, 0), cloud[CloudModel.STEAM]);
        assertEquals(WeatherSource.VALUES, 29);
        assertEquals(FogModel.forest(v, 0), cloud[CloudModel.FOREST]);
    }

    @Test
    void dampForestsHoldFog() {
        assertTrue(FogModel.forest(HazeAir.parse("temp:24;damp:0.9;plants:1;breath:5"), 0) > 0.9, "a jungle's evening");
        assertEquals(0, FogModel.forest(HazeAir.parse("temp:18;damp:0.5;plants:1;breath:1.2"), 0), "a dry noon");
        assertEquals(0, FogModel.forest(HazeAir.parse("temp:18;damp:0.95;breath:4"), 0), "no plants");
    }

    @Test
    void deepCavesByTheirBiome() {
        assertEquals(1, CaveFog.damp("plains", 0.8f, true));
        assertTrue(CaveFog.damp("lush_caves", 0.5f, true) > 1.5);
        for (String dry : new String[]{"desert", "eroded_badlands", "ice_spikes", "snowy_taiga", "frozen_peaks"}) assertTrue(CaveFog.damp(dry, 0.5f, true) < 0.5, dry);
        assertTrue(CaveFog.damp("savanna", 2, false) < 0.5);
        assertTrue(CaveFog.damp("grove", -0.2f, true) < 0.5);
        assertEquals(-216, CaveFog.begins(63, -495));
    }
}
