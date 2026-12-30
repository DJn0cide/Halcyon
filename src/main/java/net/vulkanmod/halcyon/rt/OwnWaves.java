package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.api.WaterSource;

import java.util.Random;

/**
 * Halcyon's own waves, for worlds nobody else knows the sea of: only drawn, raised by the light breeze that moves the plants there. The same formulas as Geoforge's Waves
 * (Pierson and Moskowitz 1964: a train is as high as the wind makes it).
 */
final class OwnWaves implements WaterSource {
    private static final double G = 9.81, SHORTEST = 12, LONGEST = 300, MOST = 15;
    private final double[] kx = new double[TRAINS], kz = new double[TRAINS], omega = new double[TRAINS], phase = new double[TRAINS], edge = new double[TRAINS + 1];

    OwnWaves(long seed) {
        Random r = new Random(seed);
        double low = Math.sqrt(2 * Math.PI * G / LONGEST), high = Math.sqrt(2 * Math.PI * G / SHORTEST), turn = r.nextDouble();
        for (int i = 0; i <= TRAINS; i++) edge[i] = low * Math.pow(high / low, i / (double) TRAINS);
        for (int i = 0; i < TRAINS; i++) {
            omega[i] = edge[i] + (edge[i + 1] - edge[i]) * (0.15 + 0.7 * r.nextDouble());
            double k = omega[i] * omega[i] / G, a = 2 * Math.PI * (turn + i * 0.6180339887498949);
            kx[i] = k * Math.cos(a);
            kz[i] = k * Math.sin(a);
            phase[i] = 2 * Math.PI * r.nextDouble();
        }
    }

    @Override public boolean ready() { return true; }
    @Override public double seconds() {
        Minecraft mc = Minecraft.getInstance();
        return (mc.level.getGameTime() + (double) mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20;
    }
    @Override public double shift() { return 0; }
    @Override public double level() { return Minecraft.getInstance().level.getSeaLevel() - 1 + 8 / 9.0; }

    @Override
    public void trains(double[] x, double[] z, double[] o, double[] p) {
        System.arraycopy(kx, 0, x, 0, TRAINS);
        System.arraycopy(kz, 0, z, 0, TRAINS);
        System.arraycopy(omega, 0, o, 0, TRAINS);
        System.arraycopy(phase, 0, p, 0, TRAINS);
    }

    @Override public void strengths(long slot, double shift, int px, int pz, float[] out, int from) { strengths(3, 2, 0.4, out, from); }

    @Override
    public void strengths(double windX, double windZ, double rough, float[] out, int from) {
        double wind = Math.hypot(windX, windZ), u = 1.35 * wind, sum = 0, before = 0, spread = 12 - 10 * Math.clamp(rough, 0, 1);
        if (u < 0.5) { java.util.Arrays.fill(out, from, from + TRAINS, 0); return; }
        for (int i = 0; i < TRAINS; i++) {
            double upTo = Math.exp(-0.74 * Math.pow(G / (u * edge[i + 1]), 4)), k = Math.hypot(kx[i], kz[i]), e = (upTo - before) * Math.pow(0.5 + 0.5 * (kx[i] * windX + kz[i] * windZ) / (wind * k), spread);
            before = upTo;
            out[from + i] = (float) e;
            sum += e;
        }
        double k = sum <= 0 ? 0 : 2 * Math.pow(0.21 * u * u / G, 2) / 16 * before / sum;
        for (int i = 0; i < TRAINS; i++) out[from + i] = (float) Math.sqrt(k * out[from + i]);
    }

    /** Beyond the loaded chunks nobody knows how deep the sea is: as over 25 blocks. */
    @Override public void limits(double x0, double z0, double step, int across, float[] out) { java.util.Arrays.fill(out, 0, across * across, (float) limit(25)); }
    @Override public double limit(double depth) { return Math.clamp(0.15 * (depth - 12), 0, MOST); }
}
