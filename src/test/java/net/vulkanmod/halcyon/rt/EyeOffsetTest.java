package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The shaders rebuild a pixel's ray from the unprojected point at depth 0.5, which is only 0.1 blocks ahead of the eye with the
 * game's infinite-far projection. The view bobbing shifts the eye by a few hundredths of a block, and the game folds that shift
 * into its projection matrix (projection * bob translation), so the direction must be taken from that point minus the eye offset,
 * and the eye found from the full matrix (docs/plans/M3/shading.md, gotchas).
 */
class EyeOffsetTest {
    private static Vector3f direction(Matrix4f view, Matrix4f proj, float nx, float ny, boolean subtractEye) {
        Matrix4f inv = new Matrix4f(proj).mul(view).invert();
        Vector4f p = inv.transform(new Vector4f(nx, ny, 0.5f, 1f));
        Vector3f d = new Vector3f(p.x / p.w, p.y / p.w, p.z / p.w);
        if (subtractEye) d.sub(PrimaryPass.eyeOffset(inv));
        return d.normalize();
    }

    @Test
    void bobbingDoesNotSwingTheRay() {
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9f, 0.05f, Float.POSITIVE_INFINITY, true);
        Matrix4f view = new Matrix4f().rotateX((float) Math.toRadians(20)).rotateY((float) Math.toRadians(35));
        Matrix4f bobbed = new Matrix4f(proj).translate(0.03f, -0.045f, 0f).rotateZ((float) Math.toRadians(0.3));
        Vector3f reference = direction(view, proj, 0.3f, -0.2f, true);
        Vector3f fixed = direction(view, bobbed, 0.3f, -0.2f, true);
        Vector3f naive = direction(view, bobbed, 0.3f, -0.2f, false);
        // the 0.3 degree roll of the bob is real (the raster shows it too); the shift must not add degrees on top
        assertTrue(Math.toDegrees(reference.angle(fixed)) < 0.5, "with the eye offset removed the ray stays within the bob's own roll");
        assertTrue(Math.toDegrees(reference.angle(naive)) > 5.0, "without it the ray swings by many degrees (the bug)");
    }

    @Test
    void eyeIsTheCameraWithoutBobbing() {
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9f, 0.05f, Float.POSITIVE_INFINITY, true);
        Matrix4f view = new Matrix4f().rotateX(0.3f).rotateY(1.1f);
        Vector3f none = PrimaryPass.eyeOffset(new Matrix4f(proj).mul(view).invert());
        assertEquals(0f, none.length(), 1e-4f);
        Vector3f bob = PrimaryPass.eyeOffset(new Matrix4f(proj).translate(0.03f, -0.045f, 0f).mul(view).invert());
        assertEquals(new Vector3f(0.03f, -0.045f, 0f).length(), bob.length(), 1e-3f);
    }
}
