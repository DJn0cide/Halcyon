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
import static org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_COMPUTE_BIT;
import static org.lwjgl.vulkan.VK11.VK_SUBGROUP_FEATURE_ARITHMETIC_BIT;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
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

    /** On unless -Dhalcyon.rt.accel=false (also asked before the game's classes are loaded: MixinPlugin). */
    public static boolean wanted() { return !"false".equals(System.getProperty("halcyon.rt.accel")); }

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

    private static boolean fsrFeatures;
    private static String fsrProblem = "ray tracing is off";
    /** FSR's shaders need shaderInt16 and VK_KHR_compute_shader_derivatives (computeDerivativeGroupLinear) on the device. */
    public static final String DERIVATIVES = "VK_KHR_compute_shader_derivatives";

    /** -Dhalcyon.rt.pipelineStats: the compiler's register and spill numbers of every compute pipeline in the log ({@link PipelineStats}). */
    public static final String EXEC = "VK_KHR_pipeline_executable_properties";
    private static boolean stats;
    public static boolean statsEnabled() { return stats; }

    private static boolean mlFeatures;
    private static String mlProblem = "ray tracing is off";
    public static final String COOP = "VK_KHR_cooperative_matrix", FLOAT8 = "VK_EXT_shader_float8", SUBGROUP = "VK_EXT_subgroup_size_control";
    /** VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SHADER_FLOAT8_FEATURES_EXT (no LWJGL class yet): sType, pNext, shaderFloat8 @16, shaderFloat8CooperativeMatrix @20. */
    private static final int FLOAT8_STYPE = 1000567000;
    /** What this card has, for DLSS ({@link SlRuntime#addToDevice}). */
    private static Set<String> cardExtensions = Set.of(), cardFeatures12 = Set.of();
    private static boolean vmmDeviceScope, variablePointersSB, variablePointers;

    /** True when the card has what FSR 4.1's machine-learning shaders declare (cooperative matrix, float8, 16-bit storage, subgroup control...). */
    public static boolean mlFeatures() { return mlFeatures; }

    /** Why FSR 4.1 ML cannot run on this device, or null. */
    public static String mlProblem() { return mlFeatures ? null : mlProblem; }

    /** Device extensions the ML build asks for. */
    public static java.util.List<String> mlExtensions() { return java.util.List.of(COOP, FLOAT8, SUBGROUP); }

    /** The Vulkan 1.1 features the ML shaders declare (16-bit storage, variable pointers); DeviceManager owns that struct. */
    public static void addMlCore11(VkPhysicalDeviceVulkan11Features v11) {
        v11.storageBuffer16BitAccess(true);
        if (variablePointersSB) { v11.variablePointersStorageBuffer(true).variablePointers(variablePointers); }
    }

    /** True when the card has what AMD's FSR shaders declare, so the device was created with it. */
    public static boolean fsrFeatures() { return fsrFeatures; }

    /** Why FSR cannot run on this device, or null. */
    public static String fsrProblem() { return fsrFeatures ? null : fsrProblem; }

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

            stats = Boolean.getBoolean("halcyon.rt.pipelineStats") && extensions.contains(EXEC);
            // the KHR and NV compute derivative feature structs are identical in layout and sType (1000201000)
            var deriv = VkPhysicalDeviceComputeShaderDerivativesFeaturesNV.calloc(stack).sType$Default();
            // FSR 4.1 ML probes: chained only for extensions the card lists
            var v11 = VkPhysicalDeviceVulkan11Features.calloc(stack).sType$Default();
            long mlTail = v11.address();
            VkPhysicalDeviceSubgroupSizeControlFeaturesEXT sg = null;
            if (extensions.contains(SUBGROUP)) { sg = VkPhysicalDeviceSubgroupSizeControlFeaturesEXT.calloc(stack).sType$Default().pNext(mlTail); mlTail = sg.address(); }
            java.nio.ByteBuffer f8 = null;
            if (extensions.contains(FLOAT8)) { f8 = stack.calloc(24); f8.putInt(0, FLOAT8_STYPE); f8.putLong(8, mlTail); mlTail = org.lwjgl.system.MemoryUtil.memAddress(f8); }
            VkPhysicalDeviceCooperativeMatrixFeaturesKHR coop = null;
            if (extensions.contains(COOP)) { coop = VkPhysicalDeviceCooperativeMatrixFeaturesKHR.calloc(stack).sType$Default().pNext(mlTail); mlTail = coop.address(); }
            deriv.pNext(mlTail);
            var rayQuery = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).sType$Default().pNext(deriv.address());
            var structures = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).sType$Default()
                    .pNext(rayQuery.address());
            var core12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default().pNext(structures.address());
            var features = VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(core12.address());
            vkGetPhysicalDeviceFeatures2(device, features);

            cardExtensions = extensions;
            cardFeatures12 = new HashSet<>();
            if (core12.timelineSemaphore()) cardFeatures12.add("timelineSemaphore");
            if (core12.descriptorIndexing()) cardFeatures12.add("descriptorIndexing");
            if (core12.bufferDeviceAddress()) cardFeatures12.add("bufferDeviceAddress");
            List<String> missing = missing(extensions, structures.accelerationStructure(), rayQuery.rayQuery(),
                    core12.bufferDeviceAddress());
            if (!extensions.contains(DERIVATIVES)) fsrProblem = "this graphics card or driver lacks " + DERIVATIVES;
            else if (!features.features().shaderInt16()) fsrProblem = "this graphics card lacks shaderInt16";
            else if (!deriv.computeDerivativeGroupLinear()) fsrProblem = "this graphics card lacks computeDerivativeGroupLinear";
            else fsrFeatures = true;
            if (coop == null) mlProblem = "this graphics card or driver lacks " + COOP;
            else if (f8 == null) mlProblem = "this graphics card or driver lacks " + FLOAT8;
            else if (!coop.cooperativeMatrix()) mlProblem = "this graphics card lacks cooperativeMatrix";
            else if (f8.getInt(16) == 0 || f8.getInt(20) == 0) mlProblem = "this graphics card lacks shaderFloat8 with cooperative matrices";
            else if (sg == null || !sg.subgroupSizeControl() || !sg.computeFullSubgroups()) mlProblem = "this graphics card lacks subgroup size control";
            else if (!v11.storageBuffer16BitAccess()) mlProblem = "this graphics card lacks 16-bit storage buffers";
            else if (!core12.shaderFloat16() || !core12.shaderInt8()) mlProblem = "this graphics card lacks 16-bit float or 8-bit int shader arithmetic";
            else if (!core12.descriptorBindingPartiallyBound() || !core12.vulkanMemoryModel()) mlProblem = "this graphics card lacks partially bound descriptors or the Vulkan memory model";
            else if (!features.features().shaderStorageImageWriteWithoutFormat()) mlProblem = "this graphics card lacks shaderStorageImageWriteWithoutFormat";
            else if (!fsrFeatures) mlProblem = fsrProblem;
            else { mlFeatures = true; vmmDeviceScope = core12.vulkanMemoryModelDeviceScope(); variablePointersSB = v11.variablePointersStorageBuffer(); variablePointers = v11.variablePointers(); }
            if (!core12.shaderSampledImageArrayNonUniformIndexing()) {   // the textures of mobs: every card with ray queries has it
                missing = new java.util.ArrayList<>(missing);
                missing.add("shaderSampledImageArrayNonUniformIndexing");
            }
            var subgroup = VkPhysicalDeviceSubgroupProperties.calloc(stack).sType$Default();   // the denoiser sums its tiles with them: every card with ray queries can
            vkGetPhysicalDeviceProperties2(device, VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(subgroup.address()));
            if ((subgroup.supportedStages() & VK_SHADER_STAGE_COMPUTE_BIT) == 0 || (subgroup.supportedOperations() & VK_SUBGROUP_FEATURE_ARITHMETIC_BIT) == 0) {
                missing = new java.util.ArrayList<>(missing);
                missing.add("subgroup arithmetic");
            }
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
    public static void addFeatures(VkDeviceCreateInfo createInfo, Set<String> extensions, MemoryStack stack) {
        var rayQuery = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).sType$Default().rayQuery(true)
                .pNext(createInfo.pNext());
        var structures = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).sType$Default()
                .accelerationStructure(true).pNext(rayQuery.address());
        var core12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default()
                .bufferDeviceAddress(true).shaderSampledImageArrayNonUniformIndexing(true).pNext(structures.address());
        long tail = core12.pNext();
        if (fsrFeatures) {
            var deriv = VkPhysicalDeviceComputeShaderDerivativesFeaturesNV.calloc(stack).sType$Default().computeDerivativeGroupLinear(true).pNext(tail);
            tail = deriv.address();
        }
        if (mlFeatures) {
            core12.shaderFloat16(true).shaderInt8(true).descriptorBindingPartiallyBound(true).vulkanMemoryModel(true)
                    .vulkanMemoryModelDeviceScope(vmmDeviceScope);
            var sg = VkPhysicalDeviceSubgroupSizeControlFeaturesEXT.calloc(stack).sType$Default().subgroupSizeControl(true).computeFullSubgroups(true).pNext(tail);
            java.nio.ByteBuffer f8 = stack.calloc(24);
            f8.putInt(0, FLOAT8_STYPE).putLong(8, sg.address()).putInt(16, 1).putInt(20, 1);
            var coop = VkPhysicalDeviceCooperativeMatrixFeaturesKHR.calloc(stack).sType$Default().cooperativeMatrix(true).pNext(org.lwjgl.system.MemoryUtil.memAddress(f8));
            tail = coop.address();
        }
        if (stats) {
            var exec = VkPhysicalDevicePipelineExecutablePropertiesFeaturesKHR.calloc(stack).sType$Default().pipelineExecutableInfo(true).pNext(tail);
            tail = exec.address();
        }
        tail = SlRuntime.addToDevice(net.vulkanmod.vulkan.device.DeviceManager.physicalDevice, cardExtensions, cardFeatures12, extensions, core12, tail, stack);
        if (FfxFrameGen.hasQueues() && cardFeatures12.contains("timelineSemaphore")) core12.timelineSemaphore(true);   // AMD's presenter
        core12.pNext(tail);
        createInfo.pNext(core12.address());
    }

    private static void off(String why) {
        enabled = false;
        problem = why;
        Initializer.LOGGER.warn("Halcyon: ray tracing off, {}. Rendering as plain VulkanMod.", why);
    }
}
