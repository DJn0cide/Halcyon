package net.vulkanmod.vulkan;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.vulkanmod.vulkan.queue.CommandPool;
import net.vulkanmod.vulkan.util.VUtil;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkDevice;

import java.nio.LongBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Upload command buffers and when they may be reused. Uploads on the graphics queue run before the frame submitted after them
 * (submission order and image barriers), so the CPU does not wait for them: they are retired with their staging buffer and
 * recycled a full ring later. Uploads on the transfer queue have no such order, so endFrame() waits for them. docs/base/uploads.md.
 */
public class Synchronization {
    private static final int ALLOCATION_SIZE = 50;

    public static final Synchronization INSTANCE = new Synchronization(ALLOCATION_SIZE);

    private final LongBuffer fences;
    private int idx = 0;

    private ObjectArrayList<CommandPool.CommandBuffer> commandBuffers = new ObjectArrayList<>();

    /** Graphics queue uploads by epoch (one epoch per submitted frame, frames in flight + 1 of them). */
    private Epoch[] epochs = {new Epoch()};
    private int epoch = 0;

    private static final class Epoch {
        final ObjectArrayList<CommandPool.CommandBuffer> buffers = new ObjectArrayList<>();
        final ObjectArrayList<Runnable> whenDone = new ObjectArrayList<>();

        void waitAndRecycle() {
            VkDevice device = Vulkan.getVkDevice();
            for (CommandPool.CommandBuffer b : buffers) {
                vkWaitForFences(device, b.getFence(), true, VUtil.UINT64_MAX);   // normally signalled long ago
                b.reset();
            }
            buffers.clear();
            whenDone.forEach(Runnable::run);
            whenDone.clear();
        }
    }

    /** At start and when the number of frames in flight changes (device idle). */
    public synchronized void setEpochs(int count) {
        waitFences();
        epochs = new Epoch[count];
        for (int i = 0; i < count; i++) epochs[i] = new Epoch();
        epoch = 0;
    }

    public synchronized int epoch() {
        return epoch;
    }

    /** An upload submitted to the graphics queue: ordered before the frame by the queue itself. */
    public synchronized void addOrdered(CommandPool.CommandBuffer commandBuffer) {
        epochs[epoch].buffers.add(commandBuffer);
    }

    /** Runs once the uploads recorded so far have finished on the GPU (a temporary staging buffer's free). */
    public synchronized void whenUploadsDone(Runnable r) {
        epochs[epoch].whenDone.add(r);
    }

    /** Before the frame is submitted. Afterwards the current epoch is empty and its staging buffer free to overwrite. */
    public synchronized void endFrame() {
        waitTransfers();
        epoch = (epoch + 1) % epochs.length;
        epochs[epoch].waitAndRecycle();
    }

    Synchronization(int allocSize) {
        this.fences = MemoryUtil.memAllocLong(allocSize);
    }

    public synchronized void addCommandBuffer(CommandPool.CommandBuffer commandBuffer) {
        this.addFence(commandBuffer.getFence());
        this.commandBuffers.add(commandBuffer);
    }

    public synchronized void addFence(long fence) {
        if (idx == ALLOCATION_SIZE)
            waitTransfers();

        fences.put(idx, fence);
        idx++;
    }

    /** Waits for every upload submitted so far. */
    public synchronized void waitFences() {
        waitTransfers();
        for (Epoch e : epochs) e.waitAndRecycle();
    }

    private void waitTransfers() {
        if (idx == 0)
            return;

        VkDevice device = Vulkan.getVkDevice();

        fences.limit(idx);

        vkWaitForFences(device, fences, true, VUtil.UINT64_MAX);

        this.commandBuffers.forEach(CommandPool.CommandBuffer::reset);
        this.commandBuffers.clear();

        fences.limit(ALLOCATION_SIZE);
        idx = 0;
    }

    public static void waitFence(long fence) {
        VkDevice device = Vulkan.getVkDevice();

        vkWaitForFences(device, fence, true, VUtil.UINT64_MAX);
    }

    public static boolean checkFenceStatus(long fence) {
        VkDevice device = Vulkan.getVkDevice();
        return vkGetFenceStatus(device, fence) == VK_SUCCESS;
    }

}
