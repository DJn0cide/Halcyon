package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The denoiser finds a pixel's position as eye + (a + b x + c y) z: it must be the point the frame's matrices project there. */
class DenoiserBasisTest {
    @Test
    void positionsProjectBackOntoTheirPixel() {
        int w = 1707, h = 960;
        float jx = 0.3f, jy = -0.2f;
        // a bobbing camera: a small shift folded into the projection, as the game does it
        Matrix4f viewProj = new Matrix4f().perspective(1.2f, w / (float) h, 0.05f, 1000f).translate(0.03f, -0.05f, 0f).rotateZ(0.01f)
                .mul(new Matrix4f().rotateX(0.5f).rotateY(2.1f));
        Matrix4f inv = new Matrix4f(viewProj).invert();
        Vector3f eye = PrimaryPass.eyeOffset(inv);
        float[] o = new float[12];
        HalcyonDenoiser.basis(viewProj, inv, eye, w, h, jx, jy, o);
        for (int[] px : new int[][]{{0, 0}, {1706, 959}, {853, 480}, {20, 900}}) for (float z : new float[]{0.5f, 30f, 400f}) {
            Vector4f p = new Vector4f(1);
            for (int i = 0; i < 3; i++) p.setComponent(i, eye.get(i) + (o[i] + o[4 + i] * px[0] + o[8 + i] * px[1]) * z);
            Vector4f c = viewProj.transform(p);
            assertEquals(z, c.w, z * 1e-3f, "view depth");
            assertEquals(px[0] + 0.5f + jx, (c.x / c.w * 0.5f + 0.5f) * w, 0.05f, "x");
            assertEquals(px[1] + 0.5f + jy, (0.5f - c.y / c.w * 0.5f) * h, 0.05f, "y");
        }
    }
}
