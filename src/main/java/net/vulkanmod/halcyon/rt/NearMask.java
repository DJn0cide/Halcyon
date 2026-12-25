package net.vulkanmod.halcyon.rt;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;

import java.util.Arrays;

/**
 * Which chunks around the camera really stand in the ray tracing scene, one bit each: far land is drawn in all the others. A chunk counts from the
 * moment its surface is meshed and in a structure until it leaves; a block changed in it takes nothing away.
 */
final class NearMask {
    static final int SIDE = 128, WORDS = SIDE * SIDE / 32;

    final int[] bits = new int[WORDS];
    int shown;
    /** So many chunks to every side of the camera's are all in the scene; -1: not even its own. */
    int complete = -1;
    private final LevelChunk[] have = new LevelChunk[SIDE * SIDE];
    private final RenderSection[] section = new RenderSection[SIDE * SIDE];
    private ClientLevel last;
    private int lastX, lastZ, lastR = -1, turn;

    /** Once per frame. True when a bit changed. */
    boolean update(ClientLevel level, int renderDistance, double camX, double camZ, AccelScheduler structures) {
        var grid = WorldRenderer.getInstance().getSectionGrid();
        if (level != last || grid == null) {
            last = level;
            Arrays.fill(have, null);
            Arrays.fill(section, null);
            boolean any = shown > 0;
            Arrays.fill(bits, 0);
            complete = -1;
            shown = 0;
            if (any || grid == null) return any;
        }
        int r = Math.min(renderDistance + 2, SIDE / 2 - 1), cx = (int) Math.floor(camX) >> 4, cz = (int) Math.floor(camZ) >> 4;
        boolean changed = false, moving = false;
        if (cx != lastX || cz != lastZ || r != lastR) {        // what the camera left behind
            for (int dz = -SIDE / 2; dz < SIDE / 2; dz++) for (int dx = -SIDE / 2; dx < SIDE / 2; dx++)
                if (Math.abs(dx) > r || Math.abs(dz) > r) {
                    int i = slot(cx + dx, cz + dz);
                    have[i] = null;
                    changed |= set(i, false);
                }
            lastX = cx; lastZ = cz; lastR = r;
            moving = true;
        }
        turn++;
        long t0 = System.nanoTime();
        for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
            int x = cx + dx, z = cz + dz, i = slot(x, z);
            if (have[i] == null && ((i + turn & 7) != 0 || System.nanoTime() - t0 > 500_000)) continue;   // one that is not there yet: every eighth frame
            changed |= set(i, inScene(level, grid, x, z, i, structures));
        }
        if (changed || moving) complete = complete(cx, cz, r);
        return changed;
    }

    private boolean at(int x, int z) { int i = slot(x, z); return (bits[i >> 5] >>> (i & 31) & 1) != 0; }

    private int complete(int cx, int cz, int r) {
        for (int s = 0; s <= r; s++) for (int i = -s; i <= s; i++)
            if (!at(cx + i, cz - s) || !at(cx + i, cz + s) || !at(cx - s, cz + i) || !at(cx + s, cz + i)) return s - 1;
        return r;
    }

    private boolean set(int i, boolean now) {
        if (now == ((bits[i >> 5] >>> (i & 31) & 1) != 0)) return false;
        bits[i >> 5] ^= 1 << (i & 31);
        shown += now ? 1 : -1;
        return true;
    }

    static int slot(int x, int z) { return (z & SIDE - 1) * SIDE + (x & SIDE - 1); }

    private boolean inScene(ClientLevel level, net.vulkanmod.render.chunk.SectionGrid grid, int x, int z, int i, AccelScheduler structures) {
        LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
        if (chunk != null && chunk == have[i]) {           // it was: still there as long as its section stays this chunk's
            RenderSection s = section[i];
            if (s.xOffset() == x << 4 && s.zOffset() == z << 4 && s.isCompiled()) return true;
        }
        have[i] = null;
        if (chunk == null) return false;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        short[] ground = CaveCut.heights(chunk);
        for (int c = 0; c < 256; c += 5) {
            int y = ground[c];
            lo = Math.min(lo, y); hi = Math.max(hi, y);
        }
        RenderSection top = null;
        for (int y = lo >> 4; y <= hi >> 4; y++) {
            int in = chunk.getSectionIndexFromSectionY(y);     // only air, between the ground and what floats over it: may never be built, and nothing is missing
            if (in >= 0 && in < chunk.getSectionsCount() && chunk.getSection(in).hasOnlyAir()) continue;
            RenderSection s = grid.getSectionAtBlockPos(x << 4, y << 4, z << 4);
            if (s == null) continue;
            if (s.xOffset() != x << 4 || s.zOffset() != z << 4 || !s.isCompiled() || structures.waiting(s)) return false;
            top = s;
        }
        if (top == null) return false;
        have[i] = chunk;
        section[i] = top;
        return true;
    }
}
