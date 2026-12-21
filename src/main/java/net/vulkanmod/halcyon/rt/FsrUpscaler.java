package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;

import org.lwjgl.PointerBuffer;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * FSR through AMD's runtime ({@link FfxRuntime}), as an {@link Upscaler}. One context per (render size, display size); a size change
 * destroys and creates it (rare). The struct layouts are those of the SDK 2.4 headers on x64 (natural alignment): see the offsets.
 * {@code ml} picks the FSR 4.x ML provider instead of FSR 3.1 (4.5c); the provider is chosen by name from the runtime's own version list.
 */
final class FsrUpscaler implements Upscaler {
    // FFX enums (ffx_api_types.h)
    private static final int FMT_RGBA16F = 4, FMT_RG16F = 18, FMT_R32F = 28, TYPE_TEXTURE2D = 2, USAGE_UAV = 2;
    private static final int STATE_GENERIC_READ = (1 << 4) | (1 << 2), STATE_UAV = 1 << 1;
    // create flags (ffx_upscale.h): HDR input; motion vectors at render size; depth [0,1] not inverted, finite far; auto exposure until 4.6
    /**
     * Exposure. FSR 3.1 uses the runtime's auto exposure. The 4.1 ML upscaler accumulates in a tone-compressed domain and, with auto exposure (about 4 here),
     * crushed shadows of our noisy 1 spp frames by 20 to 60 percent against the converged reference; a small fixed exposure keeps it near linear, within 10 percent
     * (sweep in docs/plans/M4/upscaler.md). So ML gets a fixed ML_EXPOSURE until 4.6 brings a real exposure to feed both. Dev override:
     * -Dhalcyon.fsr.exposure=auto or a number (applies to both providers).
     */
    static final float ML_EXPOSURE = 0.012f;
    private static final String EXPOSURE_PROP = System.getProperty("halcyon.fsr.exposure");
    private final float fixedExposure;   // NaN: the runtime's auto exposure
    private int flags() { return (1 << 0) | (Float.isNaN(fixedExposure) ? 1 << 5 : 0) | (Boolean.getBoolean("halcyon.fsr.check") ? 1 << 7 : 0); }
    private long expImg, expAlloc, expView;
    private boolean expInit;

