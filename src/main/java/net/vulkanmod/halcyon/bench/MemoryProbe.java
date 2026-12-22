package net.vulkanmod.halcyon.bench;

import net.vulkanmod.halcyon.rt.OffViewMeshing;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaBudget;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryBudgetPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties2;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * For scenes with "memoryLog": once a second, what was freed, what the geometry buffers hold, what the allocator holds
 * and what the driver says this process uses. Freed space only helps if it is reused or given back. docs/profiler.
 */
final class MemoryProbe {
    private static final List<Map<String, Object>> samples = new ArrayList<>();
    private static long next, start;

    static void reset() {
        samples.clear();
        next = start = 0;
    }

    static void frame(Scene scene, long now) {
        if (!scene.memoryLog || now < next) return;
        if (start == 0) start = now;
        next = now + 1_000_000_000L;
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("second", Math.round((now - start) * 1e-9));
        long[] geometry = geometryBytes();
        s.put("releasedMB", OffViewMeshing.releasedBytes() >> 20);
        s.put("usedMB", geometry[1] >> 20);
        s.put("reservedMB", geometry[0] >> 20);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
            var properties = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget.address());
            VK11.vkGetPhysicalDeviceMemoryProperties2(DeviceManager.physicalDevice, properties);
            var heaps = VmaBudget.calloc(VK10.VK_MAX_MEMORY_HEAPS, stack);
            Vma.vmaGetHeapBudgets(Vulkan.getAllocator(), heaps);
            long blocks = 0, driver = 0;
            var memory = properties.memoryProperties();
            for (int i = 0; i < memory.memoryHeapCount(); i++) {
                if ((memory.memoryHeaps(i).flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) == 0) continue;
                blocks += heaps.get(i).statistics().blockBytes();
                driver += budget.heapUsage(i);
            }
            s.put("allocatorBlocksMB", blocks >> 20);
            // Zero when the driver does not offer VK_EXT_memory_budget.
            s.put("driverMB", driver >> 20);
        }
        samples.add(s);
    }

    /** {reserved, used} bytes of all chunk geometry buffers. */
    static long[] geometryBytes() {
        long[] total = new long[2];
        java.util.Arrays.stream(WorldRenderer.getInstance().getSectionGrid().sections)
                .map(s -> s.getChunkArea()).filter(java.util.Objects::nonNull).distinct()
                .forEach(a -> a.getDrawBuffers().addGeometryBytes(total));
        return total;
    }

    static List<Map<String, Object>> report() {
        return samples.isEmpty() ? null : samples;
    }
}
