package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK12.*;

/**
 * The patterns of the middle and the high clouds (cloud_veil.comp): fibres and cells, each for 16 directions of the wind, in all sizes down to a few pixels so nothing glitters
 * far off. Made on the card, one direction a frame.
 */
final class VeilNoise {
    static final int TURNS = 16, FIBRES = 1024, CELLS = 512;
    private static final int SIZES = 8;
    private static final ShaderAhead.Stage FIBRE_STAGE = new ShaderAhead.Stage("cloud fibres", () -> new ImageStage("cloud_veil.comp", "cloud fibres", 0, 1, false, 16, 1, "FIBRES")),
            CELL_STAGE = new ShaderAhead.Stage("cloud cells", () -> new ImageStage("cloud_veil.comp", "cloud cells", 0, 1, false, 16, 1));
    static void ahead() { FIBRE_STAGE.ahead(); CELL_STAGE.ahead(); }
    static void drop() { FIBRE_STAGE.close(); CELL_STAGE.close(); }

    /** One of the two: all sizes to read, the largest to write. */
    private static final class Pattern {
        final int size;
        final long image, allocation, read, write;
        final ImageStage stage;

        Pattern(int size, String what, ShaderAhead.Stage shader) {
            this.size = size;
            stage = shader.get();
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R8G8_UNORM).extent(e -> e.width(size).height(size).depth(1)).mipLevels(SIZES).arrayLayers(TURNS)
                        .samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL).sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                        .usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT);
                LongBuffer p = stack.mallocLong(1);
                PointerBuffer pa = stack.mallocPointer(1);
                check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), what);
                image = p.get(0);
                allocation = pa.get(0);
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image).viewType(VK_IMAGE_VIEW_TYPE_2D_ARRAY).format(VK_FORMAT_R8G8_UNORM);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(SIZES).layerCount(TURNS);
                check(vkCreateImageView(Vulkan.getVkDevice(), vi, null, p), what + " view");
                read = p.get(0);
                vi.subresourceRange().levelCount(1);
                check(vkCreateImageView(Vulkan.getVkDevice(), vi, null, p), what + " view");
                write = p.get(0);
            }
        }

        void close() {
            vkDestroyImageView(Vulkan.getVkDevice(), read, null);
            vkDestroyImageView(Vulkan.getVkDevice(), write, null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), image, allocation);
        }
    }

    private final Pattern fibres = new Pattern(FIBRES, "cloud fibres", FIBRE_STAGE), cells = new Pattern(CELLS, "cloud cells", CELL_STAGE);
    private int made;

    long fibres() { return fibres.read; }
    long cells() { return cells.read; }
    boolean ready() { return made > TURNS; }

    /** The next direction; after the last one the smaller sizes. The images are in GENERAL from the first call on. */
    void go(VkCommandBuffer cb, int slot, MemoryStack outer) {
        if (made > TURNS) return;
        try (MemoryStack stack = outer.push()) {
            if (made == 0) {
                var i = VkImageMemoryBarrier.calloc(2, stack);
                for (int t = 0; t < 2; t++) {
                    i.get(t).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(t == 0 ? fibres.image : cells.image);
                    i.get(t).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(SIZES).layerCount(TURNS);
                }
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, i);
            }
            if (made < TURNS) for (Pattern p : new Pattern[]{fibres, cells})
                p.stage.record(cb, slot, 0, stack, new long[0], new long[]{p.write}, 0, 0, p.size, p.size, stack.calloc(16).putInt(0, made));
            else {
                step(cb, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT);
                for (int m = 1; m < SIZES; m++) {
                    for (Pattern p : new Pattern[]{fibres, cells}) {
                        var b = VkImageBlit.calloc(1, stack);
                        b.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(m - 1).layerCount(TURNS);
                        b.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(m).layerCount(TURNS);
                        b.srcOffsets(1).set(p.size >> m - 1, p.size >> m - 1, 1);
                        b.dstOffsets(1).set(p.size >> m, p.size >> m, 1);
                        vkCmdBlitImage(cb, p.image, VK_IMAGE_LAYOUT_GENERAL, p.image, VK_IMAGE_LAYOUT_GENERAL, b, VK_FILTER_LINEAR);
                    }
                    step(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT);
                }
                step(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
            }
            made++;
        }
    }

    private static void step(VkCommandBuffer cb, MemoryStack outer, int from, int wrote, int to, int reads) {
        try (MemoryStack stack = outer.push()) {
            vkCmdPipelineBarrier(cb, from, to, 0, VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(wrote).dstAccessMask(reads), null, null);
        }
    }

    void close() { fibres.close(); cells.close(); drop(); }
}
