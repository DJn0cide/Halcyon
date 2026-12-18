package net.vulkanmod.halcyon.rt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The scene's entry point (docs/plans/M2/design.md): sources register, rebuild() gathers their instances into one
 * world-space TLAS rebased on a 1,024-block grid around the camera. Shaders get the rebase origin and subtract it from
 * the camera. Nothing here knows chunks from entities from far tiles.
 */
public final class SceneAccel implements AutoCloseable {
    public static final int MASK_SOLID = 1, MASK_WATER = 2, MASK_FAR = 4;
    public static final long REBASE_GRID = 1024;

    private final List<AccelSource> sources = new ArrayList<>();
    private Tlas tlas;
    private double lastRebuildMs;
    private long rebaseX, rebaseY, rebaseZ;
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    public void add(AccelSource source) { sources.add(source); }

    /** Rebuilds the top level for a camera at the given world position (rebases when the camera crossed a grid line). */
    public Tlas rebuild(double camX, double camY, double camZ) {
        return rebuildAt(Math.floorDiv((long) Math.floor(camX), REBASE_GRID) * REBASE_GRID,
                Math.floorDiv((long) Math.floor(camY), REBASE_GRID) * REBASE_GRID,
                Math.floorDiv((long) Math.floor(camZ), REBASE_GRID) * REBASE_GRID);
    }

    /** Rebuilds with an explicit rebase origin (used by tests to force a rebase without moving the camera). */
    public Tlas rebuildAt(long rx, long ry, long rz) {
        long t0 = System.nanoTime();
        rebaseX = rx;
        rebaseY = ry;
        rebaseZ = rz;
        List<AccelInstance> all = new ArrayList<>();
        counts.clear();
        for (AccelSource s : sources) {
            int before = all.size();
            s.collect(all, rebaseX, rebaseY, rebaseZ);
            counts.put(s.name(), all.size() - before);
        }
        Tlas old = tlas;
        tlas = Tlas.build(all);
        if (old != null) old.close();
        lastRebuildMs = (System.nanoTime() - t0) * 1e-6;
        return tlas;
    }

    /** Wall time of the last rebuild: collecting instances, writing them, building and waiting (synchronous). */
    public double lastRebuildMs() { return lastRebuildMs; }

    public Tlas tlas() { return tlas; }
    public long rebaseX() { return rebaseX; }
    public long rebaseY() { return rebaseY; }
    public long rebaseZ() { return rebaseZ; }
    public Map<String, Integer> instanceCounts() { return counts; }

    @Override
    public void close() {
        if (tlas != null) tlas.close();
        tlas = null;
    }
}
