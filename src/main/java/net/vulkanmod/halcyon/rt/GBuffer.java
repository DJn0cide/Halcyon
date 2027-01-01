package net.vulkanmod.halcyon.rt;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK10.*;

/**
 * The G-buffer targets: the single source of the layout (docs/plans/M2/design.md, "G-buffer"; docs/files in
 * docs/plans/M2/gbuffer.md). One image per signal, all in GENERAL layout for their whole life (written by the primary pass as
 * storage images, read by later passes as storage images or samplers), sized to the main framebuffer.
 *
 * <p>Not here, by design: the
 * ray cone width (it is the camera's pixel spread times the hit distance, so it needs no storage until reflections).
 */
public final class GBuffer implements AutoCloseable {
    public static final int HIT_T = 0, BEHIND_T = 1, ALBEDO = 2, NORMAL = 3, MATERIAL = 4, IDS = 5, MOTION = 6, DEBUG = 7, SHADE_NORMAL = 8, RELIEF = 9, PANE = 10, COUNT = 11;
    public static final String[] NAMES = {"hitT", "behindT", "albedo", "normal", "material", "ids", "motion", "debug", "shadeNormal", "relief", "pane"};
    /** hit distance (-1 = sky), distance of the first opaque hit behind water or glass, demodulated albedo, octahedral
     *  geometric normal, roughness/metal/emission, kind + material row, motion in uv units, debug view output, normal
     *  the light sees (a pack's normal map bends it; else the geometric one), where in the relief the ray ended
     *  (relief.glsl; one texel without parallax), the plain glass the ray went through (glass_lay.comp). */
    public static final int[] FORMATS = {VK_FORMAT_R32_SFLOAT, VK_FORMAT_R32_SFLOAT, VK_FORMAT_R8G8B8A8_UNORM,
            VK_FORMAT_R16G16_SNORM, VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_R32_UINT, VK_FORMAT_R16G16_SFLOAT,
            VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_R16G16_SNORM, VK_FORMAT_R32G32_UINT, VK_FORMAT_R32G32_UINT};
    public static final int BYTES_PER_PIXEL = 4;
    /** Surface kinds stored in the low byte of the ids target. */
    public static final int KIND_SKY = 0, KIND_TERRAIN = 1, KIND_WATER = 2, KIND_GLASS = 3, KIND_ENTITY = 4, KIND_HAND = 5, KIND_FAR = 6;
    public static final String[] KIND_NAMES = {"sky", "terrain", "water", "glass", "entity", "hand", "far", "reserved"};

    public final int width, height;
    public final long[] image = new long[COUNT], view = new long[COUNT], allocation = new long[COUNT];
    /** Copy of the raster depth buffer taken when the world is finished (the game clears the original before the GUI). */
    public long rasterDepth, rasterDepthView, rasterDepthAllocation;
    public final int depthFormat;
    public final boolean relief;
    private boolean initialized;

    /** Display size of the raster depth copy (the raster pass runs at the display size; the rays at width x height). */
    public final int displayWidth, displayHeight;

    public GBuffer(int width, int height, int depthFormat) { this(width, height, depthFormat, width, height, false); }

    public GBuffer(int width, int height, int depthFormat, int displayWidth, int displayHeight, boolean relief) {
        this.width = width;
        this.relief = relief;
        this.height = height;
        this.displayWidth = displayWidth;
        this.displayHeight = displayHeight;
        this.depthFormat = depthFormat;
        long allocator = net.vulkanmod.vulkan.Vulkan.getAllocator();
        VkDevice dev = net.vulkanmod.vulkan.Vulkan.getVkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int i = 0; i < COUNT; i++) {
                int iw = i == RELIEF && !relief ? 1 : width, ih = i == RELIEF && !relief ? 1 : height;
                var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(FORMATS[i])
                        .extent(e -> e.width(iw).height(ih).depth(1)).mipLevels(1).arrayLayers(1)
                        .samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL)
                        .usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
                var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
                LongBuffer pi = stack.mallocLong(1);
                PointerBuffer pa = stack.mallocPointer(1);
                check(Vma.vmaCreateImage(allocator, ii, ai, pi, pa, null), "create g-buffer " + NAMES[i]);
                image[i] = pi.get(0);
                allocation[i] = pa.get(0);
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image[i]).viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(FORMATS[i]);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                check(vkCreateImageView(dev, vi, null, pi), "g-buffer view " + NAMES[i]);
                view[i] = pi.get(0);
            }
            var di = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(depthFormat)
                    .extent(e -> e.width(displayWidth).height(displayHeight).depth(1)).mipLevels(1).arrayLayers(1)
                    .samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL)
                    .usage(VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            var da = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pi = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(allocator, di, da, pi, pa, null), "create raster depth copy");
            rasterDepth = pi.get(0);
            rasterDepthAllocation = pa.get(0);
            var dv = VkImageViewCreateInfo.calloc(stack).sType$Default().image(rasterDepth).viewType(VK_IMAGE_VIEW_TYPE_2D)
                    .format(depthFormat);
            dv.subresourceRange().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(dev, dv, null, pi), "raster depth view");
            rasterDepthView = pi.get(0);
        }
    }

    /** Video memory of all targets, bytes. */
    public long bytes() { return (long) width * height * BYTES_PER_PIXEL * (COUNT + (relief ? 2 : 0) + 1); }

    /** Moves every image from UNDEFINED to GENERAL, once. */
    public void recordInit(VkCommandBuffer cb) {
        if (initialized) return;
        initialized = true;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var b = VkImageMemoryBarrier.calloc(COUNT, stack);
            for (int i = 0; i < COUNT; i++) {
                b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                        .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                        .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                        .image(image[i]).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            }
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
        }
    }

    @Override
    public void close() {
        VkDevice dev = net.vulkanmod.vulkan.Vulkan.getVkDevice();
        long allocator = net.vulkanmod.vulkan.Vulkan.getAllocator();
        net.vulkanmod.vulkan.Vulkan.waitIdle();
        for (int i = 0; i < COUNT; i++) {
            if (view[i] != 0) vkDestroyImageView(dev, view[i], null);
            if (image[i] != 0) Vma.vmaDestroyImage(allocator, image[i], allocation[i]);
            view[i] = 0;
            image[i] = 0;
        }
        if (rasterDepthView != 0) vkDestroyImageView(dev, rasterDepthView, null);
        if (rasterDepth != 0) Vma.vmaDestroyImage(allocator, rasterDepth, rasterDepthAllocation);
        rasterDepthView = 0;
        rasterDepth = 0;
    }
}
