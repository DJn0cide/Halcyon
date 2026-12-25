package net.vulkanmod.halcyon.rt;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;

/**
 * The table of cloud shapes (the user's idea): a picture that says for every height how strong the map of clouds must be there to be cloud. 16 x 16 tiles, instability to the right, the
 * lid's strength downward; in each 32 strengths to the right and 64 heights upward. Red density, green how frayed the edge is, blue how large the billows are.
 * tools/clouds/shapes.py makes it; it may be painted over, and a resource pack may bring its own.
 */
final class CloudShapes {
    static final int STRENGTHS = 32, HEIGHTS = 64, TILES = 16, W = STRENGTHS * TILES, H = HEIGHTS * TILES;
    /** Optical thickness of one block of the densest cloud: one sees some 40 blocks far in it. */
    static final double THICKEST = 0.1;

    /** For the card: strength, then height within the lid's tile, then instability; rgb and nothing. */
    final float[] v = new float[W * H * 4];

    static CloudShapes load(InputStream in) throws IOException {
        var picture = ImageIO.read(in);
        if (picture == null || picture.getWidth() != W || picture.getHeight() != H || picture.getRaster().getNumBands() < 3) throw new IOException("the table of cloud shapes must be a colour picture of " + W + " x " + H);
        var r = picture.getRaster();
        float most = r.getSampleModel().getSampleSize(0) == 16 ? 65535 : 255;
        CloudShapes s = new CloudShapes();
        for (int i = 0; i < TILES; i++) for (int l = 0; l < TILES; l++) for (int h = 0; h < HEIGHTS; h++) for (int x = 0; x < STRENGTHS; x++)
            for (int k = 0; k < 3; k++) s.v[index(x, h, i, l) + k] = r.getSample(i * STRENGTHS + x, (l + 1) * HEIGHTS - 1 - h, k) / most;
        return s;
    }
    private static int index(int x, int h, int i, int l) { return ((i * TILES + l) * HEIGHTS + h) * STRENGTHS * 4 + x * 4; }

    /** As cloud.glsl reads it, all four 0 to 1: density, fray, billow. */
    float[] at(double strength, double height, double instability, double lid) {
        double[] p = {Math.clamp(strength, 0, 1) * (STRENGTHS - 1), Math.clamp(height, 0, 1) * (HEIGHTS - 1), Math.clamp(instability, 0, 1) * (TILES - 1), Math.clamp(lid, 0, 1) * (TILES - 1)};
        float[] out = new float[3];
        for (int c = 0; c < 16; c++) {
            double w = 1;
            int[] q = new int[4];
            for (int k = 0; k < 4; k++) {
                int f = (int) p[k], up = c >> k & 1;
                w *= up == 1 ? p[k] - f : 1 - (p[k] - f);
                q[k] = Math.min(f + up, (k == 0 ? STRENGTHS : k == 1 ? HEIGHTS : TILES) - 1);
            }
            if (w > 0) for (int k = 0; k < 3; k++) out[k] += (float) (w * v[index(q[0], q[1], q[2], q[3]) + k]);
        }
        return out;
    }
}
