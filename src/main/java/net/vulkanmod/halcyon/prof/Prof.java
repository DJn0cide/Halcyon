package net.vulkanmod.halcyon.prof;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Recent timings for the on-screen profiler (ProfilerOverlay). Render thread only; records nothing while the overlay is off. */
public final class Prof {
    /** The overlay's switch (Debug page, saved in config/halcyon.json; -Dhalcyon.profiler=true wins). */
    public static volatile boolean on = Boolean.getBoolean("halcyon.profiler");

    private static final int WINDOW = 120;
    private static final long STALE = 1_000_000_000L;

    private static final class Series {
        final double[] v;
        int n, at;
        long last;
        Series(int size) { v = new double[size]; }
    }

    private static final Map<String, Series> SERIES = new HashMap<>();

    private Prof() {}

    public static void add(String key, double ms) {
        if (!on) return;
        Series s = SERIES.computeIfAbsent(key, k -> new Series(k.equals("frame") ? 600 : WINDOW));
        long now = System.nanoTime();
        if (now - s.last > STALE) s.n = s.at = 0;   // old samples are another scene
        s.v[s.at] = ms;
        s.at = (s.at + 1) % s.v.length;
        s.n = Math.min(s.n + 1, s.v.length);
        s.last = now;
    }

    /** Mean of the recent samples, NaN when nothing arrived in the last second. */
    public static double avg(String key) {
        Series s = SERIES.get(key);
        if (s == null || s.n == 0 || System.nanoTime() - s.last > STALE) return Double.NaN;
        double sum = 0;
        for (int i = 0; i < s.n; i++) sum += s.v[i];
        return sum / s.n;
    }

    /** Mean of the worst 1 % of the recent samples. */
    public static double low1(String key) {
        Series s = SERIES.get(key);
        if (s == null || s.n == 0) return Double.NaN;
        double[] c = Arrays.copyOf(s.v, s.n);
        Arrays.sort(c);
        int k = Math.max(1, s.n / 100);
        double sum = 0;
        for (int i = s.n - k; i < s.n; i++) sum += c[i];
        return sum / k;
    }
}
