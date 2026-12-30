package net.vulkanmod.halcyon.rt;

import net.minecraft.world.level.Level;
import net.vulkanmod.halcyon.api.WeatherSource;
import net.vulkanmod.vulkan.util.MappedBuffer;

/**
 * The frame's foliage sway values (docs/plans/M4/foliage.md), sampled once per frame before anything draws, so the raster, the traced
 * copy and the motion vectors agree. The wind is the world's where the camera is (halcyon:weather); worlds nobody knows the weather of have a light breeze that
 * rain and thunder make stronger. The sway distance is the player's setting; nothing sways until ray tracing runs.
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

    private static final double WRAP = 1024.0, ASK = 0.25;

    /** Raster uniforms: camera position mod 1024 and the sway distance; the wind (SwayWind). */
    public static final MappedBuffer UNIFORM = new MappedBuffer(16), DRIFT = new MappedBuffer(16), PUSH = new MappedBuffer(16);
    private static final SwayWind wind = new SwayWind();
    private static final float[] air = new float[WeatherSource.VALUES];
    private static double windX, windZ, turbulence, asked;
    private static boolean failed;
    private static long last;

    static float radius;
    static final float[] wrap = new float[3], now = new float[SwayWind.VALUES], previous = new float[SwayWind.VALUES];

    private SwayClock() {}

    public static int clamp(int blocks) { return Math.max(0, Math.min(96, blocks)); }

    /** Once per frame. freeze: the clock stands (game paused, or the reference view accumulating). */
    static void frame(Level level, double camX, double camY, double camZ, boolean freeze) {
        long n = System.nanoTime();
        double dt = last == 0 || freeze ? 0 : Math.min(0.1, (n - last) * 1e-9);
        last = n;
        if (n * 1e-9 - asked > ASK) {
            asked = n * 1e-9;
            ask(level, camX, camZ);
        }
        if (FIXED >= 0) {
            float at = FIXED, before = FIXED - STEP;
            if (!Float.isNaN(windFrame)) {
                at = FIXED + windFrame * WIND;
                before = Float.isNaN(windBefore) ? at : windBefore;
            }
            windBefore = Float.isNaN(windFrame) ? Float.NaN : at;
            wind.at(before, windX, windZ, turbulence);
            wind.write(previous);
            wind.at(at, windX, windZ, turbulence);
        } else {
            System.arraycopy(now, 0, previous, 0, now.length);
            wind.step(dt, windX, windZ, turbulence);
        }
        wind.write(now);
        radius = distance;
        wrap[0] = wrap(camX);
        wrap[1] = wrap(camY);
        wrap[2] = wrap(camZ);
        for (int i = 0; i < 3; i++) UNIFORM.putFloat(i * 4, wrap[i]);
        UNIFORM.putFloat(12, radius);
        for (int i = 0; i < 4; i++) {
            DRIFT.putFloat(i * 4, now[i]);
            PUSH.putFloat(i * 4, now[4 + i]);
        }
    }

    private static void ask(Level level, double x, double z) {
        try {
            if (!failed && HazeAir.here(level, x, z, air)) {
                windX = air[WeatherSource.WIND_X];
                windZ = air[WeatherSource.WIND_Z];
                turbulence = SwayWind.turbulence(air[WeatherSource.INSTABILITY], air[WeatherSource.RAIN], air[WeatherSource.STORM]);
                return;
            }
        } catch (Throwable t) {
            failed = true;
            net.vulkanmod.Initializer.LOGGER.error("Halcyon: the wind could not be asked for, a light breeze from now on", t);
        }
        double rain = level == null ? 0 : level.getRainLevel(1), storm = level == null ? 0 : level.getThunderLevel(1), speed = 3.5 + 4 * rain + 5 * storm;
        windX = 0.8 * speed;
        windZ = 0.6 * speed;
        turbulence = SwayWind.turbulence(0.3, rain, storm);
    }

    /** The sway distance in force this frame. */
    public static float radius() { return radius; }
    /** The wind the plants feel: blocks a second, and how unsteady it is. */
    public static String wind() { return String.format(java.util.Locale.ROOT, "%.1f blocks/s, turbulence %.2f", Math.hypot(windX, windZ), turbulence); }

    /** The wind the plants feel, blocks a second along x and z. */
    static double windX() { return windX; }
    static double windZ() { return windZ; }
    static double turbulence() { return turbulence; }

    /** v mod 1024, in [0, 1024). */
    static float wrap(double v) { return (float) (v - Math.floor(v / WRAP) * WRAP); }

    /** Nothing sways (ray tracing failed or is gone). */
    static void stop() {
        radius = 0;
        UNIFORM.putFloat(12, 0);
    }
}
