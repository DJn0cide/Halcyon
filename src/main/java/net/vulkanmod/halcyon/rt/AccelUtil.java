package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceMemoryProperties2;
import static org.lwjgl.vulkan.VK12.*;

/**
 * Small Vulkan helpers shared by the ray tracing structures (AccelSpike, Tlas, TraceProbe): buffers through VMA,
 * device addresses, structure creation, the build barrier and the driver's memory figure. No state.
 */
public final class AccelUtil {
    private AccelUtil() {}

    public static double mb(long bytes) {
        return Math.round(bytes / 104857.6) / 10.0;
    }

    public static long align(long v, long a) {
        return (v + a - 1) / a * a;
    }

    public static void check(int result, String what) {
        if (result != VK_SUCCESS) throw new IllegalStateException("G0 spike: " + what + " failed: " + result + net.vulkanmod.halcyon.prof.CrashRecorder.lost(result));
    }

    public static void buildBarrier(VkCommandBuffer cb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR)
                    .dstAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_READ_BIT_KHR | VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,
                    VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR, 0, barrier, null, null);
        }
    }

    public static long bufferAddress(VkDevice dev, long buffer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return vkGetBufferDeviceAddress(dev, VkBufferDeviceAddressInfo.calloc(stack).sType$Default().buffer(buffer));
        }
    }

    public static long structureAddress(VkDevice dev, long as) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return vkGetAccelerationStructureDeviceAddressKHR(dev,
                    VkAccelerationStructureDeviceAddressInfoKHR.calloc(stack).sType$Default().accelerationStructure(as));
        }
    }

    public static long createStructure(VkDevice dev, long buffer, long size, int type) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var info = VkAccelerationStructureCreateInfoKHR.calloc(stack).sType$Default().buffer(buffer).offset(0)
                    .size(size).type(type);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateAccelerationStructureKHR(dev, info, null, p), "create structure");
            return p.get(0);
        }
    }

    /** {buffer, allocation, mapped pointer (host-visible buffers only)}. */
    public static long[] createBuffer(long allocator, long size, int usage, boolean host) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var bi = VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            var ai = VmaAllocationCreateInfo.calloc(stack);
            if (host) ai.usage(Vma.VMA_MEMORY_USAGE_AUTO).flags(Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
                    | Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT);
            else ai.usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pb = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            var info = VmaAllocationInfo.calloc(stack);
            check(Vma.vmaCreateBuffer(allocator, bi, ai, pb, pa, info), "create buffer");
            net.vulkanmod.halcyon.prof.CrashRecorder.made(net.vulkanmod.vulkan.Vulkan.getVkDevice(), pb.get(0), size, usage);
            return new long[]{pb.get(0), pa.get(0), info.pMappedData()};
        }
    }

    /** What the driver says this process uses on device-local heaps (zero without VK_EXT_memory_budget). */
    public static long driverBytes() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
            var properties = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget.address());
            vkGetPhysicalDeviceMemoryProperties2(DeviceManager.physicalDevice, properties);
            long driver = 0;
            var memory = properties.memoryProperties();
            for (int i = 0; i < memory.memoryHeapCount(); i++)
                if ((memory.memoryHeaps(i).flags() & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) driver += budget.heapUsage(i);
            return driver;
        }
    }

    /** A host-visible buffer the CPU reads back: {buffer, allocation, mapped pointer}. */
    public static long[] createReadback(long allocator, long size, int usage) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var bi = VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO)
                    .flags(Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT | Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT);
            LongBuffer pb = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            var info = VmaAllocationInfo.calloc(stack);
            check(Vma.vmaCreateBuffer(allocator, bi, ai, pb, pa, info), "create readback buffer");
            return new long[]{pb.get(0), pa.get(0), info.pMappedData()};
        }
    }

    /** After the frame's structure builds: makes them visible to ray queries in compute and fragment shaders. */
    public static void traceBarrier(VkCommandBuffer cb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR)
                    .dstAccessMask(VK_ACCESS_ACCELERATION_STRUCTURE_READ_BIT_KHR | VK_ACCESS_SHADER_READ_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,
                    VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, barrier, null, null);
        }
    }
}
