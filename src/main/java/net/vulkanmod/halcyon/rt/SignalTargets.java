package net.vulkanmod.halcyon.rt;

import static org.lwjgl.vulkan.VK10.*;

/**
 * The shading pass's signal images (docs/plans/M4/signals.md, layout in contract.md): radiance by lobe, divided by that lobe's colour, for the
 * denoiser, 32 bits a colour (packlight.glsl). Allocated only when the signal build of the shader runs (a denoiser, -PhalcyonSignals or a signal debug
 * view), at the G-buffer's size (28 bytes a pixel, 46 MB at 1707x960).
 */
final class SignalTargets extends StorageImages {
    /** Bounced and specular light; direct light and the distances of the two rays; light that is not path shaded; the two lobe colours. */
    static final int LIGHT = 0, DIRECT = 1, EXTRA = 2, COLOURS = 3, COUNT = 4;

    SignalTargets(int width, int height) {
        super("signal", width, height, VK_FORMAT_R32G32_UINT, VK_FORMAT_R32G32_UINT, VK_FORMAT_R32_UINT, VK_FORMAT_R32G32_UINT);
    }
}