    private void exposureImage(VkCommandBuffer cb, MemoryStack stack) {
        VkDevice dev = Vulkan.getVkDevice();
        if (expImg == 0) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R32_SFLOAT)
                    .extent(e -> e.width(1).height(1).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, ai, p, pa, null), "create exposure image");
            expImg = p.get(0);
            expAlloc = pa.get(0);
        }
        var ranges = VkImageSubresourceRange.calloc(1, stack);
        ranges.get(0).aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        var b = VkImageMemoryBarrier.calloc(1, stack);
        b.get(0).sType$Default().srcAccessMask(VK_ACCESS_SHADER_READ_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                .oldLayout(expInit ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(expImg).subresourceRange(ranges.get(0));
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, null, b);
        vkCmdClearColorImage(cb, expImg, VK_IMAGE_LAYOUT_GENERAL, VkClearColorValue.calloc(stack).float32(0, fixedExposure), ranges);
        b.get(0).srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT).oldLayout(VK_IMAGE_LAYOUT_GENERAL);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
        expInit = true;
    }

    /**
     * Sign switches (dev: -Dhalcyon.fsr.mvSign, -Dhalcyon.fsr.jitterSign). jitterOffset is, in the SDK sample, the pixel shift of the picture CONTENT
     * (the sample adds it to the projection), while our jitter moves the SAMPLE point, which shifts the content the other way: pass -jitter.
     * Motion: previous - current in uv units times the render size, as the docs say: +1. Both measured in 4.5b (docs/plans/M4/upscaler.md).
     */
    private static final float MV_SIGN = Float.parseFloat(System.getProperty("halcyon.fsr.mvSign", "1")), JITTER_SIGN = Float.parseFloat(System.getProperty("halcyon.fsr.jitterSign", "-1"));

    private final boolean ml;
    private long ctxSlot;
    private boolean haveCtx;
    private int cRw, cRh, cDw, cDh;
    private static boolean listed;

    FsrUpscaler(boolean ml) {
        this.ml = ml;
        fixedExposure = EXPOSURE_PROP != null ? ("auto".equals(EXPOSURE_PROP) ? Float.NaN : Float.parseFloat(EXPOSURE_PROP)) : ml ? ML_EXPOSURE : Float.NaN;
    }

    @Override public String name() { return ml ? "FSR 4.1" : "FSR 3.1"; }
    @Override public boolean needsMotionAndDepth() { return true; }

    /** FSR's rule (the runtime has a query for it too): 8 x (display / render)^2 phases. */
    @Override public int jitterPhases(int renderWidth, int displayWidth) {
        double r = (double) displayWidth / Math.max(1, renderWidth);
        return Math.max(8, (int) Math.ceil(8.0 * r * r));
    }

    /** The provider ids and names the runtime offers for the upscaler; logged once. Returns the id to override with, or -1 for the default. */
    private long pickProvider(MemoryStack stack, long deviceContext) {
        ByteBuffer count = stack.calloc(8);
        ByteBuffer q = stack.calloc(56);
        q.putLong(0, FfxRuntime.T_QUERY_GET_VERSIONS).putLong(16, FfxRuntime.T_CREATE_UPSCALE).putLong(24, deviceContext)
                .putLong(32, MemoryUtil.memAddress(count));
        int rc = FfxRuntime.query(0L, MemoryUtil.memAddress(q));
        int n = (int) count.getLong(0);
        if (rc != 0 || n <= 0) return -1;
        ByteBuffer ids = stack.calloc(8 * n), names = stack.calloc(8 * n);
        count.putLong(0, n);
        q.putLong(40, MemoryUtil.memAddress(ids)).putLong(48, MemoryUtil.memAddress(names));
        if (FfxRuntime.query(0L, MemoryUtil.memAddress(q)) != 0) return -1;
        long pick = -1;
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < n; i++) {
            String nm = MemoryUtil.memASCII(names.getLong(8 * i));
            log.append(i == 0 ? "" : ", ").append(nm).append(" (0x").append(Long.toHexString(ids.getLong(8 * i))).append(')');
            boolean is4 = nm.contains("4.");
            if (pick == -1 && is4 == ml) pick = ids.getLong(8 * i);
        }
        if (!listed) { listed = true; System.out.println("[Halcyon] FSR providers: " + log + (pick == -1 ? " (none matches, using the default)" : "")); }
        return pick;
    }

    private static final String[] probed = new String[2];   // [ml ? 1 : 0] -> null untested, "" works, else the reason
    private static final boolean[] probeDone = new boolean[2];

    /** Whether this runtime and card can make a context for the provider: creates and destroys a small one, once. Null = works, else why not. */
    static synchronized String probe(boolean ml) {
        int i = ml ? 1 : 0;
        if (probeDone[i]) return probed[i];
        probeDone[i] = true;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FsrUpscaler f = new FsrUpscaler(ml);
            f.createContext(stack, 128, 128, 192, 192);
            f.destroyContext();
            probed[i] = null;
        } catch (Throwable t) {
            probed[i] = t.getMessage();
        }
        return probed[i];
    }

    private void createContext(MemoryStack stack, int rw, int rh, int dw, int dh) {
        destroyContext();
        VkDevice dev = Vulkan.getVkDevice();
        long procAddr = org.lwjgl.vulkan.VK.getFunctionProvider().getFunctionAddress("vkGetDeviceProcAddr");   // exported by the Vulkan loader library
        if (procAddr == 0) throw new IllegalStateException("vkGetDeviceProcAddr not found");
        ByteBuffer up = stack.calloc(48), be = stack.calloc(40), ver = stack.calloc(24), ov = stack.calloc(24);
        be.putLong(0, FfxRuntime.T_CREATE_BACKEND_VK).putLong(16, dev.address()).putLong(24, DeviceManager.physicalDevice.address()).putLong(32, procAddr);
        long pick = pickProvider(stack, MemoryUtil.memAddress(be) + 16);   // the VkDeviceContext inside the backend descriptor
        if (pick == -1 && ml) throw new IllegalStateException("the runtime has no FSR 4 provider");
        ver.putLong(0, FfxRuntime.T_CREATE_UPSCALE_VERSION).putInt(16, FfxRuntime.UPSCALER_VERSION);
        if (pick != -1) {
            ov.putLong(0, FfxRuntime.T_OVERRIDE_VERSION).putLong(16, pick);
            ver.putLong(8, MemoryUtil.memAddress(ov));
        }
        be.putLong(8, MemoryUtil.memAddress(ver));
        // ffxCreateContextDescUpscale: header 16, flags u32 @16, FfxApiDimensions2D is 4-byte aligned so maxRenderSize @20 and maxUpscaleSize @28, fpMessage @40
        up.putLong(0, FfxRuntime.T_CREATE_UPSCALE).putLong(8, MemoryUtil.memAddress(be)).putInt(16, flags())
                .putInt(20, rw).putInt(24, rh).putInt(28, dw).putInt(32, dh);
        ctxSlot = MemoryUtil.nmemCalloc(1, 8);
        int rc = FfxRuntime.createContext(ctxSlot, MemoryUtil.memAddress(up));
        if (rc != 0) {
            MemoryUtil.nmemFree(ctxSlot);
            ctxSlot = 0;
            throw new IllegalStateException(name() + ": ffxCreateContext returned " + rc);
        }
        haveCtx = true;
        cRw = rw; cRh = rh; cDw = dw; cDh = dh;
    }

    private void destroyContext() {
        if (!haveCtx) return;
        org.lwjgl.vulkan.VK10.vkDeviceWaitIdle(Vulkan.getVkDevice());
        FfxRuntime.destroyContext(ctxSlot);
        MemoryUtil.nmemFree(ctxSlot);
        haveCtx = false;
        ctxSlot = 0;
    }

    private static void resource(ByteBuffer b, int off, long image, int format, int w, int h, int state) {
        b.putLong(off, image);
        b.putInt(off + 8, TYPE_TEXTURE2D).putInt(off + 12, format).putInt(off + 16, w).putInt(off + 20, h).putInt(off + 24, 1)
                .putInt(off + 28, 1).putInt(off + 32, 0).putInt(off + 36, USAGE_UAV);
        b.putInt(off + 40, state);
    }

    @Override public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {
        if (!haveCtx || cRw != in.renderWidth() || cRh != in.renderHeight() || cDw != in.displayWidth() || cDh != in.displayHeight())
            createContext(stack, in.renderWidth(), in.renderHeight(), in.displayWidth(), in.displayHeight());
        ByteBuffer d = stack.calloc(432);   // ffxDispatchDescUpscale
        d.putLong(0, FfxRuntime.T_DISPATCH_UPSCALE).putLong(16, cb.address());
        resource(d, 24, in.colorImage(), FMT_RGBA16F, in.renderWidth(), in.renderHeight(), STATE_GENERIC_READ);      // color
        resource(d, 72, in.depthImage(), FMT_R32F, in.renderWidth(), in.renderHeight(), STATE_GENERIC_READ);         // depth
        resource(d, 120, in.motionImage(), FMT_RG16F, in.renderWidth(), in.renderHeight(), STATE_GENERIC_READ);      // motionVectors
        if (!Float.isNaN(fixedExposure)) {
            exposureImage(cb, stack);
            resource(d, 168, expImg, FMT_R32F, 1, 1, STATE_GENERIC_READ);                                            // exposure (dev experiment)
        }
        // reactive (216), transparencyAndComposition (264): left empty
        resource(d, 312, in.outImage(), FMT_RGBA16F, in.displayWidth(), in.displayHeight(), STATE_UAV);              // output
        d.putFloat(360, in.jitterX() * JITTER_SIGN).putFloat(364, in.jitterY() * JITTER_SIGN);                                                   // jitterOffset: content shift in pixels = minus our sample shift
        d.putFloat(368, in.renderWidth() * MV_SIGN).putFloat(372, in.renderHeight() * MV_SIGN);                                          // motionVectorScale: uv units -> render pixels
        d.putInt(376, in.renderWidth()).putInt(380, in.renderHeight()).putInt(384, in.displayWidth()).putInt(388, in.displayHeight());
        d.put(392, (byte) 0).putFloat(396, 0f);                                                                      // no extra sharpening
        d.putFloat(400, in.frameMs()).putFloat(404, 1f).put(408, (byte) (in.reset() ? 1 : 0));                       // frameTimeDelta (ms), preExposure, reset
        d.putFloat(412, in.cameraNear()).putFloat(416, in.cameraFar()).putFloat(420, in.fovY()).putFloat(424, 1f);   // blocks stand in for metres
        d.putInt(428, 0);
        int rc = FfxRuntime.dispatch(ctxSlot, MemoryUtil.memAddress(d));
        if (rc != 0) throw new IllegalStateException(name() + ": ffxDispatch returned " + rc);
    }

    @Override public void close() {
        destroyContext();
        if (expImg != 0) {   // shutdown: the 1x1 exposure texture (the device refuses to be destroyed with it alive)
            Vma.vmaDestroyImage(Vulkan.getAllocator(), expImg, expAlloc);
            expImg = expAlloc = 0;
            expInit = false;
        }
    }
}
