package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.KHRDeferredHostOperations.VK_KHR_DEFERRED_HOST_OPERATIONS_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRRayQuery.VK_KHR_RAY_QUERY_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK10.vkEnumerateDeviceExtensionProperties;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * Whether this card can ray trace, and what to switch on if it can. Decided once, before the device is created,
 * from what the driver reports. Without it the game renders as plain VulkanMod and says so. docs/base.
 * Dev flag -Dhalcyon.rt.forceOff=true tests that fallback.
 */
public final class RtSupport {
    public static final List<String> EXTENSIONS = List.of(VK_KHR_ACCELERATION_STRUCTURE_EXTENSION_NAME,
            VK_KHR_RAY_QUERY_EXTENSION_NAME, VK_KHR_DEFERRED_HOST_OPERATIONS_EXTENSION_NAME);

    private static boolean enabled;
    private static String problem = "not checked yet";

    public static boolean enabled() {
        return enabled;
    }

    /** Why ray tracing is off, for the warning; null when it is on. */
    public static String problem() {
        return problem;
    }

    /** Extra usage for buffers that hold geometry, so acceleration structures can be built from them. */
    public static int geometryUsage() {
        return enabled ? VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT
                | VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR : 0;
    }

    static List<String> missing(Set<String> extensions, boolean accelerationStructure, boolean rayQuery,
                                boolean bufferDeviceAddress) {
        List<String> missing = new ArrayList<>();
        for (String e : EXTENSIONS)
            if (!extensions.contains(e)) missing.add(e);
        if (!accelerationStructure) missing.add("accelerationStructure");
        if (!rayQuery) missing.add("rayQuery");
        if (!bufferDeviceAddress) missing.add("bufferDeviceAddress");
        return missing;
    }

    public static void check(VkPhysicalDevice device) {
        if (Boolean.getBoolean("halcyon.rt.forceOff")) {
            off("turned off by -Dhalcyon.rt.forceOff");
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer count = stack.ints(0);
            vkEnumerateDeviceExtensionProperties(device, (String) null, count, null);
            Set<String> extensions = new HashSet<>();
            // Some drivers report hundreds: too big for the stack.
            try (VkExtensionProperties.Buffer list = VkExtensionProperties.malloc(count.get(0))) {
                vkEnumerateDeviceExtensionProperties(device, (String) null, count, list);
                list.forEach(p -> extensions.add(p.extensionNameString()));
            }

            var rayQuery = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).sType$Default();
            var structures = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).sType$Default()
                    .pNext(rayQuery.address());
            var core12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default().pNext(structures.address());
            var features = VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(core12.address());
            vkGetPhysicalDeviceFeatures2(device, features);

            List<String> missing = missing(extensions, structures.accelerationStructure(), rayQuery.rayQuery(),
                    core12.bufferDeviceAddress());
            if (missing.isEmpty()) {
                enabled = true;
                problem = null;
                Initializer.LOGGER.info("Halcyon: ray tracing on (ray queries)");
            } else {
                off("this graphics card or driver lacks " + String.join(", ", missing));
            }
        }
    }

    /** Puts the features in front of the create info's chain. Only when {@link #enabled()}. */
    public static void addFeatures(VkDeviceCreateInfo createInfo, MemoryStack stack) {
        var rayQuery = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).sType$Default().rayQuery(true)
                .pNext(createInfo.pNext());
        var structures = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).sType$Default()
                .accelerationStructure(true).pNext(rayQuery.address());
        var core12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default()
                .bufferDeviceAddress(true).pNext(structures.address());
        createInfo.pNext(core12.address());
    }

    private static void off(String why) {
        enabled = false;
        problem = why;
        Initializer.LOGGER.warn("Halcyon: ray tracing off, {}. Rendering as plain VulkanMod.", why);
    }
}
