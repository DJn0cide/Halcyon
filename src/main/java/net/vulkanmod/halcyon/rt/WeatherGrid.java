package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;

import java.util.concurrent.Executor;

/**
 * The haze and the clouds of the land around the camera, in time: three squares of 64 x 64 points, 256, 1,024 and 4,096 blocks apart, for the mark of the world's clock before now and the one after.
 * Between them the shader blends, so the picture is never late. Asked for on a worker thread. No Vulkan here: {@link HazeAir} brings it to the card.
 */
final class WeatherGrid {
    static final int WATER = 8, ACROSS = 64, GRIDS = 3, POINTS = GRIDS * ACROSS * ACROSS;
    static final int[] STEP = {256, 1024, 4096};
    static final double MARK = 10, FADE = 2;
    /** The clock may run this much faster or slower than the frame before it counts as set. */
    private static final double JUMP = 5;

    interface Ask { void fill(double seconds, double x0, double z0, double step, int across, float[] out); }

    /** time: the clock's seconds it is meant for; corners: x, z of each square; haze, clouds: HazeModel.VALUES and CloudModel.VALUES a point; water: earth, plants, peat, nothing, wind x and z, how unsteady it is, nothing; low, high: between which heights there are low clouds (low above high: none), fog: no fog lies higher (far below everything: none); middle, ice: are there any of the layers above. */
    record Grids(double time, double[] corners, float[] haze, float[] clouds, float[] water, float low, float high, float fog, boolean middle, boolean ice, float rain, boolean jumped) {}

    private final Executor worker;
    private final Grids[] shown = new Grids[2];
    private int after;
    private volatile Grids ready;
    private volatile boolean failed;
    private boolean asked, askedAnew, blendByWall;
    private int round;
    private double lastNow = Double.NaN, lastWall, moved, fadeFrom, now, wall, on;

    WeatherGrid(Executor worker) { this.worker = worker; }

    static long mark(double seconds) { return (long) Math.floor(seconds / MARK); }
    /** Where a square begins: the eye is between its two middle points. */
    static double corner(double eye, double step) { return (Math.floor(eye / step) - ACROSS / 2) * step; }

    /** Which image shows the later mark; the other one shows the earlier. */
    int afterIndex() { return after; }
    Grids before() { return shown[1 - after]; }
    Grids after() { return shown[after]; }
    /** Between the two, 0 to 1. */
    float weight() {
        if (before() == null) return 1;
        double w = blendByWall ? (wall - fadeFrom) / FADE : (now - before().time) / (after().time - before().time);
        return (float) Math.clamp(w, 0, 1);
    }
    /** How much of all this counts: 0 where nobody knows the weather. */
    float on() { return (float) on; }

    /** One of the clouds' numbers where the eye is, blended as the picture is. */
    float cloud(int value) {
        if (after() == null) return 0;
        int i = ((ACROSS / 2) * ACROSS + ACROSS / 2) * CloudModel.VALUES + value;
        float a = after().clouds[i];
        return before() == null ? a : before().clouds[i] + (a - before().clouds[i]) * weight();
    }

    float dust() {
        if (after() == null) return 1;
        int i = ((ACROSS / 2) * ACROSS + ACROSS / 2) * HazeModel.VALUES;
        float a = after().haze[i], b = before() == null ? a : before().haze[i] + (a - before().haze[i]) * weight();
        return 1 + (b - 1) * on();
    }

    /** Once a frame. now: the world's clock, wall: real seconds, ask: null when nobody can be asked. True: {@link #after} is new and has to go to its image. */
    boolean update(double now, double wall, double x, double z, Ask ask) {
        double dt = Double.isNaN(lastNow) ? 0 : Math.clamp(wall - lastWall, 0, 0.25);
        // A clock that stands still (gamerule, pause) never reaches the next mark: the same moment is asked anew, so what a command changes is seen
        if (now != lastNow) moved = wall;
        boolean set = !Double.isNaN(lastNow) && Math.abs(now - lastNow) > JUMP || wall - moved > MARK;
        if (set) moved = wall;
        this.now = lastNow = now;
        this.wall = lastWall = wall;
        boolean can = ask != null && !failed;
        on = Math.clamp(on + (can && after() != null ? dt : -dt) / FADE, 0, 1);
        if (!can) {
            if (on == 0) { shown[0] = shown[1] = null; }
            round++;
            ready = null;
            asked = false;
            return false;
        }
        Grids a = after(), r = ready;
        boolean away = a != null && away(a, x, z);
        if (set || away && !(asked && askedAnew)) { round++; ready = r = null; asked = false; }
        boolean take = r != null && (r.jumped || a == null || now >= a.time);
        if (take) {
            boolean near = a != null && off(a, x, z) < 0.85;
            after = 1 - after;
            shown[after] = r;
            if (!near) shown[1 - after] = null;         // what was shown lies elsewhere: nothing to blend with
            blendByWall = r.jumped;
            fadeFrom = wall;
            ready = null;
            asked = false;
        }
        if (!asked) {
            Grids last = after();
            boolean anew = last == null || set || away(last, x, z) || now > last.time + MARK;
            double time = anew ? (mark(now) + 1) * MARK : last.time + MARK;
            int mine = round;
            asked = true;
            askedAnew = anew;
            worker.execute(() -> {
                try {
                    Grids g = make(time, x, z, ask, anew);
                    if (mine == round) ready = g;
                } catch (Throwable t) {
                    failed = true;
                    net.vulkanmod.Initializer.LOGGER.error("Halcyon: the weather could not be asked for, plain air from now on", t);
                }
            });
        }
        return take;
    }

