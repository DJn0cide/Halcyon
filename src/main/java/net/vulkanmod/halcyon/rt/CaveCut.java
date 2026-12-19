package net.vulkanmod.halcyon.rt;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.chunk.LevelChunk;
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

    private record Ground(LevelChunk chunk, int lowest) {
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

    private static int lowest(ClientLevel level, int chunkX, int chunkZ) {
        LevelChunk chunk = level.getChunk(chunkX, chunkZ);
        long key = ChunkPos.asLong(chunkX, chunkZ);
        Ground cached = CACHE.get(key);
        if (cached != null && cached.chunk == chunk) return cached.lowest;
        int lowest = Integer.MAX_VALUE;
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) lowest = Math.min(lowest, ground(chunk, x, z));
        if (CACHE.size() > 8192) CACHE.clear();
        CACHE.put(key, new Ground(chunk, lowest));
        return lowest;
    }

    /**
     * Height of the highest solid block in a column. The client's height maps stop at water and leaves, so walk down
     * from the surface one: seabeds and forest floors are what counts.
     */
    static int ground(LevelChunk chunk, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        while (y > chunk.getMinBuildHeight() && !chunk.getBlockState(pos.setY(y))
                .isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) y--;
        return y;
    }

    /** A block changed there: its ground may have moved. */
    static void forget(int chunkX, int chunkZ) {
        CACHE.remove(ChunkPos.asLong(chunkX, chunkZ));
    }
}
