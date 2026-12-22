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
 * The shading pass's signal images (M4 4.4, docs/plans/M4/signals.md, layout in contract.md): per-lobe radiance divided by that lobe's colour,
 * for the M5 denoiser. Allocated only when the signal build of the shader runs (-PhalcyonSignals or a signal debug view), all RGBA16F in
 * GENERAL layout, at the G-buffer's size (6 x 13 MB at 1707x960).
 */
final class SignalTargets implements AutoCloseable {
    static final int DIFFUSE = 0, SPECULAR = 1, BLOCK = 2, EXTRA = 3, MOD_DIFFUSE = 4, MOD_SPECULAR = 5, COUNT = 6;
    static final String[] NAMES = {"diffuse", "specular", "block", "extra", "modDiffuse", "modSpecular"};

    final int width, height;
    final long[] image = new long[COUNT], view = new long[COUNT], allocation = new long[COUNT];
    private boolean initialized;

    SignalTargets(int width, int height) {
        this.width = width;
        this.height = height;
        long allocator = net.vulkanmod.vulkan.Vulkan.getAllocator();
        VkDevice dev = net.vulkanmod.vulkan.Vulkan.getVkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int i = 0; i < COUNT; i++) {
                var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R16G16B16A16_SFLOAT)
                        .extent(e -> e.width(width).height(height).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                        .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
                var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
                LongBuffer pi = stack.mallocLong(1);
                PointerBuffer pa = stack.mallocPointer(1);
                check(Vma.vmaCreateImage(allocator, ii, ai, pi, pa, null), "create signal target " + NAMES[i]);
                image[i] = pi.get(0);
                allocation[i] = pa.get(0);
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image[i]).viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(VK_FORMAT_R16G16B16A16_SFLOAT);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                check(vkCreateImageView(dev, vi, null, pi), "signal target view " + NAMES[i]);
                view[i] = pi.get(0);
            }
        }
    }

    long bytes() { return (long) COUNT * width * height * 8L; }

    void recordInit(VkCommandBuffer cb, MemoryStack stack) {
        if (initialized) return;
        initialized = true;
        var b = VkImageMemoryBarrier.calloc(COUNT, stack);
        for (int i = 0; i < COUNT; i++) {
            b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                    .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .image(image[i]).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        }
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
    }

    @Override
    public void close() {
        VkDevice dev = net.vulkanmod.vulkan.Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);
        for (int i = 0; i < COUNT; i++) {
            if (view[i] != 0) vkDestroyImageView(dev, view[i], null);
            if (image[i] != 0) Vma.vmaDestroyImage(net.vulkanmod.vulkan.Vulkan.getAllocator(), image[i], allocation[i]);
        }
    }
}
