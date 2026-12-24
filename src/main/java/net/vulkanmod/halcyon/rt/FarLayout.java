package net.vulkanmod.halcyon.rt;

import com.farfield.core.FarTile;

import java.util.Arrays;

/**
 * A far tile as farwalk.glsl reads it. Columns in Morton order, each a list of runs from the top down with air as runs of colour 0; above them
 * the highest block of ever larger squares, so a ray crosses empty air in big steps. Layers no neighbour can look into are left out, but not the bed under water.
 */
final class FarLayout {
    static final int N = FarTile.N, COLUMNS = N * N;
    /** Highest blocks of squares of 1, 2, 4 .. 32 columns, two numbers a word. */
    static final int HEIGHTS = 5460, HEIGHT_WORDS = HEIGHTS / 2;

    /** Which colour a block with these tints (grass, foliage, water) has: a number above 0, below 2^20. */
    interface Look {
        int colour(int state, int[] tints);
        /** Water: what lies under it is seen. */
        default boolean clear(int colour) { return false; }
        /** The light it throws: colour (linear, 3 x 8 bits), light level in the highest byte. 0: no lamp. */
        default int lamp(int colour) { return 0; }
        /** A world without a sky: everything hangs under a roof, so a lamp counts wherever there is air above or below it. */
        default boolean roofed() { return false; }
    }

    final int level, x, z;
    /** First run (20 bits) and number of runs. */
    final int[] columns = new int[COLUMNS];
    final int[] heights;
    /** Top above the world's floor (12 bits), colour (20 bits). */
    final int[] runs;
    /** Highest of the tile's four quarters, above the floor. */
    final int highest;
    /** Lamps the sky or a neighbouring column sees ({@link FarLamps#place}), null when there are none. */
    final int[] lamps;
    /** Of caves: where there is room for light ({@link CaveSpace}). */
    final long[] open;

    /** Working room of a thread that makes tiles. */
    private static final class Room {
        final int[] start = new int[COLUMNS + 1], solid = new int[COLUMNS], high = new int[HEIGHTS];
        int[] run = new int[1 << 15], out = new int[1 << 15], known = new int[1 << 10], lit = new int[64];
    }
    private static final ThreadLocal<Room> ROOM = ThreadLocal.withInitial(Room::new);

    /** @param floor world height of the lowest block */
    FarLayout(FarTile f, int floor, Look look) {
        level = f.level; x = f.x; z = f.z;
        boolean caves = level >= FarTile.CAVES, inside = caves || look.roofed();
        Room room = ROOM.get();
        int space = f.runs() * 2 + 1, colours = f.palette.length * f.tints.length;
        if (room.run.length < space) { room.run = new int[space + space / 4]; room.out = new int[space + space / 4]; }
        if (room.known.length < colours) room.known = new int[colours * 2];
        int[] start = room.start, run = room.run, solid = room.solid, known = room.known;
        Arrays.fill(solid, 0);
        Arrays.fill(known, 0, colours, 0);                      // colours by block and tints: a tile has few of either, and runs by the ten thousand
        int n = 0;
        for (int c = 0; c < COLUMNS; c++) {
            start[c] = n;
            int tint = f.tint[c] & 0xFFFF;
            int above = -1;                   // where the run above ends; -1 for none
            for (int i = f.start[c + 1] - 1; i >= f.start[c]; i--) {
                int top = f.top[i] - floor, at = (f.block[i] & 0xFFFF) * f.tints.length + tint, colour = known[at];
                if (colour == 0) known[at] = colour = look.colour(f.palette[f.block[i] & 0xFFFF], f.tints[tint]);
                if (above >= 0 && above != top) run[n++] = above;                      // air between
                if (n == start[c] || run[n - 1] >>> 12 != colour) run[n++] = top | colour << 12;
                above = f.bottom[i] - floor;
            }
            if (above > 0) run[n++] = above;  // air down to the floor
            for (int k = n - 1; k >= start[c] && run[k] >>> 12 != 0; k--) solid[c] = run[k] & 4095;     // top of the ground that is solid all the way down
        }
        start[COLUMNS] = n;
        int[] high = room.high, out = room.out, lit = room.lit;
        Arrays.fill(high, COLUMNS, HEIGHTS, 0);
        n = 0;
        int most = 0, lamp = 0;
        for (int c = 0; c < COLUMNS; c++) {
            int cx = c & 63, cz = c >> 6, seen = 0, from = n;                          // at the tile's edge the neighbour is unknown: all is kept
            if (cx > 0 && cx < 63 && cz > 0 && cz < 63)
                seen = Math.min(Math.min(solid[c - 1], solid[c + 1]), Math.min(solid[c - N], solid[c + N]));
            for (int k = start[c]; k < start[c + 1]; k++) {
                out[n++] = run[k];
                int light = look.lamp(run[k] >>> 12);
                if (light != 0 && (inside ? k > start[c] && run[k - 1] >>> 12 == 0 || k + 1 < start[c + 1] && run[k + 1] >>> 12 == 0 : k == start[c] || cx > 0 && lower(run, start, c - 1, run[k]) || cx < 63 && lower(run, start, c + 1, run[k])
                        || cz > 0 && lower(run, start, c - N, run[k]) || cz < 63 && lower(run, start, c + N, run[k]))) {
                    if (lamp == lit.length) lit = room.lit = Arrays.copyOf(lit, 2 * lamp);
                    lit[lamp++] = FarLamps.place(cx, cz, run[k] & 4095);
                    lit[lamp++] = light;
                }
                if ((run[k] & 4095) <= solid[c] && !look.clear(run[k] >>> 12) && (k + 1 >= start[c + 1] || (run[k + 1] & 4095) <= seen)) break;
            }
            if (n - from > 4095) throw new IllegalStateException("column of " + (n - from) + " runs");
            int m = morton(cx, cz);
            columns[m] = from | n - from << 20;
            high[m] = n == from ? 0 : out[from] & 4095;
            most = Math.max(most, high[m]);
        }
        highest = most;
        lamps = lamp == 0 ? null : Arrays.copyOf(lit, lamp);
        if (n == 0) out[n++] = 0;
        runs = Arrays.copyOf(out, n);
        for (int size = COLUMNS / 4, from = 0, at = COLUMNS; size >= 4; from = at, at += size, size /= 4)
            for (int c = 0; c < size; c++) for (int j = 0; j < 4; j++) high[at + c] = Math.max(high[at + c], high[from + c * 4 + j]);
        heights = caves ? CaveSpace.slabs(run, start) : new int[HEIGHT_WORDS];
        open = caves ? CaveSpace.open(run, start) : null;
        if (!caves) for (int i = 0; i < HEIGHT_WORDS; i++) heights[i] = high[2 * i] | high[2 * i + 1] << 16;
    }

    /** Is column c no higher than a run's top? */
    private static boolean lower(int[] run, int[] start, int c, int top) { return start[c] == start[c + 1] || (run[start[c]] & 4095) <= (top & 4095); }

    static int morton(int x, int z) { return spread(x) | spread(z) << 1; }

    private static int spread(int v) { v = (v | v << 4) & 0x0F0F; v = (v | v << 2) & 0x3333; return (v | v << 1) & 0x5555; }
}
