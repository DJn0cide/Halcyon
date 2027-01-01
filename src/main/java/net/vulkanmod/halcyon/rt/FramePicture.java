package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static org.lwjgl.vulkan.VK10.*;

/** The frame's picture as it is before the interface is drawn into it, for frame generation ({@link FfxFrameGen}, {@link DlssFrameGen}). Rests in GENERAL layout. */
final class FramePicture {
    static final int USAGE = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_STORAGE_BIT;
    final long image, view;
    final int width, height, format;
    private final long allocation;

    FramePicture(MemoryStack stack, int w, int h, int format) {
        width = w;
        height = h;
        this.format = format;
        var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(format).extent(e -> e.width(w).height(h).depth(1)).mipLevels(1).arrayLayers(1)
                .samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL).usage(USAGE).sharingMode(VK_SHARING_MODE_EXCLUSIVE);
        LongBuffer p = stack.mallocLong(1);
        PointerBuffer pa = stack.mallocPointer(1);
        AccelUtil.check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), "create the picture without interface");
        image = p.get(0);
        allocation = pa.get(0);
        view = VulkanImage.createImageView(image, format, VK_IMAGE_ASPECT_COLOR_BIT, 1);
    }

    /** Copies the swapchain's picture as it is now. Not inside a render pass. */
    void copy(VkCommandBuffer cb, MemoryStack stack, SwapChain swap) {
        VulkanImage from = swap.getColorAttachment();
        from.transitionImageLayout(stack, cb, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
        barrier(cb, stack, image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
        var c = VkImageCopy.calloc(1, stack);
        c.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        c.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        c.extent().set(width, height, 1);
        vkCmdCopyImage(cb, from.getId(), VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, c);
        barrier(cb, stack, image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
    }

    static void barrier(VkCommandBuffer cb, MemoryStack stack, long image, int from, int to, int srcStage, int srcAccess, int dstStage, int dstAccess) {
        var b = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(srcAccess).dstAccessMask(dstAccess).oldLayout(from).newLayout(to)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(image);
        b.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        vkCmdPipelineBarrier(cb, srcStage, dstStage, 0, null, null, b);
    }

    /** The card must be done with it. */
    void close() {
        vkDestroyImageView(Vulkan.getVkDevice(), view, null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), image, allocation);
    }
}
