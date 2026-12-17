package net.vulkanmod.halcyon.rt;

import net.vulkanmod.render.chunk.ChunkStatusMap;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.SectionGrid;
import net.vulkanmod.render.chunk.build.RenderRegionBuilder;
import net.vulkanmod.render.chunk.build.task.TaskDispatcher;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Rays need the world behind the camera and underground, but VulkanMod only meshes what the camera can see.
 * This meshes the rest, nearest first, and only while the builder threads have nothing else to do, so what is on
 * screen always goes first. Off without ray tracing (-Dhalcyon.rt.offView=false turns it off too). docs/base.
 */
public final class OffViewMeshing {
    private static final boolean WANTED = !"false".equals(System.getProperty("halcyon.rt.offView"));
    /** Per frame: builds started, and columns looked at to find them. */
    private static final int BUILDS = 16, COLUMNS = 128;

    private static int[][] order = new int[0][];
    private static int radius = -1, centreX, centreZ, cursor;
    private static boolean passFoundWork, settled;
    private static volatile boolean changed;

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

        int builds = 0;
        for (int column = 0; column < COLUMNS && builds < BUILDS && !settled; column++) {
            int chunkX = centreX + order[cursor][0], chunkZ = centreZ + order[cursor][1];
            if (ChunkStatusMap.INSTANCE.chunkRenderReady(chunkX, chunkZ)) {
                for (int y = minSectionY; y < minSectionY + sectionsY; y++) {
                    RenderSection section = grid.getSectionAtBlockPos(chunkX << 4, y << 4, chunkZ << 4);
                    if (section == null || section.xOffset() != chunkX << 4 || section.zOffset() != chunkZ << 4
                            || (!section.isDirty() && section.isCompiled())) continue;
                    if (section.rebuildChunkAsync(dispatcher, regions)) {
                        section.setNotDirty();
                        builds++;
                    }
                }
            }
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
