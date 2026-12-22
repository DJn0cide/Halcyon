package net.vulkanmod.halcyon.rt;

import static org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SFLOAT;

/**
 * The shading pass's signal images (docs/plans/M4/signals.md, layout in contract.md): radiance by lobe, divided by that lobe's colour, for the
 * denoiser. Allocated only when the signal build of the shader runs (a denoiser, -PhalcyonSignals or a signal debug view), at the G-buffer's size
 * (6 x 13 MB at 1707x960).
 */
final class SignalTargets extends StorageImages {
    /** Bounced diffuse light (a: ray distance), specular (a: ray distance), direct diffuse light: sun and block light (a: sun visibility), light that is not path shaded, lobe colours. */
    static final int INDIRECT = 0, SPECULAR = 1, DIRECT = 2, EXTRA = 3, MOD_DIFFUSE = 4, MOD_SPECULAR = 5, COUNT = 6;

    SignalTargets(int width, int height) {
        super("signal", width, height, VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R16G16B16A16_SFLOAT);
    }
}
