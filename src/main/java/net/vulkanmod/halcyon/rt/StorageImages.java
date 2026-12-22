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

/** A group of same-size images that compute passes write and read (storage and sampled, always in GENERAL layout). */
class StorageImages implements AutoCloseable {
    final int width, height, count;
    final long[] image, view, allocation;
    private final int[] formats;
    private boolean initialized;

    StorageImages(String what, int width, int height, int... formats) {
        this.width = width;
        this.height = height;
        this.count = formats.length;
        this.formats = formats;
        image = new long[count];
        view = new long[count];
        allocation = new long[count];
        VkDevice dev = Vulkan.getVkDevice();
        for (int i = 0; i < count; i++) try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(formats[i])
                    .extent(e -> e.width(width).height(height).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pi = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, ai, pi, pa, null), "create image " + what + " " + i);
            image[i] = pi.get(0);
            allocation[i] = pa.get(0);
            var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image[i]).viewType(VK_IMAGE_VIEW_TYPE_2D).format(formats[i]);
            vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(dev, vi, null, pi), "image view " + what + " " + i);
            view[i] = pi.get(0);
        }
    }

    /** Video memory, by the formats' texel sizes. */
    long bytes() {
        long b = 0;
        for (int f : formats) b += (long) width * height * (f == VK_FORMAT_R32G32B32A32_UINT ? 16 : f == VK_FORMAT_R16G16B16A16_SFLOAT || f == VK_FORMAT_R32G32_UINT ? 8 : 4);
        return b;
    }

    /** Moves the images to GENERAL, once. */
    void recordInit(VkCommandBuffer cb, MemoryStack stack) {
        if (initialized) return;
        initialized = true;
        var b = VkImageMemoryBarrier.calloc(count, stack);
        for (int i = 0; i < count; i++) {
            b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                    .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .image(image[i]).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        }
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
    }

    /** Waits for the device: only on a size change, a switched setting or shutdown. */
    @Override
    public void close() {
        VkDevice dev = Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);
        for (int i = 0; i < count; i++) {
            if (view[i] != 0) vkDestroyImageView(dev, view[i], null);
            if (image[i] != 0) Vma.vmaDestroyImage(Vulkan.getAllocator(), image[i], allocation[i]);
            view[i] = image[i] = 0;
        }
    }
}
