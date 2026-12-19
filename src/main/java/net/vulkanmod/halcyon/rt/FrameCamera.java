package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Camera;
import org.joml.Matrix4f;

/**
 * The world camera of the frame being drawn, as the raster pass uses it (docs/plans/M2, 2.6): the view matrix the game
 * passes to LevelRenderer.renderLevel (camera rotation, bobbing and hurt tilt, no translation), its projection and the
 * camera position, plus the previous frame's for motion vectors. Captured by EntityLevelM; the ray tracing passes read it
 * after the main render pass, when the game's own matrices have been replaced by the GUI's.
 */
public final class FrameCamera {
    public static final Matrix4f view = new Matrix4f(), proj = new Matrix4f();
    public static final Matrix4f prevView = new Matrix4f(), prevProj = new Matrix4f();
    public static double x, y, z, prevX, prevY, prevZ;
    public static boolean valid, hadPrevious;
    private static int frame = -1;

    private FrameCamera() {}

    /** Called at the start of each world render. */
    public static void capture(Camera camera, Matrix4f viewMatrix, Matrix4f projMatrix) {
        PrimaryPass.newFrame();
        if (valid) {
            prevView.set(view);
            prevProj.set(proj);
            prevX = x;
            prevY = y;
            prevZ = z;
            hadPrevious = true;
        }
        view.set(viewMatrix);
        proj.set(projMatrix);
        var p = camera.getPosition();
        x = p.x;
        y = p.y;
        z = p.z;
        valid = true;
    }
}
