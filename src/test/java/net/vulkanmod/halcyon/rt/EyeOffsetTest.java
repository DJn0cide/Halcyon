package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The shaders rebuild a pixel's ray from the unprojected point at depth 0.5, which is only 0.1 blocks ahead of the eye with the
 * game's infinite-far projection. The view bobbing shifts the eye by a few hundredths of a block inside the view matrix, so the
 * direction must be taken from that point minus the eye offset (docs/plans/M3/shading.md, gotchas).
 */
class EyeOffsetTest {
    private static Vector3f direction(Matrix4f view, Matrix4f proj, float nx, float ny, boolean subtractEye) {
        Matrix4f inv = new Matrix4f(proj).mul(view).invert();
        Vector4f p = inv.transform(new Vector4f(nx, ny, 0.5f, 1f));
        Vector3f d = new Vector3f(p.x / p.w, p.y / p.w, p.z / p.w);
        if (subtractEye) d.sub(new Matrix4f(view).invert().getTranslation(new Vector3f()));
        return d.normalize();
    }

    @Test
    void bobbingDoesNotSwingTheRay() {
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9f, 0.05f, Float.POSITIVE_INFINITY, true);
        Matrix4f still = new Matrix4f().rotateX((float) Math.toRadians(20)).rotateY((float) Math.toRadians(35));
        Matrix4f bobbed = new Matrix4f().translate(0.03f, -0.045f, 0f).rotateX((float) Math.toRadians(20)).rotateY((float) Math.toRadians(35));
        Vector3f reference = direction(still, proj, 0.3f, -0.2f, true);
        Vector3f fixed = direction(bobbed, proj, 0.3f, -0.2f, true);
        Vector3f naive = direction(bobbed, proj, 0.3f, -0.2f, false);
        assertTrue(Math.toDegrees(reference.angle(fixed)) < 0.05, "with the eye offset removed the ray matches the unbobbed one");
        assertTrue(Math.toDegrees(reference.angle(naive)) > 5.0, "without it the ray swings by many degrees (the bug)");
    }
}
