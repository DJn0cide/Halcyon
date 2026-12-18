package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.util.List;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * A top-level acceleration structure built synchronously from an instance list (one-shot; the frame-loop scheduler
 * comes later in 2.4). Owns its buffers; close() frees them.
 */
public final class Tlas implements AutoCloseable {
    private long as, asBuffer, asAllocation, instBuffer, instAllocation, scratchBuffer, scratchAllocation;
    private int count;
    private long asBytes, instanceBytes, scratchBytes;
    private double buildMs;

    private Tlas() {}

    public long handle() { return as; }
    public int count() { return count; }
    public long bytes() { return asBytes; }
    public long instanceBytes() { return instanceBytes; }
    public long scratchBytes() { return scratchBytes; }
    public double buildMs() { return buildMs; }

    public static Tlas build(List<AccelInstance> instances) {
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        Tlas t = new Tlas();
        int n = instances.size();
        t.count = n;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            t.instanceBytes = Math.max(64L, n * 64L);
            long[] ib = createBuffer(allocator, t.instanceBytes,
                    VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                            | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            t.instBuffer = ib[0];
            t.instAllocation = ib[1];
            for (int i = 0; i < n; i++) {
                AccelInstance in = instances.get(i);
                long p = ib[2] + i * 64L;
                for (int k = 0; k < 12; k++) MemoryUtil.memPutFloat(p + k * 4L, in.transform()[k]);
                MemoryUtil.memPutInt(p + 48, (in.customIndex() & 0xFFFFFF) | (in.mask() & 0xFF) << 24);
                MemoryUtil.memPutInt(p + 52, VK_GEOMETRY_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT_KHR << 24);
                MemoryUtil.memPutLong(p + 56, in.blas());
            }
            var geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_INSTANCES_KHR).flags(VK_GEOMETRY_OPAQUE_BIT_KHR);
            geometry.get(0).geometry().instances().sType$Default().arrayOfPointers(false)
                    .data().deviceAddress(bufferAddress(dev, t.instBuffer));
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack);
            info.get(0).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR)
                    .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geometry);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info.get(0),
                    stack.ints(n), sizes);
            t.asBytes = align(sizes.accelerationStructureSize(), 256);
            t.scratchBytes = align(sizes.buildScratchSize(), 256) + 4096;
            long[] tb = createBuffer(allocator, t.asBytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            t.asBuffer = tb[0];
            t.asAllocation = tb[1];
            t.as = createStructure(dev, t.asBuffer, t.asBytes, VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR);
            long[] sb = createBuffer(allocator, t.scratchBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            t.scratchBuffer = sb[0];
            t.scratchAllocation = sb[1];
            info.get(0).dstAccelerationStructure(t.as);
            info.get(0).scratchData().deviceAddress(align(bufferAddress(dev, t.scratchBuffer), 256));
            var range = VkAccelerationStructureBuildRangeInfoKHR.calloc(1, stack).primitiveCount(n);
            var cb = DeviceManager.getGraphicsQueue().beginCommands();
            long b0 = System.nanoTime();
            vkCmdBuildAccelerationStructuresKHR(cb.handle, info, stack.pointers(range.address()));
            buildBarrier(cb.handle);
            DeviceManager.getGraphicsQueue().submitCommands(cb);
            DeviceManager.getGraphicsQueue().waitIdle();
            t.buildMs = (System.nanoTime() - b0) * 1e-6;
        }
        return t;
    }

    @Override
    public void close() {
        if (as == 0) return;
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        vkDeviceWaitIdle(dev);
        vkDestroyAccelerationStructureKHR(dev, as, null);
        Vma.vmaDestroyBuffer(allocator, asBuffer, asAllocation);
        Vma.vmaDestroyBuffer(allocator, instBuffer, instAllocation);
        Vma.vmaDestroyBuffer(allocator, scratchBuffer, scratchAllocation);
        as = 0;
    }
}
