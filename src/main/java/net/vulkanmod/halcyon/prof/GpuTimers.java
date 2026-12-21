package net.vulkanmod.halcyon.prof;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkQueryPoolCreateInfo;

import java.nio.LongBuffer;
import java.util.*;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

/**
 * GPU time per part of the frame, from timestamps. A mark names the interval that ENDS at it.
 * Marks inside one render pass overlap on the GPU, so per-part values are approximate; "total" is exact.
 * Does nothing unless enabled by the bench runner. docs/profiler.
 */
public final class GpuTimers {
    private static final int FRAMES = 8, MARKS = 32;

    private static boolean enabled, recording;
    private static long pool;
    private static final List<List<String>> names = new ArrayList<>();
    private static List<String> current;
    private static int slot;
    private static final Map<String, FrameStats> results = new LinkedHashMap<>();

    public static void enable() {
        if (enabled) return;
        try (MemoryStack stack = stackPush()) {
            VkQueryPoolCreateInfo info = VkQueryPoolCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO)
                    .queryType(VK_QUERY_TYPE_TIMESTAMP)
                    .queryCount(FRAMES * MARKS);
            LongBuffer p = stack.mallocLong(1);
            if (vkCreateQueryPool(Vulkan.getVkDevice(), info, null, p) != VK_SUCCESS)
                throw new IllegalStateException("Cannot create the timestamp query pool");
            pool = p.get(0);
        }
        for (int i = 0; i < FRAMES; i++) names.add(new ArrayList<>());
        enabled = true;
    }

    public static void destroy() {
        if (!enabled) return;
        vkDestroyQueryPool(Vulkan.getVkDevice(), pool, null);
        enabled = false;
        current = null;
    }

    /** Keep the results of frames from now on. */
    public static void startRecording() {
        results.clear();
        recording = true;
    }

    public static Map<String, FrameStats> stopRecording() {
        recording = false;
        return results;
    }

    /** First thing in the frame's command buffer, outside any render pass. The slot's last frame has finished. */
    public static void frameBegin(VkCommandBuffer cmd) {
        if (!enabled && Prof.on) enable();
        if (!enabled) return;
        slot = Renderer.getCurrentFrame();
        current = names.get(slot);
        read();
        current.clear();
        vkCmdResetQueryPool(cmd, pool, slot * MARKS, MARKS);
        write(cmd, "start");
    }

    public static void mark(String name) {
        if (!enabled || current == null || current.isEmpty()) return;
        write(Renderer.getCommandBuffer(), name);
    }

    public static void frameEnd(VkCommandBuffer cmd) {
        if (!enabled || current == null || current.isEmpty()) return;
        write(cmd, "rest");
        current = null;
    }

    private static void write(VkCommandBuffer cmd, String name) {
        if (current.size() >= MARKS) return;
        vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, pool, slot * MARKS + current.size());
        current.add(name);
    }

    private static void read() {
        int n = current.size();
        if (n < 2 || !(recording || Prof.on)) return;
        try (MemoryStack stack = stackPush()) {
            LongBuffer ticks = stack.mallocLong(n);
            if (vkGetQueryPoolResults(Vulkan.getVkDevice(), pool, slot * MARKS, n, ticks, Long.BYTES,
                    VK_QUERY_RESULT_64_BIT) != VK_SUCCESS) return;
            double msPerTick = DeviceManager.deviceProperties.limits().timestampPeriod() * 1e-6;
            Map<String, Double> frame = new LinkedHashMap<>();
            for (int i = 1; i < n; i++)
                frame.merge(current.get(i), (ticks.get(i) - ticks.get(i - 1)) * msPerTick, Double::sum);
            frame.put("total", (ticks.get(n - 1) - ticks.get(0)) * msPerTick);
            // the on-screen profiler: "sky" and "total" here are the raster's (the ray tracing has its own spans, AccelFrame)
            frame.forEach((k, v) -> Prof.add(k.equals("total") ? "gpu.raster" : k.equals("sky") ? "gpu.skyRaster" : "gpu." + k, v));
            if (recording) frame.forEach((k, v) -> results.computeIfAbsent(k, x -> new FrameStats()).add(v));
        }
    }
}
