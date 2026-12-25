package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.prof.GpuTimers;
import net.vulkanmod.halcyon.prof.Prof;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkQueryPoolCreateInfo;

import java.nio.LongBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * The acceleration structures' place in the frame (docs/plans/M2, 2.4 and 2.5). Off unless -Dhalcyon.rt.accel=true
 * (debug flag -PhalcyonAccel) and ray tracing is supported. A failure disables it and is reported (the game keeps
 * running).
 *
 * <p>Two hooks in Renderer: record() before the main render pass builds the chunk structures (AccelScheduler); recordLate()
 * after the pass, still outside any render pass, builds the entity structures from what the frame drew (EntityCapture)
 * and then the top level, so entities are exact for this frame. The buffer/section code calls meshChanged() when a mesh
 * changes. The late work is timed on the GPU with its own timestamp pair per frame slot.
 */
public final class AccelFrame {
    /** Ray tracing runs: the card can, and nobody passed -Dhalcyon.rt.accel=false. Read for the first time after the device was made (RtSupport.check). */
    public static final boolean ENABLED = RtSupport.wanted() && RtSupport.enabled();
    private static final boolean SLOW_LOG = Boolean.getBoolean("halcyon.rt.accelSlowLog");
    private static final boolean ENTITIES = ENABLED && !Boolean.getBoolean("halcyon.rt.noEntities");

    private static AccelScheduler scheduler;
    private static SceneAccel scene;
    private static boolean failed;
    private static String error;
    private static long[] stampPools;
    private static boolean[] stampUsed, primaryStamped, shadeStamped, skyStamped, upscaleStamped, denoiseStamped, farStamped, cloudTables, cloudMarch, fogStamped;
    private static double timestampPeriod;

    /** Per slot: 0..2 entity and top level builds, 3..4 the whole primary pass record, 5..10 shade, sky, post, 11 primary rays done, 12..13 denoiser, 14.. after each of its passes but the last, then two around the far land. */
    static final int FAR = 14 + DenoisePass.PASSES - 1;
    /** Clouds: maps and light, their end; march, laying over, its end. */
    static final int CLOUD = FAR + 4;
    /** Fog: before the near grid is added up, after it is laid. */
    static final int FOG = CLOUD + 5;
    private static final int QUERIES = FOG + 2;

    private AccelFrame() {}

    private static long gcMillis() {
        long ms = 0;
        for (var gc : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) ms += Math.max(0, gc.getCollectionTime());
        return ms;
    }

    private static boolean ready() {
        if (!ENABLED || failed || !RtSupport.enabled()) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.gameRenderer != null && mc.player != null;
    }

