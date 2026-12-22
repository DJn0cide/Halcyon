package net.vulkanmod.halcyon.prof;

import java.util.Arrays;

/** Samples in milliseconds: average, 1% low (mean of the slowest 1%, at least one) and worst. docs/profiler. */
public final class FrameStats {
    private double[] samples = new double[4096];
    private int count;

    public void add(double ms) {
        if (count == samples.length) samples = Arrays.copyOf(samples, count * 2);
        samples[count++] = ms;
    }

    public void clear() {
        count = 0;
    }

    public int count() {
        return count;
    }

    public double average() {
        double sum = 0;
        for (int i = 0; i < count; i++) sum += samples[i];
        return count == 0 ? 0 : sum / count;
    }

    public double max() {
        return count == 0 ? 0 : sorted()[count - 1];
    }

    public double low1() {
        if (count == 0) return 0;
        double[] s = sorted();
        int n = Math.max(1, count / 100);
        double sum = 0;
        for (int i = count - n; i < count; i++) sum += s[i];
        return sum / n;
    }

    /** All samples in order, space separated, two decimals. */
    public String series() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < count; i++) b.append(i == 0 ? "" : " ").append(Math.round(samples[i] * 100) / 100.0);
        return b.toString();
    }

    private double[] sorted() {
        double[] s = Arrays.copyOf(samples, count);
        Arrays.sort(s);
        return s;
    }
}
