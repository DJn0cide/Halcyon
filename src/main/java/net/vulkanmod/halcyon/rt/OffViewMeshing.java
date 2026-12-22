package net.vulkanmod.halcyon.rt;

import net.vulkanmod.render.chunk.ChunkStatusMap;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.SectionGrid;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.build.RenderRegionBuilder;
import net.vulkanmod.render.chunk.build.task.TaskDispatcher;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Rays need the world behind the camera and underground, but VulkanMod only meshes what the camera can see.
 * This meshes the rest, nearest first, and only while the builder threads have nothing else to do, so what is on
 * screen always goes first. Starting a build copies chunk data on the render thread (about 25 us), so the number
 * started is limited per second, not per frame. Sections next to a changed block skip both waits, so an edit out of
 * view is not stuck behind streaming. {@link CaveCut} leaves far ground out, and it is freed again here. Off without ray tracing (-Dhalcyon.rt.offView=false turns it off too). docs/base.
 */
public final class OffViewMeshing {
    /** Block changes the client has seen (the bench times reactions from it). */
    public static int changes;

    /** Part of the ray tracing frame work: only with -Dhalcyon.rt.accel (its hooks are the halcyon.accel mixins). */
    private static final boolean WANTED = Boolean.getBoolean("halcyon.rt.accel")
            && !"false".equals(System.getProperty("halcyon.rt.offView"));
    /** Builds started per second (about 25 ms of render thread), the most saved up, and columns looked at per frame. */
    private static final int BUILDS_PER_SECOND = 1000, MOST_SAVED = 16, COLUMNS = 128;

    /** The bench raises this while it waits for the world (1 in play and while it records). */
    public static volatile int boost = 1;

    private static int[][] order = new int[0][];
    private static int radius = -1, centreX, centreZ, cursor;
    private static boolean passFoundWork, settled;
    private static volatile boolean changed;
    /** Most edited sections started in one frame: an explosion or flowing water touches many. */
    private static final int EDITS = 64;
    private static final Set<BlockPos> edited = new LinkedHashSet<>();
    private static double allowance;
    private static long lastUpdate;
    private static boolean underground;
    /** Vertex bytes freed because the camera moved away (memory log). */
    private static long releasedBytes;

    public static long releasedBytes() {
        return releasedBytes;
    }

    /** True once a whole pass over the render distance found nothing left to build (or this is off). */
    public static boolean settled() {
        return (settled && !changed) || !active();
    }

    private static boolean active() {
        return WANTED && RtSupport.enabled();
    }

