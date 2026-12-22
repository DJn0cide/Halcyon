package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.util.MappedBuffer;

/**
 * The frame's foliage sway values (docs/plans/M4/foliage.md), sampled once per frame before anything draws, so the raster, the traced
 * copy and the motion vectors agree. The sway distance is the player's setting; nothing sways until ray tracing runs.
 */
public final class SwayClock {
    /** The setting, in blocks: 0 is off, 96 the ceiling. -Dhalcyon.sway=N wins over the saved value. */
    public static volatile int distance = clamp(Integer.getInteger("halcyon.sway", 48));
    /** Dev: a fixed time in seconds (-Dhalcyon.swayTime=s), for captures that must repeat. */
    private static final float FIXED = Float.parseFloat(System.getProperty("halcyon.swayTime", "-1"));
    /** Dev: with a fixed time, how long ago "last frame" was, for the motion vector check (bench m47-motion). */
    private static final float STEP = Float.parseFloat(System.getProperty("halcyon.swayStep", "0"));
    /** Bench (scene setting wind=1): the fixed time moves on by WIND a frame and is this many frames before (negative) or after FIXED; NaN = stands. */
    public static float windFrame = Float.NaN;
    private static final float WIND = 1f / 120f;
    private static float windBefore = Float.NaN;

    private static final double PERIOD = 600.0, WRAP = 1024.0;

    /** Raster uniform: camera position mod 1024, time. */
    public static final MappedBuffer UNIFORM = new MappedBuffer(16);
    private static double time;
    private static long last;

    static float now, previous, radius;
    static final float[] wrap = new float[3];

    private SwayClock() {}

    public static int clamp(int blocks) { return Math.max(0, Math.min(96, blocks)); }

    /** The sway distance in force this frame. */
    public static float radius() { return radius; }

    /** Once per frame. freeze: the clock stands (game paused, or the reference view accumulating). */
    static void frame(double camX, double camY, double camZ, boolean freeze) {
        long n = System.nanoTime();
        double dt = last == 0 || freeze ? 0 : Math.min(0.1, (n - last) * 1e-9);
        last = n;
        previous = now;
        time = (time + dt) % PERIOD;
        now = (float) time;
        if (FIXED >= 0) {
            now = FIXED;
            previous = FIXED - STEP;
            if (!Float.isNaN(windFrame)) {
                now = FIXED + windFrame * WIND;
                previous = Float.isNaN(windBefore) ? now : windBefore;
            }
            windBefore = Float.isNaN(windFrame) ? Float.NaN : now;
        }
        radius = distance;
        wrap[0] = wrap(camX);
        wrap[1] = wrap(camY);
        wrap[2] = wrap(camZ);
        for (int i = 0; i < 3; i++) UNIFORM.putFloat(i * 4, wrap[i]);
        UNIFORM.putFloat(12, now);
    }

    /** v mod 1024, in [0, 1024). */
    static float wrap(double v) { return (float) (v - Math.floor(v / WRAP) * WRAP); }

    /** Nothing sways (ray tracing failed or is gone). */
    static void stop() { radius = 0; }
}