    private static boolean away(Grids g, double x, double z) { return off(g, x, z) > 0.5; }
    /** How far off the middle of the finest square, 1 at its edge. */
    private static double off(Grids g, double x, double z) {
        double half = ACROSS / 2.0 * STEP[0];
        return Math.max(Math.abs(x - g.corners[0] - half), Math.abs(z - g.corners[1] - half)) / half;
    }

    private static int off(int point) { return Math.abs(point - ACROSS / 2); }

    private static Grids make(double time, double x, double z, Ask ask, boolean jumped) {
        double[] corners = new double[2 * GRIDS];
        float[] air = new float[ACROSS * ACROSS * WeatherSource.VALUES], haze = new float[POINTS * HazeModel.VALUES], clouds = new float[POINTS * CloudModel.VALUES], water = new float[POINTS * WATER];
        float low = 1e9f, high = -1e9f, fog = -1e9f, middle = 0, ice = 0, rain = 0;
        for (int g = 0; g < GRIDS; g++) {
            corners[2 * g] = corner(x, STEP[g]);
            corners[2 * g + 1] = corner(z, STEP[g]);
            ask.fill(time, corners[2 * g], corners[2 * g + 1], STEP[g], ACROSS, air);
            for (int i = 0; i < ACROSS * ACROSS; i++) {
                HazeModel.haze(air, i * WeatherSource.VALUES, haze, (g * ACROSS * ACROSS + i) * HazeModel.VALUES);
                CloudModel.cloud(air, i * WeatherSource.VALUES, clouds, (g * ACROSS * ACROSS + i) * CloudModel.VALUES);
                int v = i * WeatherSource.VALUES, w = (g * ACROSS * ACROSS + i) * WATER;
                System.arraycopy(air, v + WeatherSource.DIRT, water, w, 3);
                water[w + 4] = air[v + WeatherSource.WIND_X];
                water[w + 5] = air[v + WeatherSource.WIND_Z];
                water[w + 6] = (float) SwayWind.turbulence(air[v + WeatherSource.INSTABILITY], air[v + WeatherSource.RAIN], air[v + WeatherSource.STORM]);
                int c = (g * ACROSS * ACROSS + i) * CloudModel.VALUES;
                int h = (g * ACROSS * ACROSS + i) * HazeModel.VALUES;
                if (g == 0 && Math.max(clouds[c + CloudModel.FOREST], Math.max(haze[h + HazeModel.FOG], clouds[c + CloudModel.STEAM])) > 0.01f) fog = Math.max(fog, haze[h + 2] + FogModel.HIGHEST);
                middle = Math.max(middle, clouds[c + CloudModel.MID_COVER]);
                ice = Math.max(ice, clouds[c + CloudModel.HIGH_COVER]);
                rain = Math.max(rain, clouds[c + CloudModel.WET] > 0.05f ? clouds[c + CloudModel.WET] : 0);          // less makes no rain under it
                if (clouds[c + CloudModel.COVER] <= 0.001f || g == 2 && off(i % ACROSS) + off(i / ACROSS) > 16) continue;       // the widest square: what can be seen above the horizon
                low = Math.min(low, clouds[c + CloudModel.BASE]);
                high = Math.max(high, clouds[c + CloudModel.BASE] + clouds[c + CloudModel.THICK]);
            }
        }
        return new Grids(time, corners, haze, clouds, water, low, high, fog, middle > 0.01f, ice > 0.01f, rain, jumped);
    }
}
