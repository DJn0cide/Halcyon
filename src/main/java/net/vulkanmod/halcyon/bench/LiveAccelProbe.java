package net.vulkanmod.halcyon.bench;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.halcyon.rt.AccelScheduler;
import net.vulkanmod.halcyon.rt.FakeFarSource;
import net.vulkanmod.halcyon.rt.SceneAccel;
import net.vulkanmod.halcyon.rt.TraceProbe;
import net.vulkanmod.vulkan.Vulkan;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.lwjgl.vulkan.VK10.vkDeviceWaitIdle;

/**
 * Bench driver for the live scheduler (-PhalcyonAccel): at the end of warm-up it waits until the scheduler has nothing
 * left to build, then runs TraceProbe against the live top level, forces a rebase 1,024 blocks away and probes again
 * (the grids must be identical). poll() is called once a tick; the world keeps rendering between steps. Also writes the
 * "accelLive" report (statistics of the recording window, memory by role).
 */
final class LiveAccelProbe {
    private enum Phase { WAIT_IDLE, FAR_TILE, PROBE, REBASE_WAIT, COOL, DONE }

    private static Phase phase = Phase.WAIT_IDLE;
    private static int idleTicks, waitTicks;
    private static long started;
    private static FakeFarSource far;
    private static Map<String, Object> result = new LinkedHashMap<>();
    private static Map<String, Object> firstProbe;

    private LiveAccelProbe() {}

    /** Returns true when all steps are done. */
    static void reset() {
        phase = Phase.WAIT_IDLE;
        idleTicks = waitTicks = 0;
        started = 0;
        far = null;
        result = new LinkedHashMap<>();
        firstProbe = null;
    }

    /** The traced grid, rebase and entity check after settling (seconds per scene): only when asked for. */
    private static final boolean CHECK = Boolean.getBoolean("halcyon.bench.probe");

    static boolean poll() {
        if (AccelFrame.failed()) {
            result.put("error", AccelFrame.error());
            return true;
        }
        AccelScheduler sch = AccelFrame.scheduler();
        SceneAccel scene = AccelFrame.scene();
        if (sch == null || scene == null) return false;
        if (started == 0) started = System.nanoTime();
        var mc = Minecraft.getInstance();
        switch (phase) {
            case WAIT_IDLE -> {
                idleTicks = sch.idle() && scene.liveReady() ? idleTicks + 1 : 0;
                double waited = (System.nanoTime() - started) * 1e-9;
                if (idleTicks >= 30 || waited > 120) {
                    result.put("settleSeconds", Math.round(waited * 10) / 10.0);
                    result.put("settledIdle", idleTicks >= 30);
                    result.put("fill", windowMap(sch, scene));
                    result.put("structuresAtSettle", sch.structureCount());
                    result.put("compactedMBAtSettle", mb(sch.compactedBytes()));
                    result.put("uncompactedMBAtSettle", mb(sch.uncompactedBytes()));
                    if (!CHECK) {
                        phase = Phase.DONE;
                        return true;
                    }
                    var cam = mc.gameRenderer.getMainCamera().getPosition();
                    far = new FakeFarSource((float) Math.floor(cam.x) + 20, 300f, (float) Math.floor(cam.z) - 16, 32f);
                    scene.add(far);
                    scene.invalidate();
                    waitTicks = 0;
                    phase = Phase.FAR_TILE;
                }
            }
            case FAR_TILE -> {
                if (++waitTicks >= 6) phase = Phase.PROBE;
            }
            case PROBE -> {
                vkDeviceWaitIdle(Vulkan.getVkDevice());
                try {
                    TraceProbe.entityBoxes = collectBoxes(mc);
                    result.put("entityBoxesFromGame", TraceProbe.entityBoxes.size());
                    firstProbe = TraceProbe.run(scene, far);
                    result.put("probe", firstProbe);
                } catch (Throwable t) {
                    t.printStackTrace();
                    result.put("probe", Map.of("error", String.valueOf(t)));
                    phase = Phase.DONE;
                    return true;
                }
                scene.forceRebase(scene.rebaseX() - 1024, scene.rebaseY(), scene.rebaseZ() + 1024);
                waitTicks = 0;
                phase = Phase.REBASE_WAIT;
            }
            case REBASE_WAIT -> {
                if (++waitTicks >= 6) {
                    vkDeviceWaitIdle(Vulkan.getVkDevice());
                    Map<String, Object> rebase = new LinkedHashMap<>();
                    rebase.put("rebaseOrigin", scene.rebaseX() + "," + scene.rebaseY() + "," + scene.rebaseZ());
                    try {
                        Map<String, Object> p2 = TraceProbe.run(scene, far);
                        rebase.put("gridIdenticalToFirst", firstProbe.get("grid").equals(p2.get("grid")));
                        rebase.put("grid", p2.get("grid"));
                        rebase.put("primary", p2.get("primary"));
                    } catch (Throwable t) {
                        t.printStackTrace();
                        rebase.put("error", String.valueOf(t));
                    }
                    result.put("rebaseCheck", rebase);
                    scene.clearForcedRebase();
                    scene.remove(far);
                    vkDeviceWaitIdle(Vulkan.getVkDevice());
                    far.close();
                    waitTicks = 0;
                    phase = Phase.COOL;   // let the stalls of the probe pass before frames are recorded
                }
            }
            case COOL -> {
                if (++waitTicks >= 120) {
                    phase = Phase.DONE;
                    return true;
                }
            }
            case DONE -> {
                return true;
            }
        }
        return false;
    }

