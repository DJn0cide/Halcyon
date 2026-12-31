package net.vulkanmod.halcyon.rt;

import java.nio.ByteBuffer;

/**
 * Where the foam of the last frame lies in the squares of this one (docs/plans/V2/water.md, "Foam and spray"; foamAt to foamMoved in waves.glsl). Foam keeps to the water's own points, and those drift
 * with the wind: the squares move over it by whole points only, or a little of it would be lost to blurring in every frame.
 */
final class Foam {
    /** Blocks a tile of the pattern is wide, in both looks, and one of the spray's; share of the wind foam and spray go with. */
    static final double TILE = 16, WIDE = 43, PUFF = 8, DRIFT = 0.03, FLIES = 0.7;
    private double driftX, driftZ, sprayX, sprayZ, last = Double.NaN, dt;
    private final long[] cell = new long[8];

    /** Seconds between the last two frames, 0 when time stands still or has jumped. */
    double dt() { return dt; }
    void forget() { last = Double.NaN; }

    /** The point of a square its first one is, counted from where the foam was when it began to drift. */
    static long first(double eye, double drift, double step, int points) { return (long) Math.floor(eye / step) - points / 2 - (long) Math.floor(drift / step); }
    private static float tile(double v) { return (float) (v - 256 * Math.floor(v / 256)); }

    void put(ByteBuffer b, double x, double z, double now, float[] steps, int spacing, int points, double windX, double windZ, boolean anew) {
        double gone = now - last;
        anew |= !(Math.abs(gone) < 2);          // the first frame, /time set, another world. A tick back is none of these: the server puts the client's clock right that way every second
        dt = anew ? 0 : Math.max(0, Math.min(gone, 0.25));
        last = now;
        driftX += DRIFT * windX * dt;
        driftZ += DRIFT * windZ * dt;
        sprayX += FLIES * windX * dt;
        sprayZ += FLIES * windZ * dt;
        double px = x - driftX, pz = z - driftZ, wind = Math.max(Math.hypot(windX, windZ), 1e-3);
        b.putFloat(tile(px / TILE)).putFloat(tile(pz / TILE)).putFloat(tile((0.8 * px - 0.6 * pz) / WIDE)).putFloat(tile((0.6 * px + 0.8 * pz) / WIDE));
        b.putFloat((float) (driftX - 64 * Math.floor(driftX / 64))).putFloat((float) (driftZ - 64 * Math.floor(driftZ / 64))).putFloat((float) dt).putFloat(anew ? 1 : 0);
        b.putFloat(tile((x - sprayX) / PUFF)).putFloat(tile((z - sprayZ) / PUFF)).putFloat((float) (windX / wind)).putFloat((float) (windZ / wind));
        for (int c = 0; c < 4; c++) {
            double step = steps[c] * spacing;
            long cx = first(x, driftX, step, points), cz = first(z, driftZ, step, points);
            b.putInt(anew ? 0 : (int) Math.max(-1 << 20, Math.min(1 << 20, cx - cell[2 * c]))).putInt(anew ? 0 : (int) Math.max(-1 << 20, Math.min(1 << 20, cz - cell[2 * c + 1]))).putInt(0).putInt(0);
            cell[2 * c] = cx;
            cell[2 * c + 1] = cz;
        }
    }
}
