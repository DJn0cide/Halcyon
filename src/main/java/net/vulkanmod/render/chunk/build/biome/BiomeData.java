package net.vulkanmod.render.chunk.build.biome;

import net.minecraft.core.registries.Registries;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.vulkanmod.render.chunk.build.RenderRegion;

import java.util.Arrays;

public class BiomeData {
    private static final int ZOOM_LENGTH = 4;
    private static final int BIOMES_PER_SECTION = 4 * 4 * 4;
    private static final int SIZE = RenderRegion.SIZE * BIOMES_PER_SECTION;

    private final Biome[][] biomes = new Biome[RenderRegion.SIZE][];
    private final long biomeZoomSeed;

    int secX, secY, secZ;

    // Cached cell offsets
    private float[] offsets;     // made by the thread that builds, when a colour is asked for
    private long[] known;        // which of them, 64 a section
    private final Biome[] around = new Biome[8];

    public BiomeData(long biomeZoomSeed, int secX, int secY, int secZ) {
        this.biomeZoomSeed = biomeZoomSeed;
        this.secX = secX;
        this.secY = secY;
        this.secZ = secZ;
    }

    private static Biome[] oneKind;        // a section all of one biome: the same array for all that follow

    /** The biomes of a section (x, y, z), plains where there is none. Main thread only; the array may be shared, nothing writes into it. */
    public static Biome[] biomes(Level level, LevelChunkSection section) {
        Biome first = section == null ? level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS).value() : section.getNoiseBiome(0, 0, 0).value();
        Biome[] out = null;
        boolean alone = section != null && section.getBiomes() instanceof PalettedContainer<?> c && c.data.palette().getSize() == 1;      // most are
        if (section != null && !alone) for (int i = 1; i < BIOMES_PER_SECTION; i++) {       // i as getRelativeIdx counts
            Biome b = section.getNoiseBiome(i >> 4, i >> 2 & 3, i & 3).value();
            if (out == null && b != first) Arrays.fill(out = new Biome[BIOMES_PER_SECTION], 0, i, first);
            if (out != null) out[i] = b;
        }
        if (out != null) return out;
        Biome[] one = oneKind;
        if (one == null || one[0] != first) Arrays.fill(one = oneKind = new Biome[BIOMES_PER_SECTION], first);
        return one;
    }

    public void set(int secX, int secY, int secZ, Biome[] of) { biomes[getRelativeSectionIdx(secX, secY, secZ) / BIOMES_PER_SECTION] = of; }

    public Biome getBiome(int blockX, int blockY, int blockZ) {
        if (!this.looked) this.alike();
        if (this.only != null) return this.only;
        int x = blockX - 2;
        int y = blockY - 2;
        int z = blockZ - 2;

        int zoomX = x >> 2;
        int zoomY = y >> 2;
        int zoomZ = z >> 2;

        float fracZoomX = (x & 3) * 0.25f;
        float fracZoomY = (y & 3) * 0.25f;
        float fracZoomZ = (z & 3) * 0.25f;

        // mostly one biome fills all the cells around: then it does not matter which is the closest
        Biome[] around = this.around;
        boolean same = true;
        for (int i = 0; i < 8; ++i) {
            int cellX = zoomX + (i >> 2), cellY = zoomY + (i >> 1 & 1), cellZ = zoomZ + (i & 1);
            around[i] = this.biomes[getSectionIdx(cellX >> 2, cellY >> 2, cellZ >> 2) / BIOMES_PER_SECTION][getRelativeIdx(cellX & 3, cellY & 3, cellZ & 3)];
            same &= around[i] == around[0];
        }
        if (same) return around[0];

        int closest = 0;
        double closestDistance = Double.POSITIVE_INFINITY;

        for (int i = 0; i < 8; ++i) {
            boolean dirX = (i & 4) != 0;
            boolean dirY = (i & 2) != 0;
            boolean dirZ = (i & 1) != 0;

            int cellX = dirX ? zoomX + 1 : zoomX;
            int cellY = dirY ? zoomY + 1 : zoomY;
            int cellZ = dirZ ? zoomZ + 1 : zoomZ;

            float fCellX = dirX ? fracZoomX - 1.0f : fracZoomX;
            float fCellY = dirY ? fracZoomY - 1.0f : fracZoomY;
            float fCellZ = dirZ ? fracZoomZ - 1.0f : fracZoomZ;

            int baseSectionIdx = getSectionIdx(cellX >> 2, cellY >> 2, cellZ >> 2);
            int o = 3 * getOffset(baseSectionIdx, cellX, cellY, cellZ);
            float distance = Mth.square(fCellX + this.offsets[o]) + Mth.square(fCellY + this.offsets[o + 1]) + Mth.square(fCellZ + this.offsets[o + 2]);

            if (closestDistance > distance) {
                closest = i;
                closestDistance = distance;
            }
        }

        return around[closest];
    }

    private int getSectionIdx(int secX, int secY, int secZ) {
        return getRelativeSectionIdx(secX - this.secX, secY - this.secY, secZ - this.secZ);
    }

    private Biome only;         // when there is just one in all 27 sections
    private boolean looked;

    private void alike() {
        this.looked = true;
        Biome first = this.biomes[0][0];
        Biome[] last = null;
        for (Biome[] section : this.biomes) {
            if (section == last) continue;
            for (Biome b : section) if (b != first) return;
            last = section;
        }
        this.only = first;
    }

    /** Where the offset of a cell is: three numbers from three times this. */
    private int getOffset(int baseIndex, int cellX, int cellY, int cellZ) {
        int relCellX = cellX & 3;
        int relCellY = cellY & 3;
        int relCellZ = cellZ & 3;
        int idx = baseIndex + getRelativeIdx(relCellX, relCellY, relCellZ);

        if (this.offsets == null) {
            this.offsets = new float[SIZE * 3];
            this.known = new long[RenderRegion.SIZE];
        }
        if ((this.known[idx >> 6] >>> idx & 1) == 0) {
            this.known[idx >> 6] |= 1L << idx;
            this.computeCellOffset(3 * idx, this.biomeZoomSeed, cellX, cellY, cellZ);
        }

        return idx;
    }

    private void computeCellOffset(int at, long l, int cellX, int cellY, int cellZ) {
        long seed;
        seed = LinearCongruentialGenerator.next(l, cellX);
        seed = LinearCongruentialGenerator.next(seed, cellY);
        seed = LinearCongruentialGenerator.next(seed, cellZ);
        seed = LinearCongruentialGenerator.next(seed, cellX);
        seed = LinearCongruentialGenerator.next(seed, cellY);
        seed = LinearCongruentialGenerator.next(seed, cellZ);

        this.offsets[at] = getFiddle(seed);
        seed = LinearCongruentialGenerator.next(seed, l);
        this.offsets[at + 1] = getFiddle(seed);
        seed = LinearCongruentialGenerator.next(seed, l);
        this.offsets[at + 2] = getFiddle(seed);
    }

    private static float getFiddle(long l) {
        float d = Math.floorMod(l >> 24, 1024) * (1.0f / 1024.0f);
        return (d - 0.5f) * 0.9f;
    }

    private static int getRelativeSectionIdx(int x, int y, int z) {
        return ((x * RenderRegion.WIDTH * RenderRegion.WIDTH) + (y * RenderRegion.WIDTH) + z) * BIOMES_PER_SECTION;
    }

    private static int getRelativeIdx(int x, int y, int z) {
        return (x * ZOOM_LENGTH * ZOOM_LENGTH) + (y * ZOOM_LENGTH) + z;
    }

}