    /** What the game says is near the camera: entities (not the player) and blocks with a block entity. */
    private static java.util.List<TraceProbe.Box> collectBoxes(Minecraft mc) {
        var out = new java.util.ArrayList<TraceProbe.Box>();
        var cam = mc.gameRenderer.getMainCamera().getPosition();
        for (var e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.distanceToSqr(cam) > 30 * 30) continue;
            var b = e.getBoundingBox();
            out.add(new TraceProbe.Box(e.getType().toShortString(), b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        }
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        int cx = (int) Math.floor(cam.x), cy = (int) Math.floor(cam.y), cz = (int) Math.floor(cam.z);
        for (int x = cx - 20; x <= cx + 20; x++)
            for (int z = cz - 20; z <= cz + 20; z++)
                for (int y = cy - 2; y <= cy + 4; y++) {
                    pos.set(x, y, z);
                    var st = mc.level.getBlockState(pos);
                    if (!st.hasBlockEntity()) continue;
                    var s = st.getShape(mc.level, pos);
                    if (s.isEmpty()) continue;
                    var b = s.bounds();
                    out.add(new TraceProbe.Box(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock())
                            .getPath(), x + b.minX, y + b.minY, z + b.minZ, x + b.maxX, y + b.maxY, z + b.maxZ));
                }
        return out;
    }

    static Map<String, Object> result() { return result; }

