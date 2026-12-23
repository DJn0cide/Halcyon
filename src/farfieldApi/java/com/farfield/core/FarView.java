package com.farfield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Which tiles make up the land around a point: squares inside each other, every one twice as wide as the one before with columns twice as wide.
 * Each is centred on a multiple of two of its tiles, so it fits the next one's grid exactly: every block belongs to one tile, and walking on
 * changes tiles only at the squares' edges.
 *
 * @param half   half the side of every square, in its own tiles (even). 8: full detail for 512 blocks around, 4: for 256
 * @param levels number of squares
 */
public record FarView(int half, int levels) {
    public record Place(int level, int x, int z) {}

    public FarView {
        if (half < 2 || (half & 1) != 0) throw new IllegalArgumentException("half must be even: " + half);
    }

    /** Blocks from the centre to the outer edge (the centre is off by up to a tile of the last level). */
    public int reach() { return half * FarTile.N << levels - 1; }

    /** First tile of the level's square along an axis, for a viewer at that block. */
    public int first(int level, int block) {
        int pair = 2 * FarTile.N << level;
        return 2 * Math.floorDiv(block + pair / 2, pair) - half;
    }

    /** All tiles, nearest level first; within a level from the middle outwards. */
    public List<Place> tiles(int blockX, int blockZ) {
        List<Place> all = new ArrayList<>();
        for (int l = 0; l < levels; l++) {
            int x0 = first(l, blockX), z0 = first(l, blockZ), side = 2 * half;
            // the hole: the square one level finer, in this level's tiles
            int hx = l == 0 ? 0 : first(l - 1, blockX) / 2, hz = l == 0 ? 0 : first(l - 1, blockZ) / 2;
            int from = all.size();
            for (int z = z0; z < z0 + side; z++) for (int x = x0; x < x0 + side; x++)
                if (l == 0 || x < hx || x >= hx + half || z < hz || z >= hz + half) all.add(new Place(l, x, z));
            double cx = (double) blockX / (FarTile.N << l) - 0.5, cz = (double) blockZ / (FarTile.N << l) - 0.5;
            all.subList(from, all.size()).sort(java.util.Comparator.comparingDouble(p -> (p.x - cx) * (p.x - cx) + (p.z - cz) * (p.z - cz)));
        }
        return all;
    }
}
