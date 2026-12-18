package net.vulkanmod.halcyon.rt;

import net.vulkanmod.render.chunk.ChunkStatusMap;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.SectionGrid;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.build.RenderRegionBuilder;
import net.vulkanmod.render.chunk.build.task.TaskDispatcher;

import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Rays need the world behind the camera and underground, but VulkanMod only meshes what the camera can see.
 * This meshes the rest, nearest first, and only while the builder threads have nothing else to do, so what is on
 * screen always goes first. Starting a build copies chunk data on the render thread (about 25 us), so the number
 * started is limited per second, not per frame. Off without ray tracing (-Dhalcyon.rt.offView=false turns it off too). docs/base.
 */
public final class OffViewMeshing {
    private static final boolean WANTED = !"false".equals(System.getProperty("halcyon.rt.offView"));
    /** Builds started per second (about 25 ms of render thread), the most saved up, and columns looked at per frame. */
    private static final int BUILDS_PER_SECOND = 1000, MOST_SAVED = 16, COLUMNS = 128;

    private static int[][] order = new int[0][];
    private static int radius = -1, centreX, centreZ, cursor;
    private static boolean passFoundWork, settled;
    private static volatile boolean changed;
    private static double allowance;
    private static long lastUpdate;

    /** True once a whole pass over the render distance found nothing left to build (or this is off). */
    public static boolean settled() {
        return (settled && !changed) || !active();
    }

    private static boolean active() {
        return WANTED && RtSupport.enabled();
    }

    /** Once per frame from WorldRenderer, with the camera's section coordinates. */
    public static void update(SectionGrid grid, TaskDispatcher dispatcher, RenderRegionBuilder regions,
                              int renderDistance, int x, int z, int minSectionY, int sectionsY) {
        if (!active() || grid == null) return;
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
        if (changed) {
            changed = false;
            restart();
        }
        // Nothing left to do: cost nothing until a section changes or the camera moves to another one.
        if (settled) return;
        if (!dispatcher.isIdle()) {
            return;
        }

        for (int column = 0; column < COLUMNS && allowance >= 1 && !settled; column++) {
            int builds = 0;
            int chunkX = centreX + order[cursor][0], chunkZ = centreZ + order[cursor][1];
            if (ChunkStatusMap.INSTANCE.chunkRenderReady(chunkX, chunkZ)) {
                LevelChunk chunk = WorldRenderer.getLevel().getChunk(chunkX, chunkZ);
                for (int y = minSectionY; y < minSectionY + sectionsY; y++) {
                    RenderSection section = grid.getSectionAtBlockPos(chunkX << 4, y << 4, chunkZ << 4);
                    if (section == null || section.xOffset() != chunkX << 4 || section.zOffset() != chunkZ << 4
                            || (!section.isDirty() && section.isCompiled())) continue;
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

    static double refill(double allowance, double seconds) {
        return Math.min(MOST_SAVED, allowance + seconds * BUILDS_PER_SECOND);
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
