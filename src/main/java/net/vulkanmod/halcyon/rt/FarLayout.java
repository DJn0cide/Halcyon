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

    /** Which colour a block with these tints (grass, foliage, water) has: a number above 0, below 2^16. */
    interface Look {
        int colour(int state, int[] tints);
        /** A plant on the ground: 0 it is none, 1 it stands up, 2 it lies flat. */
        default int plant(int state) { return 0; }
        /** The colour of a block with such a plant on it, as it looks from afar. */
        default int under(int state, int plant, int[] tints) { return colour(state, tints); }
        /** The colour of a block of land whose plants are known: bare, not covered by guesswork. */
        default int bare(int state, int[] tints) { return colour(state, tints); }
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
    /** Top above the world's floor (12 bits), colour (16 bits; 0: air), how much of the sky the land around hides from it (4 bits, 0: nothing; {@link #PLANT}). */
    final int[] runs;
    /** In the place of the shade: a plant that stands on the run below, only in the finest tiles. {@link #heights} has the land's own height, and above its 12 bits how much higher the plants on it reach. */
    static final int PLANT = 15;
    /** Highest of the tile's four quarters, above the floor. */
    final int highest;
    /** Lamps the sky or a neighbouring column sees ({@link FarLamps#place}), null when there are none. */
    final int[] lamps;
    /** Of caves: where there is room for light ({@link CaveSpace}). */
    final long[] open;

    /** Working room of a thread that makes tiles. */
    private static final class Room {
        final int[] start = new int[COLUMNS + 1], solid = new int[COLUMNS], ground = new int[COLUMNS], high = new int[HEIGHTS];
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
        boolean planted = false;                                 // guessed land has no plants of its own, so land with some is real
        for (int state : f.palette) if (look.plant(state) != 0) { planted = true; break; }
        int n = 0;
        for (int c = 0; c < COLUMNS; c++) {
            start[c] = n;
            int tint = f.tint[c] & 0xFFFF;
            int above = -1, plant = 0;        // where the run above ends, -1 for none; the plant that stands on the next run
            for (int i = f.start[c + 1] - 1; i >= f.start[c]; i--) {
                int top = f.top[i] - floor, block = f.palette[f.block[i] & 0xFFFF], kind = look.plant(block);
                if (kind != 0) {
                    plant = block;
                    if (kind == 1 && level == 0 && !inside) {
                        if (above >= 0 && above != top) run[n++] = above;
                        run[n++] = top | look.colour(block, f.tints[tint]) << 12 | PLANT << 28;
                        above = f.bottom[i] - floor;
                    }
                    continue;
                }
                int at = (f.block[i] & 0xFFFF) * f.tints.length + tint, colour = known[at];
                if (plant != 0) { colour = look.under(block, plant, f.tints[tint]); plant = 0; }
                else if (colour == 0) known[at] = colour = planted ? look.bare(block, f.tints[tint]) : look.colour(block, f.tints[tint]);
                if (above >= 0 && above != top) run[n++] = above;                      // air between
                if (n == start[c] || run[n - 1] >>> 12 != colour) run[n++] = top | colour << 12;
                above = f.bottom[i] - floor;
            }
            if (above > 0) run[n++] = above;  // air down to the floor
            for (int k = n - 1; k >= start[c] && run[k] >>> 12 != 0 && run[k] >>> 28 != PLANT; k--) solid[c] = run[k] & 4095;     // top of the ground that is solid all the way down
        }
        start[COLUMNS] = n;
        int[] high = room.high, out = room.out, lit = room.lit;
        Arrays.fill(high, COLUMNS, HEIGHTS, 0);
        n = 0;
        int most = 0, lamp = 0;
        int[] ground = room.ground;
        for (int c = 0; c < COLUMNS; c++) { int k = start[c]; while (k < start[c + 1] && run[k] >>> 28 == PLANT) k++; ground[c] = k < start[c + 1] ? run[k] & 4095 : 0; }
        for (int c = 0; c < COLUMNS; c++) {
            int cx = c & 63, cz = c >> 6, seen = 0, from = n;                          // at the tile's edge the neighbour is unknown: all is kept
            if (cx > 0 && cx < 63 && cz > 0 && cz < 63)
                seen = Math.min(Math.min(solid[c - 1], solid[c + 1]), Math.min(solid[c - N], solid[c + N]));
            for (int k = start[c]; k < start[c + 1]; k++) {
                boolean plant = run[k] >>> 28 == PLANT;
                out[n++] = inside || plant || run[k] >>> 12 == 0 ? run[k] : run[k] | shade(ground, cx, cz, run, k, start[c], start[c + 1]) << 28;
                if (plant) continue;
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
            if (n > from && out[from] >>> 28 == PLANT) high[m] = ground[c] | Math.min(15, high[m] - ground[c]) << 12;
        }
        highest = most;
        lamps = lamp == 0 ? null : Arrays.copyOf(lit, lamp);
        if (n == 0) out[n++] = 0;
        runs = Arrays.copyOf(out, n);
        for (int size = COLUMNS / 4, from = 0, at = COLUMNS; size >= 4; from = at, at += size, size /= 4)
            for (int c = 0; c < size; c++) for (int j = 0; j < 4; j++) high[at + c] = higher(high[at + c], high[from + c * 4 + j]);
        heights = caves ? CaveSpace.slabs(run, start) : new int[HEIGHT_WORDS];
        open = caves ? CaveSpace.open(run, start) : null;
        if (!caves) for (int i = 0; i < HEIGHT_WORDS; i++) heights[i] = high[2 * i] | high[2 * i + 1] << 16;
    }

    /** The heights of two places as one: the higher land, and how far the plants of both reach above it. */
    static int higher(int a, int b) {
        int land = Math.max(a & 4095, b & 4095), plants = Math.max((a & 4095) + (a >>> 12), (b & 4095) + (b >>> 12));
        return land | plants - land << 12;
    }

    /**
     * How much of the sky the columns two and five to each side hide from a run, 0 to 14: little on open land, nearly all between the trees of a wood. For the top
     * of a column at that height, for what lies deeper in the middle of its sides (not far down: a cliff stands open).
     */
    private int shade(int[] ground, int cx, int cz, int[] run, int k, int first, int end) {
        int top = run[k] & 4095, low = k + 1 < end ? run[k + 1] & 4095 : 0;
        int up1 = k;
        while (up1 > first && run[up1 - 1] >>> 28 == PLANT) up1--;
        boolean highest = up1 == first;
        double y = highest ? top : Math.max((top + low) * 0.5, top - 4), sum = 0;
        for (int way = 0; way < 4; way++) {
            double most = 0;
            for (int r = 2; r <= 5; r += 3) {
                int x = Math.clamp(cx + (way == 0 ? -r : way == 1 ? r : 0), 0, N - 1), z = Math.clamp(cz + (way == 2 ? -r : way == 3 ? r : 0), 0, N - 1);
                double up = ground[z * N + x] - y, across = r * (double) (1 << FarTile.plain(level));
                if (up > 0) most = Math.max(most, up * up / (up * up + across * across));
            }
            sum += most;
        }
        double open = 1 - sum / 4;
        if (!highest && covered(run, k, first)) open *= 0.6;         // something hangs above it
        return (int) Math.round((1 - open) * 14);
    }
    private static boolean covered(int[] run, int k, int first) {
        for (int i = k - 1; i >= first; i--) if (run[i] >>> 12 == 0) return i > first;
        return false;
    }

    /** Is column c no higher than a run's top? */
    private static boolean lower(int[] run, int[] start, int c, int top) { return start[c] == start[c + 1] || (run[start[c]] & 4095) <= (top & 4095); }

    static int morton(int x, int z) { return spread(x) | spread(z) << 1; }

    private static int spread(int v) { v = (v | v << 4) & 0x0F0F; v = (v | v << 2) & 0x3333; return (v | v << 1) & 0x5555; }
}
