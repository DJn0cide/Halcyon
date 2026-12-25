package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.vulkanmod.halcyon.api.WeatherSource;

import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Damp air deep in caves (docs/plans/V2/fog.md): it begins halfway between the land and the lava and gets thicker and thicker down to there; most in lush caves, little in cold and dry
 * ones. The same for all of the near grid, from the biomes around the camera, and it changes slowly.
 */
final class CaveFog {
    /** Taken a block at the lava, in a common cave: one sees some 130 blocks far. */
    static final float THICKEST = 0.022f;
    /** Blocks between the places whose biomes count, and seconds until a change is there for the most part. */
    private static final int APART = 20;
    private static final double SLOW = 2.5, ASK = 0.25;

    private static final Map<Biome, Float> known = new IdentityHashMap<>();
    private static final float[] air = new float[WeatherSource.VALUES];
    private static Level of;
    private static double begins, lava, damp, toBegins, toLava, toDamp, asked, last;
    private static boolean here, on;

    private CaveFog() {}

    static boolean on() { return on; }

    /** How damp the caves of a biome are, 1: common. By its name, else by its climate: caves without a biome of their own have the land's above them. */
    static float damp(String name, float temperature, boolean rains) {
        if (has(name, "lush", "jungle", "fung", "mushroom", "moss", "swamp", "mangrove", "bayou")) return 1.8f;
        if (has(name, "ice_", "_ice", "icy", "frost", "frozen", "snow", "glac", "desert", "badlands", "mesa", "dune", "arid")) return 0.2f;
        if (has(name, "dripstone")) return 1.2f;
        if (!rains) return 0.3f;
        return temperature < 0.15f ? 0.3f : 1;
    }
    private static boolean has(String name, String... parts) {
        for (String p : parts) if (name.contains(p)) return true;
        return false;
    }

    /** Where it begins: halfway from the land down to the lava. */
    static double begins(double land, double lava) { return 0.5 * (land + lava); }

    /** Writes caveFog of farparams.glsl. */
    static void prepare(double x, double y, double z, ByteBuffer b) {
        Level level = Minecraft.getInstance().level;
        double now = System.nanoTime() * 1e-9, dt = Math.clamp(now - last, 0, 0.25);
        last = now;
        boolean anew = level != of;
        if (anew) { of = level; known.clear(); asked = 0; }
        if (now - asked > ASK) { asked = now; ask(level, x, y, z); }
        double k = anew ? 1 : 1 - Math.exp(-dt / SLOW);
        begins += (toBegins - begins) * k;
        lava += (toLava - lava) * k;
        damp += (toDamp - damp) * k;
        on = here && SkyQuality.fog.near && !SkyPass.airless() && y < begins + 48 && damp > 0.01;
        b.putFloat((float) begins).putFloat((float) (1 / Math.max(begins - lava, 1))).putFloat(on ? (float) (THICKEST * damp) : 0).putFloat(0);
    }

    private static void ask(Level level, double x, double y, double z) {
        here = level != null && level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        if (!here) return;
        toLava = HazeAir.lava(level, x, z);
        if (Double.isNaN(toLava)) toLava = level.getMinBuildHeight() + 10;           // the game's own caves
        toBegins = begins(HazeAir.here(level, x, z, air) ? air[WeatherSource.GROUND] : level.getSeaLevel(), toLava);
        if (y > toBegins + 200) return;
        double sum = 0;
        for (int i = 0; i < 27; i++) {
            int bx = (int) Math.floor(x) + (i % 3 - 1) * APART, by = (int) Math.floor(y) + (i / 3 % 3 - 1) * APART, bz = (int) Math.floor(z) + (i / 9 - 1) * APART;
            Holder<Biome> biome = level.getNoiseBiome(bx >> 2, by >> 2, bz >> 2);
            sum += known.computeIfAbsent(biome.value(), v -> damp(biome.unwrapKey().map(key -> key.location().getPath()).orElse(""), v.getBaseTemperature(), v.hasPrecipitation()));
        }
        toDamp = sum / 27;
    }
}
