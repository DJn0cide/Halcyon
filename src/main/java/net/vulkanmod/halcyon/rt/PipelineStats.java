package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.IntBuffer;

import static org.lwjgl.vulkan.KHRPipelineExecutableProperties.*;

/**
 * Dev tool (-Dhalcyon.rt.pipelineStats=true, the card must list VK_KHR_pipeline_executable_properties): asks the driver for the compiler's
 * numbers of each compute pipeline when it is created (registers, scratch memory = spills, LDS, occupancy) and writes them to the log as
 * "Halcyon pipeline <name>: <statistic> = <value>". Off by default: nothing is requested and the extension is not enabled.
 */
final class PipelineStats {
    private PipelineStats() {}

    static boolean on() { return RtSupport.statsEnabled(); }

    /** Pipeline create flags: ask the driver to keep its statistics. */
    static int flags() { return on() ? VK_PIPELINE_CREATE_CAPTURE_STATISTICS_BIT_KHR : 0; }

    /** Logs the statistics of a pipeline made with {@link #flags()}. */
    static void report(String what, long pipeline) {
        if (!on()) return;
        VkDevice dev = Vulkan.getVkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var info = VkPipelineInfoKHR.calloc(stack).sType$Default().pipeline(pipeline);
            IntBuffer n = stack.ints(0);
            vkGetPipelineExecutablePropertiesKHR(dev, info, n, null);
            var props = VkPipelineExecutablePropertiesKHR.calloc(n.get(0), stack);
            for (int i = 0; i < props.capacity(); i++) props.get(i).sType$Default();
            vkGetPipelineExecutablePropertiesKHR(dev, info, n, props);
            for (int e = 0; e < n.get(0); e++) {
                var ex = VkPipelineExecutableInfoKHR.calloc(stack).sType$Default().pipeline(pipeline).executableIndex(e);
                IntBuffer sc = stack.ints(0);
                vkGetPipelineExecutableStatisticsKHR(dev, ex, sc, null);
                var st = VkPipelineExecutableStatisticKHR.calloc(sc.get(0), stack);
                for (int i = 0; i < st.capacity(); i++) st.get(i).sType$Default();
                vkGetPipelineExecutableStatisticsKHR(dev, ex, sc, st);
                for (int i = 0; i < sc.get(0); i++) {
                    var s = st.get(i);
                    var v = s.value();
                    String val = switch (s.format()) {
                        case VK_PIPELINE_EXECUTABLE_STATISTIC_FORMAT_BOOL32_KHR -> Boolean.toString(v.b32());
                        case VK_PIPELINE_EXECUTABLE_STATISTIC_FORMAT_INT64_KHR -> Long.toString(v.i64());
                        case VK_PIPELINE_EXECUTABLE_STATISTIC_FORMAT_UINT64_KHR -> Long.toUnsignedString(v.u64());
                        default -> Double.toString(v.f64());
                    };
                    Initializer.LOGGER.info("Halcyon pipeline {} [{}]: {} = {}", what, props.get(e).nameString(), s.nameString(), val);
                }
            }
        }
    }
}
