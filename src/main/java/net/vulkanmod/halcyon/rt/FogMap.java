package net.vulkanmod.halcyon.rt;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Where fog lies, 256 x 256 places of 32 blocks around the camera, fixed to the world (docs/plans/V2/fog.md): the land's shape from far land's columns (fog_ground.comp), then hollows and
 * open water by it and by the weather (fog_map.comp). An eighth of both a frame.
 */
final class FogMap {
    static final int SIZE = 256, TURNS = 8, PARAM_BYTES = 48;
    static final double WIDTH = SIZE * 32.0;
    /** The waves on top of the fog repeat after so many blocks; they wander so many a second. */
    private static final double WAVES = 512, WANDER = 0.6;

    private static ImageStage groundStage, mapStage;
    private static long[] ground, map;
    private static int turn;
    private static double lastX = Double.NaN, lastZ;
    private static boolean on;

    private FogMap() {}

    /** There is fog in reach, and the player wants to see it. */
    static boolean on() { return on; }
    /** In a world of smoke the map of its lava: the shaders read either at the same place. */
    static long view() { return Smoke.on() ? Smoke.map() : map == null ? SkyPass.transView() : map[2]; }
    static long sampler() { return Smoke.on() ? Smoke.sampler() : mapStage == null ? SkyPass.sampler() : mapStage.repeating(); }

    /** Writes fogAt and fogWaves of farparams.glsl; under: no fog here whatever the weather (deep below ground, no air). */
    static void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, long params, double x, double z, HazeAir air, boolean under, ByteBuffer b) {
        WeatherGrid.Grids a = air.after(), c = air.before();
        float top = a == null ? -1e9f : Math.max(a.fog(), c == null ? -1e9f : c.fog());
        on = SkyQuality.fog != SkyQuality.Fog.OFF && !under && air.on() > 0 && top > -1e8f;
        double drift = air.seconds() * WANDER;
        b.putFloat(CloudPass.within(x, WIDTH)).putFloat(CloudPass.within(z, WIDTH)).putFloat(on ? (float) (1 / WIDTH) : 0).putFloat(top);
        b.putFloat((float) (CloudPass.within(x - drift, WAVES) * 2 * Math.PI)).putFloat((float) (CloudPass.within(z + 0.4 * drift, WAVES) * 2 * Math.PI)).putFloat(0).putFloat(0);
        if (!on) { lastX = Double.NaN; return; }
        boolean anew = !(Math.max(Math.abs(x - lastX), Math.abs(z - lastZ)) < 300);
        if (map == null) {
            groundStage = new ImageStage("fog_ground.comp", "fog ground", 0, 1, false, 16, 1);
            mapStage = new ImageStage("fog_map.comp", "fog map", 3, 1, false, 16, 1).repeating(0).linear(1, 2);
            ground = FarPass.table(SIZE, SIZE, VK_FORMAT_R16G16B16A16_SFLOAT);
            map = FarPass.table(SIZE, SIZE, VK_FORMAT_R16G16B16A16_SFLOAT);
            CloudPass.toGeneral(cb, outer, ground, map);
            anew = true;
        }
        lastX = x;
        lastZ = z;
        turn = (turn + 1) % TURNS;
        try (MemoryStack stack = outer.push()) {
            int rows = anew ? SIZE : SIZE / TURNS;
            ByteBuffer push = stack.calloc(16).putLong(0, params).putInt(8, anew ? 0 : turn * rows);
            groundStage.record(cb, slot, 0, stack, new long[0], new long[]{ground[2]}, 0, 0, SIZE, rows, push);
            CloudPass.barrier(cb, stack);
            mapStage.record(cb, slot, 0, stack, new long[]{ground[2], air.view(0), air.view(1)}, new long[]{map[2]}, 0, 0, SIZE, rows, push);
            CloudPass.barrier(cb, stack);
        }
    }

    static void close() {
        if (map == null) return;
        groundStage.close();
        mapStage.close();
        CloudPass.destroy(ground);
        CloudPass.destroy(map);
        ground = map = null;
        lastX = Double.NaN;
        on = false;
    }
}
