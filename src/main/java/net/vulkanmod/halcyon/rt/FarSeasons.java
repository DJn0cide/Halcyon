package net.vulkanmod.halcyon.rt;

import com.farfield.api.FarWorld;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * What the season does to plants of far land: a grid of 64 x 64 points over the whole view and 8 heights, asked from Farfield and read by farSeason in farlight.glsl
 * where a ray meets a plant. It lies behind the colours and the plants of {@link FarColours}, so the tiles themselves never change. Doc: docs/plans/M7/far-seasons.md
 */
final class FarSeasons {
    private FarSeasons() {}
    static final int ACROSS = 64, HIGH = 8, HEAD = 8, WORDS = HEAD + ACROSS * ACROSS * HIGH;
    /** Where it begins, in words: after the colours, after the plants. */
    static final int AT = 2 * FarColours.MOST;
    /** Behind it: {@link FarColours#faces}. */
    static final int FACES = 3 * FarColours.MOST, ALL = FACES + FarColours.MOST * FarColours.FACE;

    /** Words for the card: 1 (0: no seasons), corner x, z, blocks between points, lowest height, blocks between heights; from {@link #HEAD} on yellow, orange, grey of each point as bytes. */
    static int[] grid(FarWorld world, int x0, int z0, float step, float y0, float yStep) {
        int[] w = new int[WORDS];
        byte[] b = new byte[(WORDS - HEAD) * 4];
        if (!world.seasons(x0, z0, step, ACROSS, y0, yStep, HIGH, b)) return w;
        w[0] = 1; w[1] = x0; w[2] = z0;
        w[3] = Float.floatToRawIntBits(step); w[4] = Float.floatToRawIntBits(y0); w[5] = Float.floatToRawIntBits(yStep);
        ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(w, HEAD, WORDS - HEAD);
        return w;
    }
}
