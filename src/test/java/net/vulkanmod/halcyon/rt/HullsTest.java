package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HullsTest {
    /** The game's box, 28 x 3 x 16 pixels, somewhere, turned and leaning. */
    @Test
    void keepsWaterOutOfALeaningHull() {
        Matrix4f m = new Matrix4f().translation(3, -2, 7).rotateY(0.7f).rotateX(0.4f).rotateZ(-0.2f);
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        Vector3f[] v = new Vector3f[24];
        for (int f = 0; f < 6; f++) for (int c = 0; c < 4; c++) {
            int k = faces[f][c];
            v[4 * f + c] = m.transformPosition(new Vector3f((k & 1) == 0 ? -0.875f : 0.875f, (k & 2) == 0 ? 0 : 0.1875f, (k & 4) == 0 ? -0.5f : 0.5f));
        }
        float[] r = new float[12];
        assertTrue(Hulls.box(v, r, 0));
        assertTrue(in(r, m, 0, 0.1f, 0));
        assertTrue(in(r, m, 0.8f, -0.08f, 0.45f), "down to the floor");
        assertTrue(in(r, m, 0, 0.25f, 0), "a little over the rim");
        assertFalse(in(r, m, 0, 0.4f, 0));
        assertFalse(in(r, m, 0, -0.25f, 0), "under the floor there is water");
        assertFalse(in(r, m, 0.95f, 0.1f, 0));
        assertFalse(in(r, m, 0, 0.1f, 0.55f));
    }

    private static boolean in(float[] r, Matrix4f m, float x, float y, float z) {
        Vector3f p = m.transformPosition(new Vector3f(x, y, z));
        for (int i = 0; i < 3; i++) if (Math.abs(r[4 * i] * p.x + r[4 * i + 1] * p.y + r[4 * i + 2] * p.z + r[4 * i + 3]) >= 1) return false;
        return true;
    }
}
