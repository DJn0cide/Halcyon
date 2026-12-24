package com.farfield.core;

import java.util.Arrays;

/**
 * 64 x 64 columns of the land, each a list of runs (bottom, top, block) from below to above; air is left out. The one format of all tiers
 * (docs/design.md): they differ only in how true the runs are. A column is 2^level blocks wide; the tile starts at (x, z) * 64 * 2^level.
 * Never changed once built, so any thread may read it.
 */
public final class FarTile {
    public static final int N = 64, COLUMNS = N * N;

    public final int level, x, z;
    /** Runs of column c (z * 64 + x): start[c] to start[c + 1]. */
    public final int[] start;
    /** World heights: a run fills bottom <= y < top. */
    public final short[] bottom, top;
    /** Index into palette; there the game's own block state number. */
    public final short[] block;
    public final int[] palette;
    /** Biome tint of a column, index into tints: grass, foliage, water, each 0xRRGGBB. */
    public final short[] tint;
    public final int[][] tints;

    FarTile(int level, int x, int z, int[] start, short[] bottom, short[] top, short[] block, int[] palette, short[] tint, int[][] tints) {
        this.level = level; this.x = x; this.z = z;
        this.start = start; this.bottom = bottom; this.top = top; this.block = block; this.palette = palette; this.tint = tint; this.tints = tints;
    }

    /** A tile of level CAVES + l has the caves deep under the tile of level l: rock all the way up, with openings. */
    public static final int CAVES = 16;
    /** The level of the land it lies at. */
    public static int plain(int level) { return level & CAVES - 1; }

    public int step() { return 1 << plain(level); }
    public int blockX() { return x * N << plain(level); }
    public int blockZ() { return z * N << plain(level); }
    public int runs() { return start[COLUMNS]; }

    public static FarTile empty(int level, int x, int z) { return new Builder().begin().build(level, x, z); }

    /** Collects columns in order. One per thread, used again for tile after tile. */
    public static final class Builder {
        private final int[] start = new int[COLUMNS + 1];
        private short[] bottom = new short[COLUMNS * 4], top = new short[COLUMNS * 4], block = new short[COLUMNS * 4];
        private final short[] tint = new short[COLUMNS];
        private final Index blocks = new Index(1), tints = new Index(3);
        private int runs, column;

        public Builder begin() {
            runs = column = 0;
            blocks.clear();
            tints.clear();
            Arrays.fill(tint, (short) 0);        // a column may get none: real tiles have gaps
            return this;
        }

        /** Adds to a column; columns in rising order, runs from below to above. Joins what continues the run before. */
        public void run(int c, int from, int to, int state) {
            if (to <= from) return;
            while (column < c) start[++column] = runs;
            if (c < column) throw new IllegalArgumentException("column " + c + " after " + column);
            short b = (short) blocks.of(state, 0, 0);
            if (runs > start[c]) {
                int l = runs - 1;
                if (from < top[l]) throw new IllegalArgumentException("run starts at " + from + " inside one that ends at " + top[l]);
                if (top[l] == from && block[l] == b) { top[l] = (short) to; return; }
            }
            if (runs == top.length) { int n = runs * 2; bottom = Arrays.copyOf(bottom, n); top = Arrays.copyOf(top, n); block = Arrays.copyOf(block, n); }
            bottom[runs] = (short) from; top[runs] = (short) to; block[runs++] = b;
        }

        public void tints(int c, int grass, int foliage, int water) { tint[c] = (short) tints.of(grass & 0xFFFFFF, foliage & 0xFFFFFF, water & 0xFFFFFF); }

        public FarTile build(int level, int x, int z) {
            while (column < COLUMNS) start[++column] = runs;
            int[] p = new int[blocks.size];
            for (int i = 0; i < p.length; i++) p[i] = blocks.keys[i];
            int[][] t = new int[tints.size][];
            for (int i = 0; i < t.length; i++) t[i] = Arrays.copyOfRange(tints.keys, i * 3, i * 3 + 3);
            return new FarTile(level, x, z, start.clone(), Arrays.copyOf(bottom, runs), Arrays.copyOf(top, runs), Arrays.copyOf(block, runs), p, tint.clone(), t);
        }
    }

    /** Small list of distinct values; the one asked for last is found at once. */
    private static final class Index {
        final int width;
        int[] keys = new int[64];
        int size, last;

        Index(int width) { this.width = width; }
        void clear() { size = last = 0; }

        int of(int a, int b, int c) {
            if (size > 0 && is(last, a, b, c)) return last;
            for (int i = 0; i < size; i++) if (is(i, a, b, c)) return last = i;
            if ((size + 1) * width > keys.length) keys = Arrays.copyOf(keys, keys.length * 2);
            keys[size * width] = a;
            if (width > 1) { keys[size * width + 1] = b; keys[size * width + 2] = c; }
            return last = size++;
        }

        private boolean is(int i, int a, int b, int c) { return keys[i * width] == a && (width == 1 || keys[i * width + 1] == b && keys[i * width + 2] == c); }
    }
}
