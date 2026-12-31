package net.vulkanmod.halcyon.rt;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/**
 * How much water lies over a place (docs/plans/V2/water.md, "How deep"): of a column of blocks the highest water, how thick it is, and how far below it the next begins: a glass room, a bridge's
 * arch, rock. Air on the way to the surface is not the surface. One number a column, kept by {@link GroundMap}; watercolumn.glsl reads the same.
 */
final class WaterColumn {
    static final int NONE = 0, UNKNOWN = -1;
    private static final int BASE = 1024, THICK = 1023, ENDLESS = 127;

    private WaterColumn() {}

    /** A column of blocks: how high water stands in the one at y (0: none), and whether the 16 around it hold none, or nothing else. */
    interface Blocks { float water(int y); boolean dry(int y); boolean full(int y); }

    static int pack(double surface, int thick, int gap) {
        return Math.clamp(Math.round((surface + BASE) * 8), 1, 0x7FFF) | Math.min(thick, THICK) << 15 | Math.min(gap, ENDLESS) << 25;
    }

    /** From the highest block down; blocks of 16 as the game's sections, counted from floor. */
    static int measure(Blocks b, int floor, int top) {
        int y = find(b, floor, top, floor);
        if (y < floor) return NONE;
        double surface = y + b.water(y);
        int bottom = y;
        while (bottom > floor) {
            if (b.full(bottom - 1)) bottom = floor + (bottom - 1 - floor & ~15);
            else if (b.water(bottom - 1) > 0) bottom--;
            else break;
        }
        int next = find(b, floor, bottom - 1, bottom - ENDLESS);
        return pack(surface, y + 1 - bottom, next < Math.max(floor, bottom - ENDLESS) ? ENDLESS : bottom - 1 - next);
    }

    private static int find(Blocks b, int floor, int y, int least) {
        while (y >= floor && y >= least) {
            if (b.dry(y)) y = floor + (y - floor & ~15) - 1;
            else if (b.water(y) > 0) return y;
            else y--;
        }
        return floor - 1;
    }

    /** waterOver in watercolumn.glsl: blocks of water straight over y, -1: none. */
    static double over(int column, double y) {
        if (column == NONE || column == UNKNOWN) return -1;
        double surface = (column & 0x7FFF) / 8.0 - BASE, bottom = Math.ceil(surface) - (column >> 15 & THICK);
        int gap = column >>> 25;
        if (y >= surface) return -1;
        if (y >= bottom) return surface - y;
        if (gap == ENDLESS || y >= bottom - gap) return surface - bottom;
        return surface - y - (gap > surface - bottom ? gap : 0);        // under a room deep down light comes from beside it; under a bridge with water on it there is only that much
    }

    /** The chunk's columns, z by x; null: it has no water. */
    static int[] of(LevelChunk chunk) {
        Reader r = new Reader(chunk);
        if (!r.any) return null;
        int[] out = new int[256];
        for (int c = 0; c < 256; c++) out[c] = r.column(c & 15, c >> 4);
        return out;
    }

    static int of(LevelChunk chunk, int x, int z) { return new Reader(chunk).column(x & 15, z & 15); }

    private static final class Reader implements Blocks {
        private final LevelChunk chunk;
        private final LevelChunkSection[] sections;
        private final byte[] kind;             // 0 not looked at yet, 1 no water, 2 some, 3 nothing else
        private final int floor;
        private int x, z;
        final boolean any;

        Reader(LevelChunk chunk) {
            this.chunk = chunk;
            sections = chunk.getSections();
            kind = new byte[sections.length];
            floor = chunk.getMinBuildHeight();
            boolean some = false;
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection s = sections[i];
                boolean wet = !s.hasOnlyAir() && s.maybeHas(b -> b.getFluidState().is(FluidTags.WATER));
                kind[i] = (byte) (!wet ? 1 : s.maybeHas(b -> !b.getFluidState().is(FluidTags.WATER)) ? 2 : 3);
                some |= wet;
            }
            any = some;
        }

        int column(int x, int z) {
            if (!any) return NONE;
            this.x = x;
            this.z = z;
            return measure(this, floor, Math.min(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), floor + 16 * sections.length - 1));
        }

        @Override public float water(int y) {
            FluidState f = sections[y - floor >> 4].getFluidState(x, y - floor & 15, z);
            return f.is(FluidTags.WATER) ? Math.max(f.getOwnHeight(), 0.1f) : 0;
        }
        @Override public boolean dry(int y) { return kind[y - floor >> 4] == 1; }
        @Override public boolean full(int y) { return kind[y - floor >> 4] == 3; }
    }
}
