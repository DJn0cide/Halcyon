package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.joml.Matrix4f;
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
        OFF("Off"), BILINEAR("Bilinear"), FSR3("FSR 3.1"), FSR4("FSR 4.1 ML"), DLSS("DLSS 4.5");
        public final String label;
        Kind(String label) { this.label = label; }
        public static Kind parse(String s) {
            for (Kind k : values()) if (k.name().equalsIgnoreCase(s) || k.label.equalsIgnoreCase(s)) return k;
            return OFF;
        }

        /** Why this choice cannot be used, or null. FSR needs AMD's runtime, supplied by the player (never shipped). */
        public String problem() {
            if (this == DLSS) return SlRuntime.problem(SlRuntime.DLSS);   // NVIDIA's files, supplied by the player too (SlRuntime)
            if (this != FSR3 && this != FSR4) return null;
            if (!FfxRuntime.load()) return FfxRuntime.problem();
            if (RtSupport.fsrProblem() != null) return RtSupport.fsrProblem();
            if (this == FSR4 && RtSupport.mlProblem() != null) return RtSupport.mlProblem();
            return FsrUpscaler.probe(this == FSR4);   // the runtime and this card must really make a context (ML needs a card that runs the model)
        }
    }

    /** Where the player puts AMD's runtime files (for the tooltip). */
    public static String runtimeHint() { return FfxRuntime.hint(); }
    /** The same for NVIDIA's. */
    public static String dlssHint() { return SlRuntime.hint(); }

    public static volatile Kind kind = Kind.parse(System.getProperty("halcyon.upscaler", "off"));
    public static volatile UpscaleQuality quality = UpscaleQuality.parse(System.getProperty("halcyon.quality", "quality"));

    private static Upscaler upscaler;
    private static Kind upscalerKind;
    private static ComputeStage tonemap;
    private static ExposurePass exposure;
    private static final int CURVE = "aces".equalsIgnoreCase(System.getProperty("halcyon.tonemap")) ? 1 : 0;   // dev: -Dhalcyon.tonemap=aces
    private static boolean failed, ran, imagesReady;
    private static int rw, rh, dw, dh;
    private static final long[] colorImg = new long[4], colorAlloc = new long[4], colorView = new long[4];   // 0 scene (render size), 1 upscaled HDR, 2 picture (8 bit), 3 depth for FSR (render size)
    private static ComputeStage depthStage;
    private static long lastNanos;
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private UpscalePass() {}

    public static boolean active() { return kind != Kind.OFF && !failed; }

    /** Whether this view's rays run below the display size: only the shaded view, with an upscaler on (the reference and debug views are native). */
    private static boolean upscaling() { return active() && PrimaryPass.drawnView() == 12; }

    /** One axis of the size the passes render at for this display size. */
    public static int renderSize(int display, boolean width) { return !upscaling() ? display : kind == Kind.DLSS && quality == UpscaleQuality.BALANCED ? Math.round(display * 0.58f) : quality.size(display); }   // Balanced: DLSS has its own size, the rest are the same

    /** Views that go through the HDR display path (exposure and tone curve): shaded and reference. Not the raw furnace test. */
    /** Whether frames are collected over time: noise that changes each frame only averages out then. */
    static boolean collects() { return upscaling() && kind != Kind.BILINEAR; }

    public static boolean wanted(int view) { return !failed && !NO_POST && !ShadePass.FURNACE && (view == 12 || view == 13); }
    /** Dev ablation (-Dhalcyon.noPost): the shade pass writes its own picture as before 4.6, with no exposure; upscalers must be off. */
    private static final boolean NO_POST = Boolean.getBoolean("halcyon.noPost");

    /** The jitter phases the upscaler in use asks for at this display size; 0 when none is needed. */
    public static int jitterPhases(int displayWidth) {
        if (!upscaling()) return 0;
        return current().jitterPhases(renderSize(displayWidth, true), displayWidth);
    }

    static boolean ranLastRecord() { return ran; }
    static void newRecord() { ran = false; }
    static long sceneColorImage() { return colorImg[0]; }
    static long sceneColorView() { return colorView[0]; }
    static long pictureImage() { return colorImg[2]; }

    static void addGpuMs(double ms) { gpuSamples++; gpuMsSum += ms; gpuMsMax = Math.max(gpuMsMax, ms); }
    static void resetStats() { gpuSamples = 0; gpuMsSum = gpuMsMax = 0; }
    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }
    /** {exposure, mean scene luminance} as last measured, or null before the first frame. */
    static float[] exposureStats() { return exposure == null ? null : exposure.stats(); }

    private static Upscaler current() {
        Kind kind = PrimaryPass.drawnView() == 12 ? UpscalePass.kind : Kind.OFF;   // the reference is never upscaled
        if (upscaler == null || upscalerKind != kind) {
            if (upscaler != null) {   // frames in flight still use the old one
                Vulkan.waitIdle();
                upscaler.close();
            }
            if (kind.problem() != null) {   // a choice that cannot run falls back to the built-in one, once, with the reason on the console
                System.out.println("[Halcyon] " + kind.label + " unavailable: " + kind.problem() + "; using Bilinear");
                UpscalePass.kind = kind = Kind.BILINEAR;
            }
            upscaler = kind == Kind.FSR3 ? new FsrUpscaler(false) : kind == Kind.FSR4 ? new FsrUpscaler(true) : kind == Kind.DLSS ? new DlssUpscaler() : kind == Kind.OFF ? new Native() : new Bilinear();
            upscalerKind = kind;
        }
        return upscaler;
    }

    /** Makes the images for this render and display size (before the shading pass writes into them). False when the pass failed. */
    static boolean ensure(int renderW, int renderH, int displayW, int displayH) {
        if (failed) return false;
        try {
            boolean needDepth = current().needsMotionAndDepth() | FrameGen.on();
            if (imagesReady && renderW == rw && renderH == rh && displayW == dw && displayH == dh && (!needDepth || colorImg[3] != 0)) return true;
            free();
            if (tonemap == null) tonemap = new ComputeStage("tonemap.comp", "tonemap", 4, true);
            if (exposure == null) exposure = new ExposurePass();
            rw = renderW; rh = renderH; dw = displayW; dh = displayH;
            create(0, rw, rh, VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            create(1, dw, dh, VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            create(2, dw, dh, VK_FORMAT_R8G8B8A8_UNORM, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
            if (needDepth) {
                create(3, rw, rh, VK_FORMAT_R32_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
                if (depthStage == null) depthStage = new ComputeStage("upscale_depth.comp", "upscale depth", 80);
            }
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
        Vulkan.waitIdle();   // a size change is rare; the old images may still be in flight
        for (int i = 0; i < 4; i++) {
            if (colorImg[i] == 0) continue;
            vkDestroyImageView(dev, colorView[i], null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), colorImg[i], colorAlloc[i]);
            colorView[i] = colorImg[i] = colorAlloc[i] = 0;
        }
        imagesReady = false;
    }

    /** Moves the images to GENERAL, once per (re)creation; PrimaryPass calls it before the shading pass. */
    static void recordInit(VkCommandBuffer cb, MemoryStack stack) {
        if (!needsInit) return;
        int n = colorImg[3] != 0 ? 4 : 3;
        var b = VkImageMemoryBarrier.calloc(n, stack);
        for (int i = 0; i < n; i++) {
            b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT)
                    .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(colorImg[i])
                    .subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        }
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
        needsInit = false;
    }

    /** The upscale and the tonemap, after the shading pass. The picture is then {@link #pictureImage()}. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack stack, GBuffer g, Denoiser.Frame frame) {
        Matrix4f proj = frame.proj();
        float jitterX = frame.jitterX(), jitterY = frame.jitterY();
        boolean reset = frame.reset();
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        long now = System.nanoTime();
        float frameMs = lastNanos == 0 ? 16.6f : (float) Math.min(100.0, (now - lastNanos) * 1e-6);
        lastNanos = now;
        Upscaler up = current();
        float near = 0.05f, far = 1000f, fov = 1f;
        if (colorImg[3] != 0) {
            // the game's projective depth at the jittered sample, from hitT (the camera's near and far come from the matrix itself)
            float n = proj.m32() / proj.m22(), f = proj.m32() / (proj.m22() + 1f);
            if (Float.isFinite(n) && n > 0) near = n;
            if (Float.isFinite(f) && f > near) far = f;
            fov = (float) (2.0 * Math.atan(1.0 / Math.abs(proj.m11())));
            java.nio.ByteBuffer push = stack.malloc(80);
            proj.get(0, push);
            push.putFloat(64, jitterX).putFloat(68, jitterY).putFloat(72, 0f).putFloat(76, 0f);
            depthStage.record(cb, slot, stack, g.view[GBuffer.HIT_T], colorView[3], rw, rh, push);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        }
        exposure.record(cb, slot, stack, colorView[0], rw, rh, frameMs * 0.001f, reset);
        boolean passthrough = up instanceof Native;
        var inputs = new Upscaler.Inputs(colorImg[0], colorView[0], colorImg[1], colorView[1], rw, rh, dw, dh,
                jitterX, jitterY, reset, colorImg[3], g.image[GBuffer.MOTION], near, far, fov, frameMs, exposure.fsrImage(),
                colorView[3], g.view[GBuffer.MOTION], frame);
        try {
            if (!passthrough) up.record(cb, slot, stack, inputs);
        } catch (RuntimeException e) {
            System.out.println("[Halcyon] " + up.name() + " failed: " + e.getMessage() + "; switching to Bilinear");
            kind = Kind.BILINEAR;
        }
        if (colorImg[3] != 0) FrameGen.frame(cb, stack, inputs);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        java.nio.ByteBuffer curve = stack.malloc(4).putInt(0, CURVE);
        long source = colorView[passthrough ? 0 : 1];
        // while something falls, the pass that draws it over the picture takes the tone map's place
        if (!RainPass.display(cb, slot, stack, g, source, exposure.view(), colorView[2], dw, dh, (float) (2.0 / (Math.abs(proj.m11()) * dh)), CURVE))
            tonemap.record(cb, slot, stack, source, colorView[2], exposure.view(), dw, dh, curve);
        ran = true;
    }

    static void shutdown() {
        if (upscaler != null) upscaler.close();
        upscaler = null;
        free();
        if (depthStage != null) depthStage.close();
        depthStage = null;
        if (tonemap != null) tonemap.close();
        tonemap = null;
        if (exposure != null) exposure.close();
        exposure = null;
    }

    /** No upscaling (render size = display size): the tone curve reads the scene colour itself. */
    private static final class Native implements Upscaler {
        @Override public String name() { return "Off"; }
        @Override public int jitterPhases(int renderWidth, int displayWidth) { return 0; }
        @Override public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {}
        @Override public void close() {}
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
