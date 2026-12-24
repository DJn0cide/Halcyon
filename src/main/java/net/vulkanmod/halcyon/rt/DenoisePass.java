package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.vulkan.VK10.vkDeviceWaitIdle;

/** Picks and runs the denoiser (docs/plans/M5/denoiser.md). Off builds and allocates nothing: the shading pass then runs without its signal targets. */
public final class DenoisePass {
    public enum Kind {
        OFF("Off"), HALCYON("Halcyon"), RAY_REGENERATION("FSR Ray Regeneration"), RAY_RECONSTRUCTION("DLSS Ray Reconstruction");
        public final String label;
        Kind(String label) { this.label = label; }

        public static Kind parse(String s) {
            for (Kind k : values()) if (k.name().equalsIgnoreCase(s) || k.label.equalsIgnoreCase(s)) return k;
            return HALCYON;
        }

        /** Why this choice cannot be used, or null. */
        public String problem() {
            if (this == RAY_RECONSTRUCTION) return SlRuntime.problem(SlRuntime.DLSS_RR);
            if (this != RAY_REGENERATION) return null;
            for (Path dir : FfxRuntime.searchDirs()) if (Files.isRegularFile(dir.resolve("amd_fidelityfx_denoiser_vk.dll")))
                return "AMD's Vulkan runtime for it is there, but this Halcyon version cannot drive it yet";
            return "AMD ships it for DirectX 12 only so far (FSR SDK 2.4)";
        }

        Denoiser create() { return this == RAY_RECONSTRUCTION ? new RayReconstruction() : new HalcyonDenoiser(); }   // RAY_REGENERATION gets its own class here
    }

    public static volatile Kind kind = Kind.parse(System.getProperty("halcyon.denoiser", "halcyon"));

    private static Denoiser denoiser;
    private static Kind denoiserKind;
    /** Our denoiser's passes, timed one by one: temporal, then the filter steps (bench report "denoisePassesMs"). */
    static final int PASSES = 5;
    static final double[] passMs = new double[PASSES];
    private static boolean failed, ran;
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private DenoisePass() {}

    /** Only the shaded view is denoised; the reference and the debug views show what they always did. */
    static boolean wanted(int view) { return view == ShadePass.SHADED && kind != Kind.OFF && !failed && !ShadePass.signalsOn(view); }

    static boolean ranLastRecord() { return ran; }
    static void newRecord() { ran = false; }
    static void addGpuMs(double ms) { gpuSamples++; gpuMsSum += ms; gpuMsMax = Math.max(gpuMsMax, ms); }
    static void resetStats() { java.util.Arrays.fill(passMs, 0); gpuSamples = 0; gpuMsSum = gpuMsMax = 0; }
    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    /** Whether the denoiser in use wrote a timestamp after each of its passes. */
    static boolean passStamps() { return !failed && denoiser instanceof HalcyonDenoiser; }
    static double[] passMsPerFrame() { return java.util.Arrays.stream(passMs).map(v -> gpuSamples == 0 ? 0 : Math.round(v / gpuSamples * 1000) / 1000.0).toArray(); }
    static long bytes() { return denoiser == null ? 0 : denoiser.bytes(); }

    static void record(VkCommandBuffer cb, int slot, MemoryStack stack, Denoiser.Inputs in) {
        ran = true;   // its two timestamps are written whatever happens
        try {
            // Ray Reconstruction is a part of DLSS: with any other upscaler (or once DLSS failed) ours does the work and the choice stays
            Kind kind = DenoisePass.kind == Kind.RAY_RECONSTRUCTION && UpscalePass.kind != UpscalePass.Kind.DLSS ? Kind.HALCYON : DenoisePass.kind;
            if (denoiser == null || denoiserKind != kind) {
                close();
                if (kind.problem() != null) {   // a choice that cannot run falls back to ours, once, with the reason on the console
                    System.out.println("[Halcyon] " + kind.label + " unavailable: " + kind.problem() + "; using " + Kind.HALCYON.label);
                    DenoisePass.kind = kind = Kind.HALCYON;
                }
                denoiser = kind.create();
                denoiserKind = kind;
            }
            denoiser.record(cb, slot, stack, in);
        } catch (Throwable t) {
            failed = true;   // the next frame shades without signals: noisy, but a picture
            t.printStackTrace();
        }
    }

    /** What Ray Reconstruction reads this frame, or null when another denoiser did the work. */
    static StorageImages reconstructionGuides() { return ran && !failed && denoiser instanceof RayReconstruction r ? r.guides : null; }

    /** Frees the denoiser in use (switched, turned off or shut down). */
    static void close() {
        if (denoiser == null) return;
        vkDeviceWaitIdle(Vulkan.getVkDevice());
        denoiser.close();
        denoiser = null;
    }
}
