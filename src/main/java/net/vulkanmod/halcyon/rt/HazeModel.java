package net.vulkanmod.halcyon.rt;

import static net.vulkanmod.halcyon.api.WeatherSource.*;

/** How much haze the air of a place makes. The numbers are first values, to be tuned by eye (design of the weather, section 8). */
final class HazeModel {
    static final int VALUES = 4, FOG = 3;
    /** Times the dust of the sky's own, very clear air: an ordinary day at 60 % humidity. */
    private static final double ORDINARY = 4;
    /** Damp particles swell up to here; above lies the shallow layer at the ground that is damp every other night, and that is fog (W4). */
    private static final double DAMPEST = 0.95;

    private HazeModel() {}

    /** Writes: times the sky's own dust at the ground, height in km over which it thins, the ground's y, how much fog hollows hold. */
    static void haze(float[] v, int from, float[] out, int to) {
        double t = v[from + TEMPERATURE], rh = Math.clamp(relative(t, v[from + DEW_POINT]), 0, 1);
        double wind = Math.min(1, Math.hypot(v[from + WIND_X], v[from + WIND_Z]) / 8), s = Math.clamp((rh - 0.2) / 0.3, 0, 1), dry = 1 - s * s * (3 - 2 * s);
        // from plants, from spray, from dry ground
        double particles = 1 + 0.4 * v[from + PLANTS] + 0.5 * v[from + WATER] * wind + 0.5 * dry * (1 - v[from + WATER]) * wind;
        double cold = Math.clamp((t + 7) / 4, 0, 1);            // little is in frozen air: half from -7 on
        particles *= 0.5 + 0.5 * cold;
        out[to] = (float) (ORDINARY * particles * Math.pow((1 - Math.min(rh, DAMPEST)) / 0.4, -0.6));
        out[to + 1] = (float) Math.max(0.1, 1.5 + (v[from + LID_HEIGHT] / 1000 - 1.5) * v[from + LID_STRENGTH]);
        out[to + 2] = v[from + GROUND];
        out[to + FOG] = FogModel.valley(v, from);
    }

    /** Relative humidity from temperature and dew point, degC (Magnus). */
    static double relative(double t, double dewPoint) { return Math.exp(17.62 * dewPoint / (243.12 + dewPoint) - 17.62 * t / (243.12 + t)); }
}
