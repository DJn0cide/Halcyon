package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.vulkanmod.halcyon.api.WeatherSource;

import java.nio.ByteBuffer;

/** The water around the camera (docs/plans/V2/water.md): what is in it, and how deep below its surface the eye is. For waterHere in farparams.glsl. */
final class WaterHere {
    static final int PARAM_BYTES = 16;
    /** Small plants in the open sea. */
    static final float SEA = 0.03f;
    private static final double SLOW = 1.5, ASK = 0.25;
    private static final float[] air = new float[WeatherSource.VALUES];
    private static final float[] to = {0, SEA, 0}, now = {0, SEA, 0};
    private static Level of;
    private static double asked, last;
    private static float depth;

    private WaterHere() {}

    /** Blocks of water over the eye, 0 when it is not in water. */
    static float depth() { return depth; }

    static void prepare(double x, double y, double z, ByteBuffer b) {
        Level level = Minecraft.getInstance().level;
        double t = System.nanoTime() * 1e-9, dt = Math.clamp(t - last, 0, 0.25);
        last = t;
        boolean anew = level != of;
        of = level;
        if (level != null && (anew || t - asked > ASK)) { asked = t; ask(level, x, y, z); }
        double k = anew ? 1 : 1 - Math.exp(-dt / SLOW);
        for (int i = 0; i < 3; i++) { now[i] += (float) ((to[i] - now[i]) * k); b.putFloat(now[i]); }
        depth = level != null && ShadePass.cameraInWater() ? above(level, x, y, z) : 0;
        if (depth >= 0 && ShadePass.cameraInWater() && WavePass.over() != 0) {       // under open sea: up to the wave
            double flat = WavePass.level();
            if (y > flat - 1 || Math.abs(y + depth - flat) < 0.3) depth = (float) Math.max(flat + WavePass.over() - y, 0.01);
        }
        b.putFloat(depth);
    }

    private static void ask(Level level, double x, double y, double z) {
        if (HazeAir.here(level, x, z, air)) { System.arraycopy(air, WeatherSource.DIRT, to, 0, 3); return; }
        Holder<Biome> biome = level.getBiome(BlockPos.containing(x, y, z));       // a world nobody knows the water of
        float[] v = of(biome.unwrapKey().map(key -> key.location().getPath()).orElse(""));
        System.arraycopy(v, 0, to, 0, 3);
    }

    private static int roomX, roomZ;
    private static long roomAsked;
    private static int roomColumn;
    /** Blocks of water over an eye that is not in water: in a room of glass, a cave under the sea; 0: none. */
    static float room(double x, double y, double z) {
        Level level = Minecraft.getInstance().level;
        if (level == null || ShadePass.cameraInWater()) return 0;
        int bx = net.minecraft.util.Mth.floor(x), bz = net.minecraft.util.Mth.floor(z);
        long t = System.nanoTime();
        if (bx != roomX || bz != roomZ || t - roomAsked > 250_000_000L) {
            roomX = bx; roomZ = bz; roomAsked = t;
            var chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, ChunkStatus.FULL, false);
            roomColumn = chunk instanceof LevelChunk c && !c.isEmpty() ? WaterColumn.of(c, bx, bz) : WaterColumn.NONE;
        }
        return (float) Math.max(0, WaterColumn.over(roomColumn, y));
    }

    /** By a biome's name: earth, plants, peat. */
    static float[] of(String name) {
        if (has(name, "swamp", "mangrove", "bayou", "marsh", "bog")) return new float[] {0.12f, 0.6f, 0.5f};
        if (has(name, "warm", "tropic", "coral")) return new float[] {0.01f, 0.04f, 0};
        if (name.contains("deep")) return new float[] {0, SEA, 0};
        if (name.contains("ocean")) return new float[] {0.01f, 0.1f, 0};
        if (has(name, "desert", "badlands", "savanna", "mesa")) return new float[] {0.45f, 0.08f, 0};
        return new float[] {0.15f, 0.12f, 0.03f};
    }
    private static boolean has(String name, String... parts) {
        for (String p : parts) if (name.contains(p)) return true;
        return false;
    }

    private static float above(Level level, double x, double y, double z) {
        var at = BlockPos.containing(x, y, z).mutable();
        var chunk = level.getChunkSource().getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.FULL, false);
        if (chunk instanceof LevelChunk c && !c.isEmpty()) {         // all the water up there: a room of air on the way is not the surface
            double over = WaterColumn.over(WaterColumn.of(c, at.getX(), at.getZ()), y);
            if (over > 0) return (float) over;
        }
        int most = level.getMaxBuildHeight();
        while (at.getY() < most && level.getFluidState(at.above()).is(FluidTags.WATER)) at.move(0, 1, 0);
        return (float) Math.max(0, at.getY() + level.getFluidState(at).getHeight(level, at) - y);
    }
}
