package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

/** The light water itself sends to the eye (docs/plans/V2/water.md, water_glow.comp): over the denoised picture, before far land lays its haze on it. */
final class WaterPass {
    private static ImageStage glow;
    private static boolean failed;

    private WaterPass() {}

    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, SignalTargets signals) {
        if (failed || signals == null || !FarPass.ready()) return;
        try (MemoryStack stack = outer.push()) {
            if (glow == null) glow = new ImageStage("water_glow.comp", "water glow", 14, 1, true, 24, 1).linear(4, 5, 6, 7, 8, 9).repeating(10);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "water");
            CloudPass.barrier(cb, stack);
            long rays = NearAir.raysView(), plain = FarPass.airView(), sun = ShadePass.sunView();
            glow.record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.IDS], g.view[GBuffer.NORMAL], signals.view[SignalTargets.DIRECT], SkyPass.transView(), plain,
                            rays != 0 ? rays : plain, rays != 0 ? NearAir.openView() : plain, FarPass.weatherView(0), FarPass.weatherView(1), FarPass.cloudLight(), g.view[GBuffer.SHADE_NORMAL],
                            sun != 0 ? sun : signals.view[SignalTargets.DIRECT], WavePass.on() ? WavePass.hitsView() : signals.view[SignalTargets.DIRECT]},
                    new long[]{colourView}, SkyPass.ubo(slot), 64, g.width, g.height,
                    stack.calloc(24).putLong(0, FarPass.paramsAddress(slot)).putInt(8, ShadePass.cameraInWater() ? 1 : 0).putInt(12, rays != 0 ? 1 : 0).putInt(16, sun != 0 ? 1 : 0).putInt(20, WavePass.on() ? 1 : 0));
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: water sends no light from now on", t);
        }
    }

    static void close() {
        if (glow != null) glow.close();
        glow = null;
    }
}
