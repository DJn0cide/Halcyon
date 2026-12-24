package net.vulkanmod.halcyon.rt;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Leaves unseen geometry far below ground out of memory: beyond a few chunks, a section wholly under the surface is
 * not built, unless the camera is underground itself. What the camera has seen is never affected. docs/base.
 * -Dhalcyon.rt.caveCut=chunks sets the distance, 0 turns it off.
 */
final class CaveCut {
    static final int CHUNKS = Integer.getInteger("halcyon.rt.caveCut", 8);
    /** Blocks under the lowest ground that are still built: cave mouths, overhangs, the foot of cliffs. */
    private static final int MARGIN = 8;

    /** The highest solid block of each column (z, x), and the lowest of them. */
    private record Ground(LevelChunk chunk, short[] heights, int lowest) {
    }

    private static final Long2ObjectOpenHashMap<Ground> CACHE = new Long2ObjectOpenHashMap<>();

    /** Is a section whose top block is at {@code sectionTop}, {@code chunks} away, left out? */
    static boolean cut(int cutChunks, int chunks, int sectionTop, int lowestGround) {
        return cutChunks > 0 && chunks > cutChunks && sectionTop < lowestGround - MARGIN;
    }

    static boolean underground(boolean was, double cameraY, int ground) {
        return was ? cameraY < ground + 1 : cameraY < ground - 1;
    }

    /** The lowest ground in a chunk column and its 8 neighbours. */
    static int lowestAround(ClientLevel level, int chunkX, int chunkZ) {
        int lowest = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                lowest = Math.min(lowest, lowest(level, chunkX + dx, chunkZ + dz));
        return lowest;
    }

    private static int lowest(ClientLevel level, int chunkX, int chunkZ) { return measured(level.getChunk(chunkX, chunkZ)).lowest; }

    private static Ground measured(LevelChunk chunk) {
        long key = chunk.getPos().toLong();
        Ground cached = CACHE.get(key);
        if (cached != null && cached.chunk == chunk) return cached;
        short[] heights = new short[256];
        int lowest = Integer.MAX_VALUE;
        for (int c = 0; c < 256; c++) {
            int y = measure(chunk, c & 15, c >> 4);
            heights[c] = (short) y;
            lowest = Math.min(lowest, y);
        }
        if (CACHE.size() > 8192) CACHE.clear();
        Ground g = new Ground(chunk, heights, lowest);
        CACHE.put(key, g);
        return g;
    }

    /** The ground of every column of a chunk (z, x), measured once for all who ask until a block changes there. Not to be written to. */
    static short[] heights(LevelChunk chunk) { return measured(chunk).heights; }

    static int ground(LevelChunk chunk, int x, int z) { return measured(chunk).heights[z << 4 | x]; }

    /**
     * Height of the highest solid block in a column. The client's height maps stop at water and leaves, so walk down
     * from the surface one: seabeds and forest floors are what counts.
     */
    private static int measure(LevelChunk chunk, int x, int z) {
        int floor = chunk.getMinBuildHeight(), y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        LevelChunkSection[] sections = chunk.getSections();
        while (y > floor) {
            LevelChunkSection s = sections[y - floor >> 4];
            if (s.hasOnlyAir()) { y = Math.max(floor, (y & ~15) - 1); continue; }
            do {
                if (s.getBlockState(x, y & 15, z).isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return y;
            } while ((--y & 15) != 15 && y > floor);
        }
        return y;
    }

    /** A block changed there: its ground may have moved. */
    static void forget(int chunkX, int chunkZ) {
        CACHE.remove(ChunkPos.asLong(chunkX, chunkZ));
    }
}
