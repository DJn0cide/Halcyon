package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

/** Bends the view through plain glass and lays its tint and what it mirrors over the picture of what is behind it (docs/plans/V2/water.md, glass_lay.comp): after the clouds and the air, before the upscaler. */
final class GlassPass {
    private static ImageStage gather, lay;
    private static boolean failed;

    private GlassPass() {}

    /** Whether the first rays may go through glass: only when this pass will lay it over the picture. */
    static boolean on(int view) { return !failed && ShadePass.wants(view) && UpscalePass.wanted(view) && DenoisePass.wanted(view); }

    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, long mirrored, long bent) {
        if (failed || mirrored == 0) return;
        try (MemoryStack stack = outer.push()) {
            if (lay == null) {
                gather = new ImageStage("glass_lay.comp", "glass, bent", 2, 1, false, 0, 1, "BENT").linear(1);
                lay = new ImageStage("glass_lay.comp", "glass", 3, 1, false, 0, 1);
            }
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "glass");
            CloudPass.barrier(cb, stack);
            gather.record(cb, slot, 0, stack, new long[]{g.view[GBuffer.PANE], colourView}, new long[]{bent}, 0, 0, g.width, g.height, null);
            CloudPass.barrier(cb, stack);
            lay.record(cb, slot, 0, stack, new long[]{g.view[GBuffer.PANE], mirrored, bent}, new long[]{colourView}, 0, 0, g.width, g.height, null);
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: glass is drawn the old way from now on", t);
        }
    }

    static void close() {
        if (lay != null) lay.close();
        if (gather != null) gather.close();
        lay = gather = null;
    }
}
