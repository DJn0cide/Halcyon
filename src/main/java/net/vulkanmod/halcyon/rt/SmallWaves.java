package net.vulkanmod.halcyon.rt;

import java.nio.ByteBuffer;
import java.util.Random;

/**
 * Waves of 0.15 to 12 blocks (docs/plans/V2/water.md, "Waves"): only drawn, never felt. Three tiles that repeat, 4, 16 and 64 blocks wide, 24 waves in each. How steep they are where
 * is up to the wind there (smallwaves.glsl); those that run with the wind at the eye are the strongest. Gusts are patches that drift with it.
 */
final class SmallWaves {
    static final int WAVES = 64;
    private static final double[] TILE = {4, 16, 64}, SHORT = {0.17, 0.75, 3.2}, LONG = {0.8, 3.4, 12};
    /** Of the variance of all slopes: each tile's share, and what is shorter still. */
    private static final double[] SHARE = {0.33, 0.33, 0.3};
    private static final double REST = 0.04, G = 9.81, FILM = 7.3e-5;
    /** Blocks across a cell of gusts (gustAt), how fast each kind goes with the wind: they pass through each other, so no patch stays the same. */
    private static final double[] GUSTS = {620, 130, 37}, PACE = {1.1, 0.95, 0.75};
    private static final int TILES = 256, CELLS = 65536;
    private final double[] x = new double[3 * WAVES], z = new double[3 * WAVES], omega = new double[3 * WAVES], start = new double[3 * WAVES], length = new double[3 * WAVES];
    private final double[] much = new double[WAVES], sum = new double[2];         // of each half: wave_small.comp keeps them apart
    private double windX = 3, windZ = 1, turbulence, now, blownX, blownZ;

    SmallWaves() {
        Random r = new Random(0x5EA);
        for (int t = 0; t < 3; t++) for (int i = 0; i < WAVES; i++) {
            int o = t * WAVES + i;
            double length = SHORT[t] * Math.pow(LONG[t] / SHORT[t], (i + r.nextDouble()) / WAVES), a = 2 * Math.PI * (i * 0.6180339887 + 0.1 * r.nextDouble()), n = TILE[t] / length;
            x[o] = Math.rint(n * Math.cos(a));
            z[o] = Math.rint(n * Math.sin(a));
            if (x[o] == 0 && z[o] == 0) x[o] = 1;
            this.length[o] = Math.hypot(x[o], z[o]);
            double k = 2 * Math.PI * this.length[o] / TILE[t];
            omega[o] = Math.sqrt(G * k + FILM * k * k * k);
            start[o] = 2 * Math.PI * r.nextDouble();
        }
    }

    void update(double dt, double now) {
        double[] fixed = HazeAir.fixedWind();
        double k = 1 - Math.exp(-dt / 2);
        windX += ((fixed != null ? fixed[0] : SwayClock.windX()) - windX) * k;
        windZ += ((fixed != null ? fixed[1] : SwayClock.windZ()) - windZ) * k;
        turbulence += (SwayClock.turbulence() - turbulence) * k;
        blownX += windX * dt;
        blownZ += windZ * dt;
        this.now = now;
    }

    private double wind() { return Math.hypot(windX, windZ); }
    String text() { return String.format(java.util.Locale.ROOT, "wind %.1f, unsteady %.2f", wind(), turbulence); }
    double windX() { return windX; }
    double windZ() { return windZ; }

    /** As in waves.glsl, from smallAt to gust. */
    void put(ByteBuffer b, double ex, double ez, WaterQuality.Relief relief) {
        for (int t = 0; t < 3; t++) b.putFloat(within(ex / TILE[t], TILES)).putFloat(within(ez / TILE[t], TILES)).putFloat((float) (1 / TILE[t])).putFloat((float) SHARE[t]);
        b.putFloat((float) windX).putFloat((float) windZ).putFloat((float) turbulence).putFloat((float) REST);
        b.putFloat((float) highest(wind(), turbulence)).putFloat(relief.ordinal()).putFloat((float) (ex - Math.floor(2 * ex) / 2)).putFloat((float) (ez - Math.floor(2 * ez) / 2));
        for (int t = 0; t < 3; t++) {
            double gx = (ex - PACE[t] * blownX) / GUSTS[t], gz = (ez - PACE[t] * blownZ) / GUSTS[t];
            b.putFloat(part(gx)).putFloat(part(gz)).putFloat(within(Math.floor(gx), CELLS)).putFloat(within(Math.floor(gz), CELLS));
        }
    }

    /** The most the two longer tiles stand over or under the long waves, blocks: 2.6 times what is usual, in the strongest gust and the windiest patch (smallWind and chopAt in smallwaves.glsl). */
    static double highest(double wind, double unsteady) {
        double u = wind * (1 + Math.max(0, Math.min(0.8, 1.1 * (unsteady - 0.25)))) * 1.45;
        return Math.max(1.6 * Math.sqrt(0.003 + 0.00512 * u), 0.02);
    }

    /** small_ of waves.glsl. */
    void waves(ByteBuffer b) {
        double wind = Math.max(wind(), 1e-3), wx = windX / wind, wz = windZ / wind;
        for (int t = 0; t < 3; t++) {
            sum[0] = sum[1] = 0;
            for (int i = 0; i < WAVES; i++) {
                int o = t * WAVES + i;
                double c = 0.5 + 0.5 * (x[o] * wx + z[o] * wz) / length[o];
                sum[2 * i / WAVES] += much[i] = 0.04 + c * c * c * c;
            }
            for (int i = 0; i < WAVES; i++) {
                int o = t * WAVES + i;
                double p = (start[o] - omega[o] * now) / (2 * Math.PI);
                b.putFloat((float) x[o]).putFloat((float) z[o]).putFloat((float) (2 * Math.PI * (p - Math.floor(p)))).putFloat((float) Math.sqrt(much[i] / sum[2 * i / WAVES]));
            }
        }
    }

    private static float within(double v, int n) { return (float) (v - Math.floor(v / n) * n); }
    private static float part(double v) { return (float) (v - Math.floor(v)); }
}