    /** Statistics of the recording window plus memory by role. Null when the live scheduler was not used. */
    static Map<String, Object> report() {
        if (!AccelFrame.ENABLED) return null;
        Map<String, Object> out = new LinkedHashMap<>(result);
        AccelScheduler sch = AccelFrame.scheduler();
        SceneAccel scene = AccelFrame.scene();
        if (sch == null || scene == null) {
            out.put("error", AccelFrame.error() == null ? "never started" : AccelFrame.error());
            return out;
        }
        if (AccelFrame.failed()) out.put("error", AccelFrame.error());
        Map<String, Object> w = windowMap(sch, scene);
        out.put("window", w);
        if (net.vulkanmod.halcyon.rt.PrimaryPass.enabled()) {
            var pr = new LinkedHashMap<String, Object>(net.vulkanmod.halcyon.rt.PrimaryPass.report());
            var gb = net.vulkanmod.halcyon.rt.PrimaryPass.gbuffer();
            pr.put("gbufferMB", gb == null ? 0 : Math.round(gb.bytes() / 1048.576) / 1000.0);
            pr.put("debugView", net.vulkanmod.halcyon.rt.PrimaryPass.VIEWS[net.vulkanmod.halcyon.rt.PrimaryPass.debugView]);
            pr.put("failed", net.vulkanmod.halcyon.rt.PrimaryPass.failed());
            out.put("primary", pr);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("structures", sch.structureCount());
        m.put("instances", scene.liveCount());
        m.put("steadyCompactedMB", mb(sch.compactedBytes()));
        m.put("uncompactedNowMB", mb(sch.uncompactedBytes()));
        m.put("peakUncompactedMB", mb(sch.peakUncompactedBytes()));
        m.put("peakChunkStructuresMB", mb(sch.peakTotalBytes()));
        m.put("uncompactedCapMB", mb(128L << 20));
        m.put("scratchMB", mb(sch.scratchTotalBytes()));
        m.put("topLevelRingMB", mb(scene.ringBytes()));
        m.put("entityMB", mb(net.vulkanmod.halcyon.rt.EntityCapture.get().bytes()));
        m.put("steadyTotalMB", mb(sch.compactedBytes() + sch.uncompactedBytes() + scene.ringBytes()));
        out.put("sway", sch.swayReport());
        out.put("memory", m);
        return out;
    }

    /** Scheduler statistics since the last reset (the whole run for "fill", the recording window for "window"). */
    private static Map<String, Object> windowMap(AccelScheduler sch, SceneAccel scene) {
        var s = sch.stats();
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("frames", s.frames);
        w.put("schedulerCpuMsAvg", s.frames == 0 ? 0 : round(s.cpuMsSum / s.frames));
        double[] h = Arrays.copyOf(s.cpuHist, s.cpuHistN);
        Arrays.sort(h);
        w.put("schedulerCpuMsP99", h.length == 0 ? 0 : round(h[(int) Math.min(h.length - 1, h.length * 0.99)]));
        w.put("schedulerCpuMsMax", round(s.cpuMsMax));
        w.put("tlasBuilds", scene.tlasBuilds);
        w.put("tlasRefits", scene.tlasRefits);
        w.put("tlasRecordMsAvg", scene.tlasBuilds == 0 ? 0 : round(scene.recordMsSum / scene.tlasBuilds));
        w.put("tlasRecordMsMax", round(scene.recordMsMax));
        w.put("rebases", scene.rebases);
        w.put("builds", s.builds);
        w.put("maxBuildsInOneFrame", s.maxBuildsFrame);
        w.put("trianglesBuilt", s.trianglesBuilt);
        w.put("maxTrianglesInOneBuild", s.maxTrianglesOneBuild);
        w.put("compactions", s.compactions);
        w.put("dirtyToBuildMsAvg", s.latencyCount == 0 ? 0 : round(s.latencyMsSum / s.latencyCount));
        w.put("dirtyToBuildMsMax", round(s.latencyMsMax));
        w.put("maxBacklog", s.maxBacklog);
        w.put("throttled", Map.of("cpu", s.throttledByCpu, "scratch", s.throttledByScratch, "uncompactedMemory",
                s.throttledByMemory, "transforms", s.throttledByTransforms));
        w.put("oversizeBuildsSkipped", s.oversize);
        w.put("rangesSkipped", s.rangesSkipped);
        w.put("maxScratchUsedMB", mb(s.maxScratchUsed));
        w.put("peakUncompactedMB", mb(sch.peakUncompactedBytes()));
        var ec = net.vulkanmod.halcyon.rt.EntityCapture.get();
        var es = ec.stats();
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("frames", es.frames);
        e.put("framesWithEntities", es.framesWithEntities);
        e.put("framesWithHand", es.framesWithHand);
        e.put("capturedDrawsPerFrame", es.frames == 0 ? 0 : round((double) es.draws / es.frames));
        e.put("verticesPerFrameAvg", es.frames == 0 ? 0 : Math.round((double) es.vertices / es.frames));
        e.put("verticesPerFrameMax", es.maxVertices);
        e.put("skippedByFormat", es.skippedFormat);
        e.put("skippedByMode", es.skippedMode);
        e.put("skippedShadowOrOutline", es.skippedShadowOutline);
        e.put("overCap", es.overCap);
        e.put("skippedDetail", es.skipped);
        e.put("captureCpuMsPerFrame", es.frames == 0 ? 0 : round(es.cpuCaptureMsSum / es.frames));
        e.put("offViewMobsPerFrame", es.frames == 0 ? 0 : round((double) es.offViewMobs / es.frames));
        e.put("offViewCpuUsPerMob", es.offViewMobs == 0 ? 0 : round(es.offViewMsSum * 1000 / es.offViewMobs));
        e.put("buildCpuMsAvg", es.frames == 0 ? 0 : round(es.cpuBuildMsSum / es.frames));
        e.put("buildCpuMsMax", round(es.cpuBuildMsMax));
        e.put("lateGpuMsAvg", es.gpuSamples == 0 ? 0 : round(es.gpuMsSum / es.gpuSamples));
        e.put("lateGpuMsMax", round(es.gpuMsMax));
        e.put("lateGpuMsEntityBuildsAvg", es.gpuSamples == 0 ? 0 : round(es.gpuEntityMsSum / es.gpuSamples));
        e.put("prevFrameCountMatches", es.prevCountMatches);
        e.put("regrowths", es.regrowths);
        e.put("refits", es.refits);
        e.put("entityMemoryMB", mb(ec.bytes()));
        if (es.handCentroidSamples > 0)
            e.put("handCentroidViewSpace", java.util.List.of(round(es.handCentroid[0] / es.handCentroidSamples),
                    round(es.handCentroid[1] / es.handCentroidSamples), round(es.handCentroid[2] / es.handCentroidSamples)));
        w.put("entities", e);
        return w;
    }

    private static double mb(long b) { return Math.round(b / 104857.6) / 10.0; }
    private static double round(double v) { return Math.round(v * 1000) / 1000.0; }
}
