package net.vulkanmod.halcyon.rt;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import java.util.Arrays;

/**
 * Which chunk vertices the ray tracing structures still need (docs/plans/M2/gbuffer.md, "Vertex addresses").
 *
 * The shaders read a hit's vertices live from its chunk area's buffer. A structure that waits for its rebuild is traced
 * meanwhile, so the vertices it was built from must stay where they are: the memory manager asks held() before it gives
 * a freed segment to another section. Counted per (area, byte offset), as AreaAddresses.encode writes it, because a
 * compacted copy shares its geometry with the version it replaces. Main thread only.
 */
final class VertexPins {
    private final Long2IntOpenHashMap segments = new Long2IntOpenHashMap();
    private int[] areas = new int[256];

    void hold(long[] geometry) {
        for (long g : geometry) {
            segments.addTo(g, 1);
            int a = area(g);
            if (a >= areas.length) areas = Arrays.copyOf(areas, Math.max(a + 1, areas.length * 2));
            areas[a]++;
        }
    }

    /** Undoes one hold() of the same geometry. */
    void release(long[] geometry) {
        for (long g : geometry) {
            if (segments.addTo(g, -1) == 1) segments.remove(g);
            areas[area(g)]--;
        }
    }

    boolean held(int area, long byteOffset) { return segments.containsKey(AreaAddresses.encode(area, byteOffset)); }

    /** Any segment of this area is held: its number must not go to another buffer yet. */
    boolean areaHeld(int area) { return area < areas.length && areas[area] > 0; }

    int size() { return segments.size(); }

    static int area(long geometry) { return (int) (geometry >>> 32) & 0x7FFFFFFF; }
}
