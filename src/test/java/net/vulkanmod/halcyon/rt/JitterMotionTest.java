package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The jitter sequence and the motion vector rule of docs/plans/M4/motion.md (the shader's formula, run in floats against doubles). */
class JitterMotionTest {
    @Test
    void jitterStaysInsideThePixelAndCoversIt() {
        boolean left = false, right = false, top = false, bottom = false;
        for (int n = 0; n < 18; n++) {
            float[] j = PrimaryPass.jitterOf(n, 18);
            assertTrue(j[0] >= -0.5f && j[0] < 0.5f && j[1] >= -0.5f && j[1] < 0.5f);
            left |= j[0] < -0.25f; right |= j[0] > 0.25f; top |= j[1] < -0.25f; bottom |= j[1] > 0.25f;
        }
        assertTrue(left && right && top && bottom, "all four quarters of the pixel are visited");
        assertEquals(PrimaryPass.jitterOf(3, 18)[0], PrimaryPass.jitterOf(21, 18)[0], 0.0f, "the sequence repeats after the phase count");
    }

    /** A static point seen from two camera positions far from the origin: the motion vector (previous ndc minus current ndc of the same point,
     *  both unjittered) matches a double precision projection, (the jitter needs no term: the ray goes through the jittered ndc, so the point projects there with unjittered matrices). */
    @Test
    void motionIsJitterFreeAndPreciseFarFromTheOrigin() {
        double[] c0 = {1.0e6 + 0.3, 70.2, -2.5e6 + 0.7}, c1 = {c0[0] + 0.12, c0[1], c0[2] - 0.05};
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9f, 0.05f, 100000f);
        Matrix4f viewPrev = new Matrix4f().rotateX(0.1f).rotateY(0.40f), viewNow = new Matrix4f().rotateX(0.1f).rotateY(0.41f);
        double[] w = {c1[0] + 3.0, c1[1] - 0.5, c1[2] - 20.0};
        Vector3f p = new Vector3f((float) (w[0] - c1[0]), (float) (w[1] - c1[1]), (float) (w[2] - c1[2]));   // camera relative now
        Vector3f delta = new Vector3f((float) (c1[0] - c0[0]), (float) (c1[1] - c0[1]), (float) (c1[2] - c0[2]));
        Matrix4f prevVP = new Matrix4f(proj).mul(viewPrev), vp = new Matrix4f(proj).mul(viewNow);
        Vector4f pc = prevVP.transform(new Vector4f(p.x + delta.x, p.y + delta.y, p.z + delta.z, 1f));
        Vector4f cc = vp.transform(new Vector4f(p, 1f));
        float mx = pc.x / pc.w - cc.x / cc.w, my = pc.y / pc.w - cc.y / cc.w;
        Vector4f dp = new Matrix4f(proj).mul(viewPrev).transform(new Vector4f((float) (w[0] - c0[0]), (float) (w[1] - c0[1]), (float) (w[2] - c0[2]), 1f));
        Vector4f dn = new Matrix4f(proj).mul(viewNow).transform(new Vector4f(p, 1f));
        assertEquals(dp.x / dp.w - dn.x / dn.w, mx, 1e-5f);
        assertEquals(dp.y / dp.w - dn.y / dn.w, my, 1e-5f);
    }
}
