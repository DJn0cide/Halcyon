package net.vulkanmod.halcyon.rt;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * One way of turning the noisy per-lobe light of one sample per pixel into a clean picture (docs/plans/M5/denoiser.md). It runs at the render size,
 * after the shading pass and before the upscaler. {@link DenoisePass} picks the implementation; ours is {@link HalcyonDenoiser}. A vendor's denoiser
 * (AMD Ray Regeneration once it runs on Vulkan) is one more class plus one line in {@link DenoisePass.Kind}: the inputs below already hold what it asks for.
 */
public interface Denoiser {
    String name();

    /** Records the work. Every image is in GENERAL layout; writes the linear HDR picture (lobe colours multiplied back in) to {@code out}. */
    void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in);

    /** Video memory it holds. */
    long bytes();

    /** Frees everything; the device is idle or about to be destroyed. */
    void close();

    /** {@code signals}: light by lobe with ray distances and lobe colours; {@code guides}: distance, normal, material, ids, motion. */
    record Inputs(SignalTargets signals, GBuffer guides, long outImage, long outView, Frame frame) {}

    /**
     * The camera of the frame. Matrices are the game's, without jitter, for positions relative to the camera; {@code moved} = camera position minus
     * last frame's; jitter in pixels; {@code reset}: no usable history (first frame, size change, teleport).
     */
    record Frame(int width, int height, Matrix4f view, Matrix4f proj, Matrix4f viewProj, Matrix4f invViewProj, Matrix4f prevViewProj,
                 float movedX, float movedY, float movedZ, float jitterX, float jitterY, float prevJitterX, float prevJitterY,
                 boolean reset, boolean cameraInWater) {}
}
