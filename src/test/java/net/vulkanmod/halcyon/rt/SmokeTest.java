package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SmokeTest {
    /** The user's design: some 50 blocks over the lava, 130 halfway up, 400 and more under the roof. */
    @Test
    void seesAsFarAsPlanned() {
        assertEquals(50, Smoke.sees(0, 1), 5);
        assertEquals(135, Smoke.sees(0.5, 1), 14);
        assertTrue(Smoke.sees(1, 1) >= 400);
        assertTrue(Smoke.sees(0, SkyQuality.NetherSmoke.THICK.amount) < 30);
        assertEquals(0, SkyQuality.NetherSmoke.OFF.amount);
    }

    @Test
    void shaderThinsTheSame() throws Exception {
        String s = Files.readString(Path.of("src/main/resources/assets/vulkanmod/halcyon/smoke.glsl"));
        assertTrue(s.contains("SMOKE_THINS = " + Smoke.THINS + ";"));
    }

    @Test
    void biomes() {
        var basalt = Smoke.kind("basalt_deltas", 0x685F70);
        var soul = Smoke.kind("soul_sand_valley", 0x1B4745);
        var wastes = Smoke.kind("nether_wastes", 0x330808);
        assertTrue(basalt.amount() > wastes.amount() && soul.amount() < wastes.amount());
        assertEquals(1, Smoke.kind("some_mods_own", 0).amount());
        assertEquals(basalt.r(), basalt.b(), 0.05, "grey");
        assertTrue(soul.b() > soul.r() + 0.1, "bluish");
        assertTrue(wastes.r() > wastes.b());
    }

    @Test
    void lavaAsTheGame() {
        assertEquals(1, LavaPass.sees(false));
        assertEquals(5, LavaPass.sees(true));
    }
}
