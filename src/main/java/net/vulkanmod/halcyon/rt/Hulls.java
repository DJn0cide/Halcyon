package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;

/**
 * Where a boat keeps the water out (docs/plans/V2/water.md, "Waves to feel"). The game draws an unseen box into each hull ("water mask") so that its water does not show in there; the rays take the boxes
 * themselves: no water within them (hulls.glsl, in primary.comp and sea.comp). Boats of other mods that use the game's mask are in, too.
 */
final class Hulls {
    /** As many as a frame has room for, the first drawn. */
    static final int MOST = 8, FLOATS = 4 + 12 * MOST, BYTES = 4 * FLOATS;
    /** The box ends where the rim does and does not reach the floor: so much higher and lower, in its own heights. A wave a little over the rim does not pour in. */
    private static final float UP = 1, DOWN = 1.2f;

    private static final float[] rows = new float[12 * MOST];
    private static final Matrix4f toWorld = new Matrix4f();
    private static int count;
    /** Where the hulls were in the world and how fast they went, blocks a second along the ground. */
    private static final double[] before = new double[2 * MOST];
    private static final float[] fast = new float[MOST];
    private static int known;

    private Hulls() {}

    static void clear() { count = 0; }

    /** The mesh of a water mask: boxes of 24 corners. */
    static void add(MeshData mesh) {
        MeshData.DrawState d = mesh.drawState();
        if (d.mode() != VertexFormat.Mode.QUADS) return;
        toWorld.rotation(Minecraft.getInstance().gameRenderer.getMainCamera().rotation()).mul(RenderSystem.getModelViewMatrix());
        ByteBuffer b = mesh.vertexBuffer();
        int stride = d.format().getVertexSize();
        Vector3f[] v = new Vector3f[24];
        for (int first = 0; first + 24 <= d.vertexCount() && count < MOST; first += 24) {
            for (int i = 0; i < 24; i++) {
                int at = b.position() + (first + i) * stride;
                v[i] = toWorld.transformPosition(new Vector3f(b.getFloat(at), b.getFloat(at + 4), b.getFloat(at + 8)));
            }
            if (box(v, rows, 12 * count)) count++;
        }
    }

    /** Three rows that take a point (from the camera) to the box's own measures, each within -1 to 1 inside. False: it is none. */
    static boolean box(Vector3f[] v, float[] out, int at) {
        Vector3f a = new Vector3f(v[1]).sub(v[0]), b = new Vector3f(v[2]).sub(v[1]), mid = new Vector3f();
        if (a.length() < 1e-4f || b.length() < 1e-4f) return false;
        Vector3f[] axis = {a.normalize(), b.normalize(), new Vector3f(a).cross(b).normalize()};
        for (Vector3f p : v) mid.add(p);
        mid.div(v.length);
        float[] half = new float[3];
        int up = 0;
        for (int i = 0; i < 3; i++) {
            for (Vector3f p : v) half[i] = Math.max(half[i], Math.abs(new Vector3f(p).sub(mid).dot(axis[i])));
            if (!(half[i] > 1e-3f)) return false;
            if (Math.abs(axis[i].y) > Math.abs(axis[up].y)) up = i;
        }
        if (axis[up].y < 0) axis[up].negate();
        mid.add(new Vector3f(axis[up]).mul(half[up] * (UP - DOWN)));
        half[up] *= 1 + UP + DOWN;
        for (int i = 0; i < 3; i++) {
            out[at + 4 * i] = axis[i].x / half[i];
            out[at + 4 * i + 1] = axis[i].y / half[i];
            out[at + 4 * i + 2] = axis[i].z / half[i];
            out[at + 4 * i + 3] = -mid.dot(axis[i]) / half[i];
        }
        return true;
    }

    /** The middle of a box from the camera, out of its rows. */
    static double middle(float[] rows, int at, int axis) {
        double m = 0;
        for (int i = 0; i < 3; i++) {
            float x = rows[at + 4 * i], y = rows[at + 4 * i + 1], z = rows[at + 4 * i + 2];
            m -= rows[at + 4 * i + 3] * rows[at + 4 * i + axis] / (x * x + y * y + z * z);
        }
        return m;
    }

    /** Once a frame: how fast each goes, from where the nearest one was. x, z: what the rows count from; dt: seconds since the last call. */
    static void speeds(ByteBuffer b, double x, double z, double dt) {
        double[] at = new double[2 * MOST];
        float[] now = new float[MOST];
        for (int i = 0; i < count; i++) {
            double px = at[2 * i] = x + middle(rows, 12 * i, 0), pz = at[2 * i + 1] = z + middle(rows, 12 * i, 2), near = 3;
            for (int k = 0; k < known; k++) {
                double way = Math.hypot(px - before[2 * k], pz - before[2 * k + 1]);
                if (way >= near) continue;
                near = way;
                now[i] = dt < 1e-4 ? fast[k] : fast[k] + (float) ((Math.min(way / dt, 30) - fast[k]) * (1 - Math.exp(-dt / 0.2)));
            }
        }
        known = count;
        System.arraycopy(at, 0, before, 0, at.length);
        System.arraycopy(now, 0, fast, 0, now.length);
        for (float f : now) b.putFloat(f);
    }

    /** How many, then the rows of each. */
    static void put(ByteBuffer b, int at) {
        b.putFloat(at, count).putFloat(at + 4, 0).putFloat(at + 8, 0).putFloat(at + 12, 0);
        for (int i = 0; i < 12 * count; i++) b.putFloat(at + 16 + 4 * i, rows[i]);
    }
}
