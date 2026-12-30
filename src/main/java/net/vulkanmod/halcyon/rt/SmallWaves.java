package net.vulkanmod.halcyon.rt;

import java.nio.ByteBuffer;
import java.util.Random;

/**
 * Waves of 0.15 to 12 blocks (docs/plans/V2/water.md, "Waves"): only drawn, never felt. Three tiles that repeat, 4, 16 and 64 blocks wide, 24 waves in each. How steep they are follows the wind the
 * plants feel here (Cox and Munk 1954), so a gust roughens the water at once; those that run with the wind are the strongest.
 */
final class SmallWaves {
    static final int WAVES = 24;
    private static final double[] TILE = {4, 16, 64}, SHORT = {0.17, 0.75, 3.2}, LONG = {0.8, 3.4, 12};
    /** Of the variance of all slopes: each tile's share, and what is shorter still. */
    private static final double[] SHARE = {0.4, 0.31, 0.24};
    private static final double REST = 0.05, G = 9.81, FILM = 7.3e-5, GUSTS = 900, STREAK = 120, ANCHOR = 8192, AGAIN = 0.618;      // sea.comp, too
    private final double[] x = new double[3 * WAVES], z = new double[3 * WAVES], omega = new double[3 * WAVES], start = new double[3 * WAVES];
    private double windX = 3, windZ = 1, now, blownX, blownZ;

    SmallWaves() {
        Random r = new Random(0x5EA);
        for (int t = 0; t < 3; t++) for (int i = 0; i < WAVES; i++) {
            int o = t * WAVES + i;
            double length = SHORT[t] * Math.pow(LONG[t] / SHORT[t], (i + r.nextDouble()) / WAVES), a = 2 * Math.PI * (i * 0.6180339887 + 0.1 * r.nextDouble()), n = TILE[t] / length;
            x[o] = Math.rint(n * Math.cos(a));
            z[o] = Math.rint(n * Math.sin(a));
            if (x[o] == 0 && z[o] == 0) x[o] = 1;
            double k = 2 * Math.PI * Math.hypot(x[o], z[o]) / TILE[t];
            omega[o] = Math.sqrt(G * k + FILM * k * k * k);
            start[o] = 2 * Math.PI * r.nextDouble();
        }
    }

    void update(double dt, double now) {
        double[] fixed = HazeAir.fixedWind();
        double k = 1 - Math.exp(-dt / 2);
        windX += ((fixed != null ? fixed[0] : SwayClock.windX()) - windX) * k;
        windZ += ((fixed != null ? fixed[1] : SwayClock.windZ()) - windZ) * k;
        blownX += windX * dt;
        blownZ += windZ * dt;
        this.now = now;
    }

    private double wind() { return Math.hypot(windX, windZ); }
    /** Variance of the slopes at sea. */
    private double slopes() { return 0.003 + 0.00512 * wind(); }
    String text() { return String.format(java.util.Locale.ROOT, "small ones %.0f %% steep", 100 * Math.sqrt(slopes())); }

    /** As in waves.glsl, from smallAt to small_; trains: variance of the slopes of the long waves. */
    void put(ByteBuffer b, double ex, double ez, double trains) {
        double wind = Math.max(wind(), 1e-3), wx = windX / wind, wz = windZ / wind;
        for (int t = 0; t < 3; t++) b.putFloat(part(ex / TILE[t])).putFloat(part(ez / TILE[t])).putFloat((float) (1 / TILE[t])).putFloat((float) Math.sqrt(slopes() * SHARE[t]));
        // on its own: turned after it was cut to a whole tile it would jump with every tile the eye crosses
        for (int t = 0; t < 3; t++) b.putFloat(part((0.8 * ex + 0.6 * ez) * AGAIN / TILE[t])).putFloat(part((0.8 * ez - 0.6 * ex) * AGAIN / TILE[t])).putFloat(0).putFloat(0);
        b.putFloat((float) (slopes() * REST)).putFloat((float) trains).putFloat((float) wx).putFloat((float) wz);
        // the patches run with the wind; when it turns they turn about a place nearby, not about the middle of the world
        double px = ex - blownX, pz = ez - blownZ, ax = px - Math.floor(px / ANCHOR + 0.5) * ANCHOR, az = pz - Math.floor(pz / ANCHOR + 0.5) * ANCHOR, along = ax * wx + az * wz;
        b.putFloat(part(px / GUSTS)).putFloat(part(pz / GUSTS)).putFloat(part((az * wx - ax * wz) / STREAK)).putFloat(part(along / GUSTS));
        for (int t = 0; t < 3; t++) {
            double[] much = new double[WAVES];
            double sum = 0;
            for (int i = 0; i < WAVES; i++) {
                int o = t * WAVES + i;
                double c = 0.5 + 0.5 * (x[o] * wx + z[o] * wz) / Math.hypot(x[o], z[o]);
                sum += much[i] = 0.05 + c * c * c;
            }
            for (int i = 0; i < WAVES; i++) {
                int o = t * WAVES + i;
                double p = (start[o] - omega[o] * now) / (2 * Math.PI);
                b.putFloat((float) x[o]).putFloat((float) z[o]).putFloat((float) (2 * Math.PI * (p - Math.floor(p)))).putFloat((float) Math.sqrt(2 * much[i] / sum));
            }
        }
    }

    private static float part(double v) { return (float) (v - Math.floor(v)); }
}
