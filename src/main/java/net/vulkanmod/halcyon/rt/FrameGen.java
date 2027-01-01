package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.vulkanmod.vulkan.Renderer;

import java.util.Map;

/**
 * Frame generation: pictures made between the real ones (docs/plans/frame-generation.md). This class is the setting and what the rest of Halcyon calls;
 * AMD's two versions are in {@link FfxFrameGen}. While it is on, the maker's presenter stands in for the swapchain ({@link SlRuntime}'s swapchain calls).
 */
public final class FrameGen {
    public enum Kind {
        OFF("Off"), FSR3("FSR 3.1"), FSR4("FSR 4 ML");
        public final String label;
        Kind(String label) { this.label = label; }
        public static Kind parse(String s) {
            for (Kind k : values()) if (k.name().equalsIgnoreCase(s) || k.label.equalsIgnoreCase(s)) return k;
            return OFF;
        }

        /** Why this choice cannot be used, or null. */
        public String problem() {
            if (this == OFF) return null;
            if (!FfxRuntime.load()) return FfxRuntime.problem();
            if (RtSupport.fsrProblem() != null) return RtSupport.fsrProblem();
            if (this == FSR4 && RtSupport.mlProblem() != null) return RtSupport.mlProblem();
            return FfxFrameGen.problem(this == FSR4);
        }
    }

    /** What the player chose. The swapchain follows at the next frame ({@link #swapchainIsWrong}). */
    public static volatile Kind kind = Kind.parse(System.getProperty("halcyon.frameGen", "off"));

    private static Kind checked = Kind.OFF;
    private static boolean usable;
    private static long secondStart, shownAtStart, realFrames, realAtStart;
    private static int realPerSecond, shownPerSecond;

    private FrameGen() {}

    /** Where the player puts the file (for the tooltip). */
    public static String hint() { return FfxRuntime.frameGenHint(); }

    /** The choice, when it can run here; asked every frame, so the answer is kept. */
    static Kind wanted() {
        Kind k = kind;
        if (k != checked) {
            String why = k.problem();
            usable = why == null;
            checked = k;
            if (!usable) System.out.println("[Halcyon] Frame generation " + k.label + " unavailable: " + why);
        }
        return usable ? k : Kind.OFF;
    }

    /** True while the frames' depth and motion are wanted. */
    static boolean on() { return wanted() != Kind.OFF && FfxFrameGen.attached(); }

    /** Before a frame: whether the swapchain is not the one the setting asks for, so it must be made again. */
    public static boolean swapchainIsWrong() { return FfxFrameGen.attachedKind() != (FfxFrameGen.failed() ? Kind.OFF : wanted()); }

    /** After the upscaler, with what it was given. */
    static void frame(org.lwjgl.vulkan.VkCommandBuffer cb, org.lwjgl.system.MemoryStack stack, Upscaler.Inputs in) {
        if (on()) FfxFrameGen.prepare(cb, stack, in, Minecraft.getInstance().screen == null && Minecraft.getInstance().getOverlay() == null);
    }

    /** The world and the hand are in the picture, the interface is not. Not inside a render pass. */
    static void withoutInterface(org.lwjgl.vulkan.VkCommandBuffer cb, org.lwjgl.system.MemoryStack stack) {
        if (on()) FfxFrameGen.keepPicture(cb, stack, Renderer.getInstance().getSwapChain());
    }

    /** Right before the finished frame is handed over. */
    public static void beforePresent() {
        if (FfxFrameGen.attached()) FfxFrameGen.beforePresent();
        realFrames++;
        long now = System.nanoTime();
        if (now - secondStart < 1_000_000_000L) return;
        double s = (now - secondStart) * 1e-9;
        long shown = FfxFrameGen.shown();
        realPerSecond = (int) Math.round((realFrames - realAtStart) / s);
        shownPerSecond = (int) Math.max(0, Math.round((shown - shownAtStart) / s));
        secondStart = now;
        realAtStart = realFrames;
        shownAtStart = shown;
    }

    /** The F3 line, or null while it is off. */
    public static String debugLine() {
        if (kind == Kind.OFF) return null;
        if (!FfxFrameGen.attached()) return "Frame generation: " + kind.label + " cannot run";
        return "Frame generation: " + kind.label + (FfxFrameGen.generating() ? ", " + realPerSecond + " real fps, " + shownPerSecond + " shown" : ", resting");
    }

    /** For the bench: counts since the last call. */
    private static long benchStart, benchShown, benchReal;
    public static Map<String, Object> report() {
        long now = System.nanoTime(), shown = FfxFrameGen.shown();
        double s = (now - benchStart) * 1e-9;
        Map<String, Object> m = Map.of("kind", FfxFrameGen.attachedKind().label, "generating", FfxFrameGen.generating(),
                "realPerSecond", Math.round((realFrames - benchReal) / s * 10) / 10.0, "shownPerSecond", Math.round((shown - benchShown) / s * 10) / 10.0, "contextMB", FfxFrameGen.memoryMB());
        benchStart = now;
        benchShown = shown;
        benchReal = realFrames;
        return m;
    }
}
