package net.vulkanmod.halcyon.rt;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * One way of turning the render-size picture into the display-size picture (docs/plans/M4/upscaler.md). The pass around it
 * ({@link UpscalePass}) owns the images and the tonemap after it; an implementation only records its own work. FSR (4.5b/c)
 * is a second implementation: it loads AMD's runtime and never ships it.
 */
public interface Upscaler {
    /** What the upscaler is called in the settings. */
    String name();

    /** True when it reads depth (as projective depth at the jittered sample) and motion vectors; the pass then makes the depth image. */
    default boolean needsMotionAndDepth() { return false; }

    /** Jitter phases it wants for this render and display width; 0 = no jitter (a spatial upscaler). FSR: 8 * (display/render)^2. */
    int jitterPhases(int renderWidth, int displayWidth);

    /**
     * Records the upscale. Both images are in GENERAL layout; the colour is linear HDR and not tonemapped, the output is linear HDR.
     * Motion, depth, exposure and the reset flag arrive in the same record when an implementation needs them (4.5b).
     */
    void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in);

    void close();

    /** The inputs of one frame. Views for a shader, images for a runtime that wants them; {@code frame}: the camera, for one that wants matrices. */
    record Inputs(long colorImage, long colorView, long outImage, long outView, int renderWidth, int renderHeight,
                  int displayWidth, int displayHeight, float jitterX, float jitterY, boolean reset,
                  long depthImage, long motionImage, float cameraNear, float cameraFar, float fovY, float frameMs, long exposureImage,
                  long depthView, long motionView, Denoiser.Frame frame) {}
}
