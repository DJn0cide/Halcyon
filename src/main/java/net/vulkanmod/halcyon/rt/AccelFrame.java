package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.prof.GpuTimers;
import net.vulkanmod.render.chunk.RenderSection;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The acceleration structures' place in the frame (docs/plans/M2, 2.4). Renderer calls record() with the frame's command
 * buffer before the main render pass; the buffer/section code calls meshChanged() when a mesh changes. Off unless
 * -Dhalcyon.rt.accel=true (debug flag -PhalcyonAccel) and ray tracing is supported. A failure disables it and is
 * reported (the game keeps running).
 */
public final class AccelFrame {
    public static final boolean ENABLED = Boolean.getBoolean("halcyon.rt.accel");

    private static final boolean SLOW_LOG = Boolean.getBoolean("halcyon.rt.accelSlowLog");

    private static long gcMillis() {
        long ms = 0;
        for (var gc : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) ms += Math.max(0, gc.getCollectionTime());
        return ms;
    }

    private static AccelScheduler scheduler;
    private static SceneAccel scene;
    private static boolean failed;
    private static String error;

    private AccelFrame() {}

    public static void record(VkCommandBuffer cb, int slot) {
        if (!ENABLED || failed || !RtSupport.enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.gameRenderer == null || mc.player == null) return;
        try {
            var cam = mc.gameRenderer.getMainCamera().getPosition();
            if (scheduler == null) {
                scheduler = new AccelScheduler();
                scene = new SceneAccel();
                scene.add(scheduler);
            }
            long t0 = System.nanoTime();
            long gc0 = SLOW_LOG ? gcMillis() : 0;
            scheduler.record(cb, slot, cam.x, cam.y, cam.z);
            long t1 = System.nanoTime();
            long rebasesBefore = scene.rebases, buildsBefore = scene.tlasBuilds;
            scene.record(cb, slot, cam.x, cam.y, cam.z);
            GpuTimers.mark("accel");
            if (SLOW_LOG) {
                long t2 = System.nanoTime();
                if ((t2 - t0) * 1e-6 > 4)
                    System.out.printf("AccelFrame slow: scheduler %.2f ms, top level %.2f ms (rebased %b, rebuilt %b, instances %d, gc %d ms)%n",
                            (t1 - t0) * 1e-6, (t2 - t1) * 1e-6, scene.rebases != rebasesBefore,
                            scene.tlasBuilds != buildsBefore, scene.liveCount(), gcMillis() - gc0);
            }
        } catch (Throwable t) {
            failed = true;
            error = String.valueOf(t);
            t.printStackTrace();
        }
    }

    public static void meshChanged(RenderSection section) {
        AccelScheduler s = scheduler;
        if (s != null) s.meshChanged(section);
    }

    public static AccelScheduler scheduler() { return scheduler; }
    public static SceneAccel scene() { return scene; }
    public static boolean failed() { return failed; }
    public static String error() { return error; }

    /** Frees the structures; the device is destroyed right after. */
    public static void shutdown() {
        try {
            if (scene != null) scene.close();
            if (scheduler != null) scheduler.close();
        } catch (Throwable t) {
            t.printStackTrace();
        }
        scene = null;
        scheduler = null;
    }

    public static void resetStats() {
        if (scheduler != null) scheduler.resetStats();
        if (scene != null) scene.resetFrameStats();
    }
}
