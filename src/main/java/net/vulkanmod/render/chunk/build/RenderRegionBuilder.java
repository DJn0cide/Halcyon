package net.vulkanmod.render.chunk.build;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.vulkanmod.interfaces.biome.BiomeManagerExtended;
import net.vulkanmod.render.chunk.build.biome.BiomeData;

public class RenderRegionBuilder {
    private static final DataLayer DEFAULT_SKY_LIGHT_DATA_LAYER = new DataLayer(15);
    private static final DataLayer DEFAULT_BLOCK_LIGHT_DATA_LAYER = new DataLayer(0);

    /** What the builder threads need of a section: copies nothing changes any more, shared by all the sections around it that are built in the same frame. */
    private record Copy(PalettedContainer<BlockState> states, DataLayer[] light, Biome[] biomes) {}
    private final Long2ObjectOpenHashMap<Copy> copies = new Long2ObjectOpenHashMap<>();

    /** Once per frame, before anything is built: blocks may have changed since the last one. */
    public void newFrame() { if (!copies.isEmpty()) copies.clear(); }

    public RenderRegion createRegion(Level level, int secX, int secY, int secZ) {
        LevelChunk levelChunk = level.getChunk(secX, secZ);
        var sections = levelChunk.getSections();
        LevelChunkSection section = sections[level.getSectionIndexFromSectionY(secY)];

        if (section == null || section.hasOnlyAir())
            return null;

        var blockEntityMap = levelChunk.getBlockEntities();

        int minSecX = secX - 1;
        int minSecZ = secZ - 1;
        int minSecY = secY - 1;
        int maxSecX = secX + 1;
        int maxSecZ = secZ + 1;
        int maxSecY = secY + 1;

        PalettedContainer<BlockState>[] blockData = new PalettedContainer[RenderRegion.SIZE];

        DataLayer[][] lightData = new DataLayer[RenderRegion.SIZE][];

        long biomeZoomSeed = BiomeManagerExtended.of(level.getBiomeManager()).getBiomeZoomSeed();
        BiomeData biomeData = new BiomeData(biomeZoomSeed, minSecX, minSecY, minSecZ);

        final int minHeightSec = level.getMinBuildHeight() >> 4;
        for (int x = minSecX; x <= maxSecX; ++x) {
            for (int z = minSecZ; z <= maxSecZ; ++z) {
                LevelChunk levelChunk1 = null;

                for (int y = minSecY; y <= maxSecY; ++y) {
                    long key = SectionPos.asLong(x, y, z);
                    Copy copy = copies.get(key);
                    if (copy == null) {
                        if (levelChunk1 == null) levelChunk1 = level.getChunk(x, z);
                        sections = levelChunk1.getSections();
                        int sectionIdx = y - minHeightSec;
                        section = sectionIdx >= 0 && sectionIdx < sections.length ? sections[sectionIdx] : null;
                        copy = new Copy(section == null || section.hasOnlyAir() ? null : section.getStates().copy(),
                                getSectionDataLayers(level, SectionPos.of(x, y, z)), BiomeData.biomes(level, section));
                        copies.put(key, copy);
                    }

                    final int relX = (x - minSecX), relY = (y - minSecY), relZ = (z - minSecZ);
                    final int idx = (relY * RenderRegion.WIDTH + relZ) * RenderRegion.WIDTH + relX;
                    blockData[idx] = copy.states;
                    lightData[idx] = copy.light;
                    biomeData.set(relX, relY, relZ, copy.biomes);
                }
            }
        }

        return new RenderRegion(level, secX, secY, secZ, blockData, lightData, biomeData, blockEntityMap);
    }

    private DataLayer[] getSectionDataLayers(Level level, SectionPos pos) {
        DataLayer[] dataLayers = new DataLayer[2];

        DataLayer blockDataLayer;
        blockDataLayer = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getDataLayerData(pos);

        if (blockDataLayer == null)
            blockDataLayer = DEFAULT_BLOCK_LIGHT_DATA_LAYER;

        dataLayers[LightLayer.BLOCK.ordinal()] = blockDataLayer;

        DataLayer skyDataLayer;
        if (level.dimensionType().hasSkyLight()) {
            skyDataLayer = level.getLightEngine().getLayerListener(LightLayer.SKY).getDataLayerData(pos);

            if (skyDataLayer == null)
                skyDataLayer = DEFAULT_SKY_LIGHT_DATA_LAYER;
        } else
            skyDataLayer = null;

        dataLayers[LightLayer.SKY.ordinal()] = skyDataLayer;

        return dataLayers;
    }

    public void clear() {
        this.copies.clear();
    }
}