    /** Before the main render pass: chunk structures, and a fresh capture for entities. */
    public static void record(VkCommandBuffer cb, int slot) {
        if (!ready()) return;
        try {
            var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (scheduler == null) {
                scheduler = new AccelScheduler();
                scene = new SceneAccel();
                scene.add(scheduler);
                if (ENTITIES) scene.add(EntityCapture.get());
            }
            long t0 = System.nanoTime();
            long gc0 = SLOW_LOG ? gcMillis() : 0;
            if (ENTITIES) EntityCapture.get().beginFrame();
            SwayClock.frame(Minecraft.getInstance().level, cam.x, cam.y, cam.z, Minecraft.getInstance().isPaused() || PrimaryPass.debugView == 13);
            long s0 = System.nanoTime();
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "structures of chunks");
            scheduler.record(cb, slot, cam.x, cam.y, cam.z);
            GpuTimers.mark("accel");
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "the game's own picture");
            Prof.add("cpu.scheduler", (System.nanoTime() - s0) * 1e-6);
            if (SLOW_LOG && (System.nanoTime() - t0) * 1e-6 > 4)
                System.out.printf("AccelFrame slow: scheduler %.2f ms (gc %d ms)%n", (System.nanoTime() - t0) * 1e-6,
                        gcMillis() - gc0);
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** After the main render pass: entity structures, then the top level. */
    public static void recordLate(VkCommandBuffer cb, int slot) {
        if (!ready() || scheduler == null) return;
        try {
            var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            long t0 = System.nanoTime();
            long gc0 = SLOW_LOG ? gcMillis() : 0;
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "structures of mobs");
            stampBegin(cb, slot);
            if (ENTITIES) EntityCapture.get().recordLate(cb, slot);
            vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, stampPools[slot], 1);
            long t1 = System.nanoTime();
            long rebases = scene.rebases;
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "structure of the scene");
            scene.record(cb, slot, cam.x, cam.y, cam.z);
            stampEnd(cb, slot);
            vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, stampPools[slot], 3);
            long t2 = System.nanoTime();
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "first rays");
            PrimaryPass.record(cb, slot, scene);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "after the ray tracing");
            long t3 = System.nanoTime();
            Prof.add("cpu.entities", (t1 - t0) * 1e-6);
            Prof.add("cpu.tlas", (t2 - t1) * 1e-6);
            Prof.add("cpu.passes", (t3 - t2) * 1e-6);
            vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, stampPools[slot], 4);   // the primary pass, its own span
            primaryStamped[slot] = PrimaryPass.dispatchedLastRecord();
            shadeStamped[slot] = ShadePass.dispatchedLastRecord();
            skyStamped[slot] = SkyPass.dispatchedLastRecord();
            upscaleStamped[slot] = UpscalePass.ranLastRecord();
            denoiseStamped[slot] = DenoisePass.ranLastRecord();
            if (!denoiseStamped[slot]) {
                stamp(cb, slot, 12);
                stamp(cb, slot, 13);
            }
            if (!denoiseStamped[slot] || !DenoisePass.passStamps()) for (int i = 14; i < FAR; i++) stamp(cb, slot, i);
            farStamped[slot] = FarPass.ranLastRecord();
            if (!farStamped[slot]) {
                stamp(cb, slot, FAR);
                stamp(cb, slot, FAR + 1);
                if (!FarPass.inShading()) { stamp(cb, slot, FAR + 2); stamp(cb, slot, FAR + 3); }
            }
            cloudTables[slot] = CloudPass.tablesRan();
            cloudMarch[slot] = CloudPass.marchRan();
            fogStamped[slot] = NearAir.ranLastRecord();
            if (!fogStamped[slot]) { stamp(cb, slot, FOG); stamp(cb, slot, FOG + 1); }
            if (!cloudTables[slot]) { stamp(cb, slot, CLOUD); stamp(cb, slot, CLOUD + 1); }
            if (!cloudMarch[slot]) for (int i = 2; i < 5; i++) stamp(cb, slot, CLOUD + i);
            if (!primaryStamped[slot]) stamp(cb, slot, 11);
            if (!upscaleStamped[slot]) {
                stamp(cb, slot, 9);
                stamp(cb, slot, 10);
            }
            if (!skyStamped[slot]) {
                stamp(cb, slot, 7);
                stamp(cb, slot, 8);
            }
            if (!shadeStamped[slot]) {   // every query of the pool must be written for the read-back; an empty span when not shading
                stamp(cb, slot, 5);
                stamp(cb, slot, 6);
            }
            if (SLOW_LOG && (System.nanoTime() - t0) * 1e-6 > 4)
                System.out.printf("AccelFrame slow: late entities %.2f ms, top level %.2f ms (rebased %b, instances %d, gc %d ms)%n",
                        (t1 - t0) * 1e-6, (System.nanoTime() - t1) * 1e-6, scene.rebases != rebases, scene.liveCount(),
                        gcMillis() - gc0);
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        SwayClock.stop();
        error = String.valueOf(t);
        t.printStackTrace();
    }

    // ---- GPU time of the late work: two timestamps per frame slot, read when the slot comes round again
    private static void stampBegin(VkCommandBuffer cb, int slot) {
        if (stampPools == null) {
            int frames = Math.max(1, Renderer.getFramesNum());
            stampPools = new long[frames];
            stampUsed = new boolean[frames];
            primaryStamped = new boolean[frames];
            shadeStamped = new boolean[frames];
            skyStamped = new boolean[frames];
            upscaleStamped = new boolean[frames];
            denoiseStamped = new boolean[frames];
            farStamped = new boolean[frames];
            cloudTables = new boolean[frames];
            cloudMarch = new boolean[frames];
            fogStamped = new boolean[frames];
            try (MemoryStack stack = MemoryStack.stackPush()) {
                LongBuffer p = stack.mallocLong(1);
                for (int s = 0; s < frames; s++) {
                    AccelUtil.check(vkCreateQueryPool(Vulkan.getVkDevice(), VkQueryPoolCreateInfo.calloc(stack).sType$Default()
                            .queryType(VK_QUERY_TYPE_TIMESTAMP).queryCount(QUERIES), null, p), "accel timestamps");
                    stampPools[s] = p.get(0);
                }
                var props = VkPhysicalDeviceProperties.calloc(stack);
                vkGetPhysicalDeviceProperties(DeviceManager.physicalDevice, props);
                timestampPeriod = props.limits().timestampPeriod();
            }
        }
        if (stampUsed[slot]) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                LongBuffer r = stack.mallocLong(QUERIES);
                if (vkGetQueryPoolResults(Vulkan.getVkDevice(), stampPools[slot], 0, QUERIES, r, 8, VK_QUERY_RESULT_64_BIT) == VK_SUCCESS) {
                    if (primaryStamped[slot]) PrimaryPass.addGpuMs((r.get(4) - r.get(3)) * timestampPeriod * 1e-6);
                    if (shadeStamped[slot]) ShadePass.addGpuMs((r.get(6) - r.get(5)) * timestampPeriod * 1e-6);
                    if (skyStamped[slot]) SkyPass.addGpuMs((r.get(8) - r.get(7)) * timestampPeriod * 1e-6);
                    if (upscaleStamped[slot]) UpscalePass.addGpuMs((r.get(10) - r.get(9)) * timestampPeriod * 1e-6);
                    double ms = (r.get(2) - r.get(0)) * timestampPeriod * 1e-6;
                    double tick = timestampPeriod * 1e-6;
                    Prof.add("gpu.entityAs", (r.get(1) - r.get(0)) * tick);
                    Prof.add("gpu.tlas", (r.get(2) - r.get(1)) * tick);
                    if (primaryStamped[slot]) Prof.add("gpu.primary", (r.get(11) - r.get(3)) * tick);
                    if (skyStamped[slot]) Prof.add("gpu.sky", (r.get(8) - r.get(7)) * tick);
                    if (shadeStamped[slot]) Prof.add("gpu.shade", (r.get(6) - r.get(5)) * tick);
                    if (denoiseStamped[slot]) {
                        DenoisePass.addGpuMs((r.get(13) - r.get(12)) * tick);
                        for (int i = 0; i < DenoisePass.PASSES; i++)
                            DenoisePass.passMs[i] += ((i == DenoisePass.PASSES - 1 ? r.get(13) : r.get(14 + i)) - (i == 0 ? r.get(12) : r.get(13 + i))) * tick;
                        Prof.add("gpu.denoise", (r.get(13) - r.get(12)) * tick);
                    }
                    if (farStamped[slot]) {
                        FarPass.addGpuMs((r.get(FAR + 1) - r.get(FAR)) * tick);
                        FarPass.addTableMs((r.get(FAR + 3) - r.get(FAR + 2)) * tick);
                        Prof.add("gpu.farTables", (r.get(FAR + 3) - r.get(FAR + 2)) * tick);
                        Prof.add("gpu.far", (r.get(FAR + 1) - r.get(FAR)) * tick);
                    }
                    if (fogStamped[slot]) NearAir.addGpuMs((r.get(FOG + 1) - r.get(FOG)) * tick);
                    if (cloudTables[slot]) CloudPass.addTableMs((r.get(CLOUD + 1) - r.get(CLOUD)) * tick);
                    if (cloudMarch[slot]) CloudPass.addMarchMs((r.get(CLOUD + 3) - r.get(CLOUD + 2)) * tick, (r.get(CLOUD + 4) - r.get(CLOUD + 3)) * tick);
                    if (upscaleStamped[slot]) Prof.add("gpu.post", (r.get(10) - r.get(9)) * tick);
                    var st0 = EntityCapture.get().stats();
                    st0.gpuEntityMsSum += (r.get(1) - r.get(0)) * timestampPeriod * 1e-6;
                    var st = EntityCapture.get().stats();
                    st.gpuSamples++;
                    st.gpuMsSum += ms;
                    st.gpuMsMax = Math.max(st.gpuMsMax, ms);
                }
            }
        }
        vkCmdResetQueryPool(cb, stampPools[slot], 0, QUERIES);
        vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, stampPools[slot], 0);
    }

    /** A timestamp of the frame's pool (5 and 6 bracket the shading pass, 7 and 8 the sky tables); no-op before the pool exists. */
    static void stamp(VkCommandBuffer cb, int slot, int index) {
        if (stampPools != null) vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, stampPools[slot], index);
    }

    private static void stampEnd(VkCommandBuffer cb, int slot) {
        vkCmdWriteTimestamp(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, stampPools[slot], 2);
        stampUsed[slot] = true;
    }

    public static void meshChanged(RenderSection section) {
        AccelScheduler s = scheduler;
        if (s != null) s.meshChanged(section);
    }

    /** The game discards every section at once (SectionGrid.freeAllBuffers): their structures go with them. */
    public static void sectionsDiscarded() {
        AccelScheduler s = scheduler;
        if (s != null) s.discardAll();
    }

    /** A freed vertex segment that a structure still reads must not be handed out yet (MemoryManager.freeSegments). */
    public static boolean needsVertices(int area, long byteOffset) {
        AccelScheduler s = scheduler;
        return s != null && !failed && s.needsVertices(area, byteOffset);
    }

    public static AccelScheduler scheduler() { return scheduler; }
    public static SceneAccel scene() { return scene; }
    public static boolean failed() { return failed; }
    public static String error() { return error; }

    /** Frees the structures; the device is destroyed right after. */
    public static void shutdown() {
        try {
            UpscalePass.shutdown();
            PrimaryPass.shutdown();
            FinalImage.shutdown();
            if (scene != null) scene.close();
            if (scheduler != null) scheduler.close();
            if (ENTITIES) EntityCapture.get().close();
            if (stampPools != null) for (long p : stampPools) vkDestroyQueryPool(Vulkan.getVkDevice(), p, null);
        } catch (Throwable t) {
            t.printStackTrace();
        }
        scene = null;
        scheduler = null;
        stampPools = null;
    }

    public static void resetStats() {
        if (scheduler != null) scheduler.resetStats();
        if (scene != null) scene.resetFrameStats();
        if (ENTITIES) EntityCapture.get().resetStats();
        PrimaryPass.resetStats();
    }
}
