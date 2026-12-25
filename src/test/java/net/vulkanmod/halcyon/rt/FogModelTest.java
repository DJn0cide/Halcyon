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
        assertEquals(WeatherSource.VALUES, 25);
    }
}
