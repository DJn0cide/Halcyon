package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FoamTest {
    private static final float[] STEP = {0.25f, 1, 4, 16};

    /** Which point of a square a place is, as the shaders have it: the corner whole points from the eye, the drift within a point on top. */
    private static double point(double at, double eye, double drift, double step, int points) {
        double corner = (Math.floor(eye / step) - points / 2.0) * step, within = drift - Math.floor(drift / step) * step;
        return (at - corner - within) / step - 0.5;
    }

    /** A fleck that drifts with the foam is found again in the frame before, at the very same point, however the eye goes. */
    @Test void foamStaysOnItsPoints() {
        Foam f = new Foam();
        Random r = new Random(4);
        ByteBuffer b = ByteBuffer.allocate(112).order(ByteOrder.nativeOrder());
        double x = 64487, z = -56896, windX = 14, windZ = -9, driftX = 0, driftZ = 0, fleckX = x + 20, fleckZ = z - 11, now = 100;
        double[] before = null;
        for (int frame = 0; frame < 400; frame++) {
            f.put(b.clear(), x, z, now, STEP, 1, 512, windX, windZ, frame == 0);
            assertEquals(112, b.position());
            assertEquals(frame == 0 ? 1 : 0, b.getFloat(28));
            driftX += Foam.DRIFT * windX * f.dt();
            driftZ += Foam.DRIFT * windZ * f.dt();
            fleckX += Foam.DRIFT * windX * f.dt();
            fleckZ += Foam.DRIFT * windZ * f.dt();
            assertEquals(driftX - 64 * Math.floor(driftX / 64), b.getFloat(16), 1e-4);
            double[] here = new double[8];
            for (int c = 0; c < 4; c++) {
                here[2 * c] = point(fleckX, x, driftX, STEP[c], 512);
                here[2 * c + 1] = point(fleckZ, z, driftZ, STEP[c], 512);
                if (before != null) {
                    assertEquals(before[2 * c], here[2 * c] + b.getInt(48 + 16 * c), 1e-6);
                    assertEquals(before[2 * c + 1], here[2 * c + 1] + b.getInt(52 + 16 * c), 1e-6);
                }
            }
            before = here;
            x += r.nextGaussian() * 2;
            z += r.nextGaussian() * 2 + 0.4;
            now += r.nextDouble() * 0.05;
        }
    }

    @Test void aJumpInTimeBeginsAnew() {
        Foam f = new Foam();
        ByteBuffer b = ByteBuffer.allocate(112).order(ByteOrder.nativeOrder());
        f.put(b.clear(), 0, 0, 50, STEP, 1, 512, 5, 0, false);
        assertEquals(1, b.getFloat(28));
        f.put(b.clear(), 0, 0, 50.02, STEP, 1, 512, 5, 0, false);
        assertEquals(0, b.getFloat(28));
        assertEquals(0.02, f.dt(), 1e-9);
        f.put(b.clear(), 0, 0, 50.02, STEP, 1, 512, 5, 0, false);
        assertEquals(0, f.dt());          // the game is paused
        f.put(b.clear(), 0, 0, 49.97, STEP, 1, 512, 5, 0, false);
        assertEquals(0, b.getFloat(28));          // the server put the clock right: the foam stays
        assertEquals(0, f.dt());
        f.put(b.clear(), 0, 0, 900, STEP, 1, 512, 5, 0, false);
        assertEquals(1, b.getFloat(28));
        assertEquals(0, f.dt());
    }

    @Test void theMiddleOfAHull() {
        org.joml.Vector3f[] v = new org.joml.Vector3f[24];
        var turn = new org.joml.Matrix4f().translation(3, -2, 7).rotateY(0.6f).rotateX(0.2f);
        float[][] corners = {{-1, -0.2f, -0.5f}, {1, -0.2f, -0.5f}, {1, 0.2f, -0.5f}, {-1, 0.2f, -0.5f}, {-1, -0.2f, 0.5f}, {1, -0.2f, 0.5f}, {1, 0.2f, 0.5f}, {-1, 0.2f, 0.5f}};
        for (int i = 0; i < 24; i++) v[i] = turn.transformPosition(new org.joml.Vector3f(corners[i % 8]));
        float[] rows = new float[12];
        assertEquals(true, Hulls.box(v, rows, 0));
        assertEquals(3, Hulls.middle(rows, 0, 0), 0.1);          // the box is made longer upward, and this one leans
        assertEquals(7, Hulls.middle(rows, 0, 2), 0.1);
    }
}
