package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import static org.junit.jupiter.api.Assertions.*;

/** Layers of a mob drawn at the very same place come apart, everything else stays where it was. */
class CoincidentQuadsTest {
    private static final int V = EntityCapture.VERTEX;
    /** A unit square facing +z, counter-clockwise from the front. */
    private static final float[][] FRONT = {{0, 0, 5}, {1, 0, 5}, {1, 1, 5}, {0, 1, 5}};

    private static void put(long at, float[][] q, int first) {
        for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) MemoryUtil.memPutFloat(at + (long) i * V + 4L * k, q[(first + i) & 3][k]);
    }

    private static float z(long at, int quad) {
        float z = MemoryUtil.memGetFloat(at + 4L * V * quad + 8);
        for (int i = 1; i < 4; i++) assertEquals(z, MemoryUtil.memGetFloat(at + 4L * V * quad + (long) i * V + 8), 1e-6f, "the quad stays flat");
        return z;
    }

    @Test void laterLayersLieOutside() {
        long m = MemoryUtil.nmemCalloc(16, V);
        try {
            CoincidentQuads c = new CoincidentQuads();
            for (int frame = 0; frame < 3; frame++) {
                c.clear();
                for (int q = 0; q < 3; q++) put(m + 4L * V * q, FRONT, q);   // the same corners, starting elsewhere
                put(m + 12L * V, new float[][]{{0, 0, 6}, {1, 0, 6}, {1, 1, 6}, {0, 1, 6}}, 0);
                c.part(m, 2);
                c.part(m + 8L * V, 2);   // a second draw of the same frame
                assertEquals(5f, z(m, 0));
                assertEquals(5f + CoincidentQuads.STEP, z(m, 1), 1e-6f);
                assertEquals(5f + 2 * CoincidentQuads.STEP, z(m, 2), 1e-6f);
                assertEquals(6f, z(m, 3), "alone at its place");
            }
        } finally { MemoryUtil.nmemFree(m); }
    }

    @Test void growsPastItsFirstSize() {
        int n = 5000;
        long m = MemoryUtil.nmemCalloc(n * 4L, V);
        try {
            CoincidentQuads c = new CoincidentQuads();
            for (int pass = 0; pass < 2; pass++) {
                for (int q = 0; q < n; q++) put(m + 4L * V * q, new float[][]{{q, 0, 5}, {q + 1, 0, 5}, {q + 1, 1, 5}, {q, 1, 5}}, 0);
                c.part(m, n);
                for (int q = 0; q < n; q++) assertEquals(5f + pass * CoincidentQuads.STEP, z(m, q), 1e-6f);
            }
        } finally { MemoryUtil.nmemFree(m); }
    }
}
