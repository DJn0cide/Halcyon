package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * Upscaling and the picture's last steps (docs/plans/M4/upscaler.md, 4.5a). With an upscaler chosen, the primary and shading
 * passes run at the render size (display size / the quality's factor); the shading pass writes linear HDR colour into
 * {@link #sceneColorView()}, the {@link Upscaler} turns it into a display-size image, the tonemap pass turns that into the
 * 8 bit picture and PrimaryPass blits it to the swapchain. Off (the default) changes nothing. Only the shaded view is upscaled:
 * the other debug views are blitted to the display size as they are.
 *
 * <p>Settings: the {@link #kind} and {@link #quality} fields are what the Upscaling page of the Halcyon settings sets;
 * -PhalcyonUpscaler=bilinear and -PhalcyonQuality=balanced are the dev defaults.
 */
public final class UpscalePass {
    /** The upscalers built in. FSR comes in 4.5b and 4.5c, through AMD's runtime supplied by the player. */
    public enum Kind {
        OFF("Off"), BILINEAR("Bilinear");
        public final String label;
        Kind(String label) { this.label = label; }
        public static Kind parse(String s) {
            for (Kind k : values()) if (k.name().equalsIgnoreCase(s) || k.label.equalsIgnoreCase(s)) return k;
            return OFF;
        }
    }

    public static volatile Kind kind = Kind.parse(System.getProperty("halcyon.upscaler", "off"));
    public static volatile UpscaleQuality quality = UpscaleQuality.parse(System.getProperty("halcyon.quality", "quality"));

    private static Upscaler upscaler;
    private static Kind upscalerKind;
    private static ComputeStage tonemap;
    private static boolean failed, ran, imagesReady;
    private static int rw, rh, dw, dh;
    private static final long[] colorImg = new long[3], colorAlloc = new long[3], colorView = new long[3];   // 0 scene (render size), 1 upscaled HDR, 2 picture (8 bit)
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private UpscalePass() {}

    public static boolean active() { return kind != Kind.OFF && !failed; }

    /** One axis of the size the passes render at for this display size. */
    public static int renderSize(int display, boolean width) { return active() ? quality.size(display) : display; }

    /** The shaded view is the only one that is upscaled (the others are blitted to the display size as they are). */
    public static boolean wanted(int view) { return active() && view == 12; }

    /** The jitter phases the upscaler in use asks for at this display size; 0 when none is needed. */
    public static int jitterPhases(int displayWidth) {
        if (!active()) return 0;
        return current().jitterPhases(renderSize(displayWidth, true), displayWidth);
    }

    static boolean ranLastRecord() { return ran; }
    static void newRecord() { ran = false; }
    static long sceneColorView() { return colorView[0]; }
    static long pictureImage() { return colorImg[2]; }

    static void addGpuMs(double ms) { gpuSamples++; gpuMsSum += ms; gpuMsMax = Math.max(gpuMsMax, ms); }
    static void resetStats() { gpuSamples = 0; gpuMsSum = gpuMsMax = 0; }
    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }

    private static Upscaler current() {
        if (upscaler == null || upscalerKind != kind) {
            if (upscaler != null) upscaler.close();
            upscaler = new Bilinear();
            upscalerKind = kind;
        }
        return upscaler;
    }

    /** Makes the images for this render and display size (before the shading pass writes into them). False when the pass failed. */
    static boolean ensure(int renderW, int renderH, int displayW, int displayH) {
        if (failed) return false;
        try {
            if (imagesReady && renderW == rw && renderH == rh && displayW == dw && displayH == dh) return true;
            free();
            if (tonemap == null) tonemap = new ComputeStage("tonemap.comp", "tonemap");
            rw = renderW; rh = renderH; dw = displayW; dh = displayH;
            create(0, rw, rh, VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            create(1, dw, dh, VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            create(2, dw, dh, VK_FORMAT_R8G8B8A8_UNORM, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
            imagesReady = true;
            needsInit = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
            return false;
        }
    }

    private static boolean needsInit;

    private static void create(int i, int w, int h, int format, int usage) {
        VkDevice dev = Vulkan.getVkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(format)
                    .extent(e -> e.width(w).height(h).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(usage).sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, ai, p, pa, null), "create upscale image " + i);
            colorImg[i] = p.get(0);
            colorAlloc[i] = pa.get(0);
            var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(colorImg[i]).viewType(VK_IMAGE_VIEW_TYPE_2D).format(format);
            vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(dev, vi, null, p), "upscale view " + i);
            colorView[i] = p.get(0);
        }
    }

    private static void free() {
        if (!imagesReady) return;
        VkDevice dev = Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);   // a size change is rare; the old images may still be in flight
        for (int i = 0; i < 3; i++) {
            vkDestroyImageView(dev, colorView[i], null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), colorImg[i], colorAlloc[i]);
            colorView[i] = colorImg[i] = colorAlloc[i] = 0;
        }
        imagesReady = false;
    }

    /** Moves the images to GENERAL, once per (re)creation; PrimaryPass calls it before the shading pass. */
    static void recordInit(VkCommandBuffer cb, MemoryStack stack) {
        if (!needsInit) return;
        var b = VkImageMemoryBarrier.calloc(3, stack);
        for (int i = 0; i < 3; i++) {
            b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT)
                    .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(colorImg[i])
                    .subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        }
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
        needsInit = false;
    }

    /** The upscale and the tonemap, after the shading pass. The picture is then {@link #pictureImage()}. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack stack, float jitterX, float jitterY, boolean reset) {
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        current().record(cb, slot, stack, new Upscaler.Inputs(colorImg[0], colorView[0], colorImg[1], colorView[1], rw, rh, dw, dh,
                jitterX, jitterY, reset));
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        tonemap.record(cb, slot, stack, colorView[1], colorView[2], dw, dh);
        ran = true;
    }

    static void shutdown() {
        if (upscaler != null) upscaler.close();
        upscaler = null;
        free();
        if (tonemap != null) tonemap.close();
        tonemap = null;
    }

    /** The built-in spatial upscaler: one bilinear fetch per output pixel. No jitter, no history; the floor the others must beat. */
    private static final class Bilinear implements Upscaler {
        private final ComputeStage stage = new ComputeStage("upscale_bilinear.comp", "bilinear upscale");

        @Override public String name() { return "Bilinear"; }
        @Override public int jitterPhases(int renderWidth, int displayWidth) { return 0; }

        @Override public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {
            stage.record(cb, slot, stack, in.colorView(), in.outView(), in.displayWidth(), in.displayHeight());
        }

        @Override public void close() { stage.close(); }
    }
}