    /** Once per frame from WorldRenderer, with the camera's section coordinates. */
    public static void update(SectionGrid grid, TaskDispatcher dispatcher, RenderRegionBuilder regions,
                              int renderDistance, int x, int z, int minSectionY, int sectionsY, Vec3 camera) {
        if (!active() || grid == null) return;
        buildEdited(grid, dispatcher, regions);
        long now = System.nanoTime();
        allowance = refill(allowance, (now - lastUpdate) * 1e-9);
        lastUpdate = now;
        if (renderDistance != radius) {
            radius = renderDistance;
            order = nearestFirst(radius);
            restart();
        }
        if (x != centreX || z != centreZ) {
            centreX = x;
            centreZ = z;
            restart();
        }
        ClientLevel level = WorldRenderer.getLevel();
        int cameraX = Mth.floor(camera.x), cameraZ = Mth.floor(camera.z);
        boolean below = CaveCut.underground(underground, camera.y,
                CaveCut.ground(level.getChunk(x, z), cameraX & 15, cameraZ & 15));
        if (below != underground) {
            underground = below;
            restart();
        }
        if (changed) {
            changed = false;
            restart();
        }
        // Nothing left to do: cost nothing until a section changes or the camera moves to another one.
        if (settled) return;
        if (!dispatcher.isIdle()) {
            return;
        }

        for (int column = 0; column < COLUMNS * boost && allowance >= 1 && !settled; column++) {
            int builds = 0;
            int chunkX = centreX + order[cursor][0], chunkZ = centreZ + order[cursor][1];
            if (ChunkStatusMap.INSTANCE.chunkRenderReady(chunkX, chunkZ)) {
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                int chunks = Math.max(Math.abs(order[cursor][0]), Math.abs(order[cursor][1]));
                int cutChunks = underground ? 0 : CaveCut.CHUNKS;
                int lowest = cutChunks > 0 && chunks > cutChunks ? CaveCut.lowestAround(level, chunkX, chunkZ) : 0;
                for (int y = minSectionY; y < minSectionY + sectionsY; y++) {
                    RenderSection section = grid.getSectionAtBlockPos(chunkX << 4, y << 4, chunkZ << 4);
                    if (section == null || section.xOffset() != chunkX << 4 || section.zOffset() != chunkZ << 4) continue;
                    if (!section.seen && CaveCut.cut(cutChunks, chunks, (y << 4) + 15, lowest)) {
                        if (!section.isCompiled()) continue;
                        // Built while it was near. Freed a little further out, so walking to and fro does not churn.
                        if (CaveCut.cut(cutChunks + 2, chunks, (y << 4) + 15, lowest) && !section.isCompletelyEmpty()) {
                            releasedBytes += section.release();
                            continue;
                        }
                    }
                    if (!section.isDirty() && section.isCompiled()) continue;
                    // Air has nothing for a ray to hit, and building it still copies its surroundings. A section that
                    // had blocks and no longer does is not "completely empty" yet, so it is still rebuilt.
                    if (section.isCompletelyEmpty() && chunk.getSection(y - minSectionY).hasOnlyAir()) continue;
                    if (section.rebuildChunkAsync(dispatcher, regions)) {
                        section.setNotDirty();
                        builds++;
                    }
                }
            }
            // A column is finished once started, so the allowance may go a little below zero.
            allowance -= builds;
            if (builds > 0) passFoundWork = true;
            if (++cursor == order.length) {
                settled = !passFoundWork;
                passFoundWork = false;
                cursor = 0;
            }
        }
    }

    /** A section was marked dirty (block change, chunk arrival): look again. */
    public static void wake() {
        changed = true;
    }

    /** A block changed (render thread): remember the sections whose meshes it can alter. */
    public static void blockChanged(int x, int y, int z) {
        if (!active()) return;
        CaveCut.forget(x >> 4, z >> 4);
        GroundMap.forget(x >> 4, z >> 4);
        changes++;
        edited.addAll(touched(x, y, z));
    }

    /** Section coordinates of the block and of its neighbours: a face next to a section border belongs to two. */
    static Set<BlockPos> touched(int x, int y, int z) {
        Set<BlockPos> sections = new LinkedHashSet<>();
        for (int i = 0; i < 27; i++)
            sections.add(new BlockPos((x + i % 3 - 1) >> 4, (y + i / 3 % 3 - 1) >> 4, (z + i / 9 - 1) >> 4));
        return sections;
    }

    /** Those the camera sees were already rebuilt by the sight walk and are no longer dirty. */
    private static void buildEdited(SectionGrid grid, TaskDispatcher dispatcher, RenderRegionBuilder regions) {
        Iterator<BlockPos> it = edited.iterator();
        for (int started = 0; it.hasNext() && started < EDITS; ) {
            BlockPos at = it.next();
            it.remove();
            RenderSection section = grid.getSectionAtBlockPos(at.getX() << 4, at.getY() << 4, at.getZ() << 4);
            if (section == null || section.xOffset() != at.getX() << 4 || section.zOffset() != at.getZ() << 4
                    || !section.isDirty()) continue;
            if (section.rebuildChunkAsync(dispatcher, regions)) {
                section.setNotDirty();
                started++;
            }
        }
    }

    static double refill(double allowance, double seconds) {
        return Math.min(MOST_SAVED * boost, allowance + seconds * BUILDS_PER_SECOND * boost);
    }

    private static void restart() {
        cursor = 0;
        passFoundWork = false;
        settled = false;
    }

    /** Chunk offsets of a square of the given radius, nearest first. */
    static int[][] nearestFirst(int radius) {
        int side = 2 * radius + 1;
        int[][] offsets = new int[side * side][];
        for (int i = 0; i < offsets.length; i++) offsets[i] = new int[]{i % side - radius, i / side - radius};
        Arrays.sort(offsets, Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        return offsets;
    }
}
