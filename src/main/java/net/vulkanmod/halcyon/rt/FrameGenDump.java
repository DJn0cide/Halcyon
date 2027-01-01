package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.platform.NativeImage;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Dev: -Dhalcyon.frameGen.dump=&lt;folder&gt; writes some generated frames and the real one after each as pictures (n_made.png, n_real.png), to judge them by eye: a screenshot only ever shows real ones.
 * Starts when {@link #ask} is called (the bench, while its camera moves).
 */
public final class FrameGenDump {
    private static final String DIR = System.getProperty("halcyon.frameGen.dump");
    private static final int PAIRS = 3;
    private static long[] buffer;
    private static int taken = PAIRS, w, h;
    private static String name;

    private FrameGenDump() {}

    public static void ask(String prefix) { if (DIR != null && FfxFrameGen.generating()) { name = prefix; taken = 0; } }

    /** Inside AMD's callback: the two pictures into memory, in the command buffer AMD gave us ({@code params}: ffxDispatchDescFrameGeneration). */
    static void record(long params, int width, int height) {
        if (taken >= PAIRS) return;
        if (buffer == null) {
            w = width; h = height;
            buffer = AccelUtil.createBuffer(Vulkan.getAllocator(), 8L * w * h * PAIRS, VK_BUFFER_USAGE_TRANSFER_DST_BIT, true);
        }
        VkCommandBuffer cb = new VkCommandBuffer(MemoryUtil.memGetAddress(params + 16), Vulkan.getVkDevice());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int all = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, any = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
            long made = MemoryUtil.memGetAddress(params + 72), real = MemoryUtil.memGetAddress(params + 24);
            copy(cb, stack, made, VK_IMAGE_LAYOUT_GENERAL, 2 * taken, all, any);
            copy(cb, stack, real, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, 2 * taken + 1, all, any);
        }
        taken++;
    }

    private static void copy(VkCommandBuffer cb, MemoryStack stack, long image, int layout, int slot, int all, int any) {
        FramePicture.barrier(cb, stack, image, layout, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, all, any, all, any);
        var c = VkBufferImageCopy.calloc(1, stack).bufferOffset(4L * w * h * slot);
        c.imageSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        c.imageExtent().set(w, h, 1);
        vkCmdCopyImageToBuffer(cb, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer[0], c);
        FramePicture.barrier(cb, stack, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, layout, all, any, all, any);
    }

    /** Writes what was taken; on the render thread, outside AMD's callback. */
    public static void save() {
        if (buffer == null || name == null || taken < PAIRS) return;
        Vulkan.waitIdle();
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), buffer[1], 0, VK_WHOLE_SIZE);
        try {
            Files.createDirectories(Path.of(DIR));
            for (int i = 0; i < 2 * PAIRS; i++) try (NativeImage img = new NativeImage(w, h, false)) {
                long at = buffer[2] + 4L * w * h * i;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixelRGBA(x, y, MemoryUtil.memGetInt(at + 4L * (y * w + x)) | 0xff000000);
                img.writeToFile(Path.of(DIR, name + "_" + i / 2 + (i % 2 == 0 ? "_made.png" : "_real.png")));
            }
        } catch (Exception e) { e.printStackTrace(); }
        name = null;
    }

    static void close() {
        if (buffer != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer[0], buffer[1]);
        buffer = null;
        name = null;
        taken = PAIRS;
    }
}
