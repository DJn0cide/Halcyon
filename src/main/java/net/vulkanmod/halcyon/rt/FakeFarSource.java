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
 * A fake far tile (test only): one flat square of two triangles built from plain float vertices, to prove the scene
 * takes geometry from any source (the real far tiles come from Farfield later). Mask MASK_FAR.
 */
public final class FakeFarSource implements AccelSource, AutoCloseable {
    public static final int CUSTOM_INDEX = 0xF00000;
    private final float x0, y, z0, size;
    private long as, asBuffer, asAllocation, vBuffer, vAllocation, iBuffer, iAllocation, address;

    public FakeFarSource(float x0, float y, float z0, float size) {
        this.x0 = x0;
        this.y = y;
        this.z0 = z0;
        this.size = size;
        build();
    }

    public boolean covers(double wx, double wz) {
        return wx >= x0 && wx <= x0 + size && wz >= z0 && wz <= z0 + size;
    }

    public float height() { return y; }

    private void build() {
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int usage = VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
            long[] v = createBuffer(allocator, 48, usage, true);
            long[] ix = createBuffer(allocator, 16, usage, true);
            vBuffer = v[0];
            vAllocation = v[1];
            iBuffer = ix[0];
            iAllocation = ix[1];
            float[] verts = {0, 0, 0, size, 0, 0, size, 0, size, 0, 0, size};
            for (int i = 0; i < 12; i++) MemoryUtil.memPutFloat(v[2] + i * 4L, verts[i]);
            short[] idx = {0, 1, 2, 0, 2, 3};
            for (int i = 0; i < 6; i++) MemoryUtil.memPutShort(ix[2] + i * 2L, idx[i]);

            var geom = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR).flags(VK_GEOMETRY_OPAQUE_BIT_KHR);
            var tri = geom.get(0).geometry().triangles().sType$Default().vertexFormat(VK_FORMAT_R32G32B32_SFLOAT)
                    .vertexStride(12).maxVertex(3).indexType(VK_INDEX_TYPE_UINT16);
            tri.vertexData().deviceAddress(bufferAddress(dev, vBuffer));
            tri.indexData().deviceAddress(bufferAddress(dev, iBuffer));
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack);
            info.get(0).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                    .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geom);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info.get(0),
                    stack.ints(2), sizes);
            long asBytes = align(sizes.accelerationStructureSize(), 256);
            long scratchBytes = align(sizes.buildScratchSize(), 256) + 4096;
            long[] ab = createBuffer(allocator, asBytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            asBuffer = ab[0];
            asAllocation = ab[1];
            as = createStructure(dev, asBuffer, asBytes, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
            long[] sb = createBuffer(allocator, scratchBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
            info.get(0).dstAccelerationStructure(as);
            info.get(0).scratchData().deviceAddress(align(bufferAddress(dev, sb[0]), 256));
            var range = VkAccelerationStructureBuildRangeInfoKHR.calloc(1, stack).primitiveCount(2);
            var cb = DeviceManager.getGraphicsQueue().beginCommands();
            vkCmdBuildAccelerationStructuresKHR(cb.handle, info, stack.pointers(range.address()));
            buildBarrier(cb.handle);
            DeviceManager.getGraphicsQueue().submitCommands(cb);
            DeviceManager.getGraphicsQueue().waitIdle();
            Vma.vmaDestroyBuffer(allocator, sb[0], sb[1]);
            address = structureAddress(dev, as);
        }
    }

    @Override
    public String name() { return "far"; }

    @Override
    public void collect(List<AccelInstance> out, long rx, long ry, long rz) {
        out.add(new AccelInstance(address, new float[]{1, 0, 0, x0 - rx, 0, 1, 0, y - ry, 0, 0, 1, z0 - rz},
                SceneAccel.MASK_FAR, CUSTOM_INDEX));
    }

    @Override
    public void close() {
        if (as == 0) return;
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        vkDeviceWaitIdle(dev);
        vkDestroyAccelerationStructureKHR(dev, as, null);
        Vma.vmaDestroyBuffer(allocator, asBuffer, asAllocation);
        Vma.vmaDestroyBuffer(allocator, vBuffer, vAllocation);
        Vma.vmaDestroyBuffer(allocator, iBuffer, iAllocation);
        as = 0;
    }
}
