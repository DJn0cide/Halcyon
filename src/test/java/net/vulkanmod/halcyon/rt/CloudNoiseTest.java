package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CloudNoiseTest {
    private static final CloudNoise.Flat N = CloudNoise.make();

    @Test void evenSpread() {
        for (int c = 0; c < CloudNoise.CHANNELS; c++) {
            double sum = 0, sq = 0;
            for (int i = c; i < N.v().length; i += CloudNoise.CHANNELS) { sum += N.v()[i]; sq += N.v()[i] * N.v()[i]; }
            double n = N.size() * N.size();
            assertEquals(0, sum / n, 1e-3);
            assertEquals(1, Math.sqrt(sq / n), 1e-3);
        }
    }
    /** The step over the seam is no larger than the steps inside. */
    @Test void noiseTiles() {
        int s = N.size();
        for (int c = 0; c < CloudNoise.CHANNELS; c++) {
            double inside = 0, seam = 0;
            for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
                double right = Math.abs(N.at(x, y, c) - N.at((x + 1) % s, y, c)), down = Math.abs(N.at(x, y, c) - N.at(x, (y + 1) % s, c));
                if (x == s - 1) seam = Math.max(seam, right); else inside = Math.max(inside, right);
                if (y == s - 1) seam = Math.max(seam, down); else inside = Math.max(inside, down);
            }
            assertTrue(seam <= inside, "channel " + c + ": " + seam + " at the seam, " + inside + " inside");
        }
    }
    /** Two lives of two sizes of cells, at any moment of their blending: the share of the sky is what was asked for. */
    @Test void cutGivesTheCover() {
        var r = new java.util.Random(3);
        int s = N.size();
        for (double small : new double[]{0.25, 0.5, 0.9}) for (double life : new double[]{0, 0.3, 0.5}) for (double cover : new double[]{0.1, 0.3, 0.5, 0.8}) {
            int in = 0, all = 200_000;
            for (int i = 0; i < all; i++) {
                double[] v = new double[4];
                for (int k = 0; k < 4; k++) v[k] = N.at(r.nextInt(s), r.nextInt(s), k & 1);
                if (CloudNoise.blend(CloudNoise.blend(v[1], v[0], small), CloudNoise.blend(v[3], v[2], small), life) > CloudNoise.cut(cover)) in++;
            }
            assertEquals(cover, in / (double) all, 0.03, "small " + small + ", life " + life);
        }
    }
    @Test void cutHasEnds() {
        assertEquals(CloudNoise.MOST, CloudNoise.cut(0), 1e-9);
        assertEquals(-CloudNoise.MOST, CloudNoise.cut(1), 1e-9);
    }
}
