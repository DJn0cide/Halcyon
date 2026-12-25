package net.vulkanmod.halcyon.rt;

/**
 * Where clouds stand: one flat picture of noise that repeats, small cells and large ones, made when the first sky is drawn. Mean 0 and spread 1, so that {@link #cut} gives the share of
 * the sky that was asked for. cloud_map.comp does the same as {@link #blend}, {@link #cut} and {@link #strength}. No Vulkan here.
 */
final class CloudNoise {
    static final int SIZE = 512, CHANNELS = 2;
    /** No place is stronger or weaker than this many times the spread. */
    static final double MOST = 2.8;
    /** How strength grows from the edge (0.5) into the cloud, a spread. */
    static final double GROWS = 0.24;

    record Flat(int size, float[] v) { float at(int x, int y, int c) { return v[(y * size + x) * CHANNELS + c]; } }

    private CloudNoise() {}

    static Flat make() {
        float[] v = new float[SIZE * SIZE * CHANNELS];
        java.util.stream.IntStream.range(0, SIZE).parallel().forEach(y -> {
            for (int x = 0; x < SIZE; x++) {
                double u = (x + 0.5) / SIZE, w = (y + 0.5) / SIZE;
                v[(y * SIZE + x) * CHANNELS] = (float) (0.75 * layers(u, w, 13, 4, 11) + 0.8 * heads(u, w, 22, 29));
                v[(y * SIZE + x) * CHANNELS + 1] = (float) (layers(u, w, 9, 5, 47) + 0.6 * heads(u, w, 13, 83));
            }
        });
        for (int c = 0; c < CHANNELS; c++) {
            double sum = 0, sq = 0;
            for (int i = c; i < v.length; i += CHANNELS) { sum += v[i]; sq += (double) v[i] * v[i]; }
            double mean = sum / (SIZE * SIZE), spread = Math.sqrt(sq / (SIZE * SIZE) - mean * mean);
            for (int i = c; i < v.length; i += CHANNELS) v[i] = (float) ((v[i] - mean) / spread);
        }
        return new Flat(SIZE, v);
    }

    /** a and b blended, w of b; the spread stays 1. */
    static double blend(double a, double b, double w) { return (a * (1 - w) + b * w) / Math.sqrt((1 - w) * (1 - w) + w * w); }

    /** The value above which this share of the sky lies (the normal distribution, after Winitzki). */
    static double cut(double cover) {
        double x = 1 - 2 * Math.clamp(cover, 0.0, 1.0);
        if (Math.abs(x) > 0.9999) return Math.signum(x) * MOST;
        double a = 0.147, l = Math.log(1 - x * x), k = 2 / (Math.PI * a) + l / 2;
        return Math.clamp(Math.signum(x) * Math.sqrt(2 * (Math.sqrt(k * k - l / a) - k)), -MOST, MOST);
    }

    /** What the shape table is asked with: 0.5 at the edge of a cloud's base. */
    static double strength(double noise, double cover) { return Math.clamp(0.5 + GROWS * (noise - cut(cover)), 0, 1); }

    private static int hash(int x, int y, int seed) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ seed * 0x9e3779b9;
        h = (h ^ h >>> 15) * 0x85ebca6b;
        h = (h ^ h >>> 13) * 0xc2b2ae35;
        return h ^ h >>> 16;
    }

    private static double layers(double u, double v, int cells, int layers, int seed) {
        double sum = 0, a = 1;
        for (int i = 0; i < layers; i++, a *= 0.5, cells *= 2) sum += a * perlin(u * cells, v * cells, cells, seed + i);
        return sum;
    }

    private static double perlin(double x, double y, int cells, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        double fx = x - i, fy = y - j, a = fade(fx), b = fade(fy);
        double top = slope(i, j, fx, fy, cells, seed) * (1 - a) + slope(i + 1, j, fx - 1, fy, cells, seed) * a;
        double low = slope(i, j + 1, fx, fy - 1, cells, seed) * (1 - a) + slope(i + 1, j + 1, fx - 1, fy - 1, cells, seed) * a;
        return (top * (1 - b) + low * b) * 1.4;
    }
    private static double slope(int i, int j, double x, double y, int cells, int seed) {
        double w = (hash(Math.floorMod(i, cells), Math.floorMod(j, cells), seed) & 0xFFFF) / 65536.0 * 2 * Math.PI;
        return Math.cos(w) * x + Math.sin(w) * y;
    }
    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    /** Round heads side by side, 1 in the middle of each, some small and some large. */
    private static double heads(double u, double v, int cells, int seed) {
        double x = u * cells, y = v * cells, most = 0;
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int h = hash(Math.floorMod(i + dx, cells), Math.floorMod(j + dy, cells), seed);
            double px = i + dx + (h & 0x3FF) / 1023.0 - x, py = j + dy + (h >>> 10 & 0x3FF) / 1023.0 - y, size = 0.45 + 0.55 * (h >>> 20 & 0x3FF) / 1023.0;
            double d = 1 - (px * px + py * py) / (size * size);
            if (d > 0) most = Math.max(most, d * d * size);
        }
        return most;
    }
}
