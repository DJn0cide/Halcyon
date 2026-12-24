package net.vulkanmod.halcyon.prof;

import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.rt.AccelUtil;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.IntBuffer;
import java.util.*;

import static org.lwjgl.vulkan.AMDBufferMarker.*;
import static org.lwjgl.vulkan.EXTDeviceFault.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * When the graphics card is lost (VK_ERROR_DEVICE_LOST, Windows' "driver timeout"), says in the log and in the crash report what it was doing: the steps
 * of the frame that had begun and not ended (VK_AMD_buffer_marker), and what the driver itself reports, with the buffer a bad address lies in
 * (VK_EXT_device_fault). Uses whatever of the two the driver has; always on, because a crash cannot be asked to happen again.
 * Dev: -Dhalcyon.crashRecorder=false. docs/base.
 */
public final class CrashRecorder {
    private static final boolean OFF = "false".equals(System.getProperty("halcyon.crashRecorder"));
    private static final int MOST = 64, NAMED = 4096;

    private static boolean markers, faults;
    /** {buffer, allocation, pointer}: two numbers for each frame slot, the last step the card began and the last before which everything had ended. */
    private static long[] seen;
    private static String[][] names;
    private static int[] count;
    private static long[] frames;
    private static long frame;
    private static int slot;
    private static String told;

    private record Made(long end, String by, long bytes, long frame) {}
    /** Where buffers with an address lie or lay: a freed one stays until another takes its place, so late reads can be named, too. */
    private static final TreeMap<Long, Made> buffers = new TreeMap<>();
    private static final StackWalker WALKER = StackWalker.getInstance();

    private CrashRecorder() {}

    /** Before the device is created: what of it the driver has. Adds the extensions, and the feature to the create info's chain. */
    public static void choose(VkPhysicalDevice device, Set<String> extensions, VkDeviceCreateInfo info, MemoryStack stack) {
        if (OFF) return;
        IntBuffer n = stack.ints(0);
        vkEnumerateDeviceExtensionProperties(device, (String) null, n, null);
        Set<String> has = new HashSet<>();
        try (VkExtensionProperties.Buffer list = VkExtensionProperties.malloc(n.get(0))) {
            vkEnumerateDeviceExtensionProperties(device, (String) null, n, list);
            list.forEach(p -> has.add(p.extensionNameString()));
        }
        if (has.contains(VK_AMD_BUFFER_MARKER_EXTENSION_NAME)) {
            markers = true;
            extensions.add(VK_AMD_BUFFER_MARKER_EXTENSION_NAME);
        }
        if (has.contains(VK_EXT_DEVICE_FAULT_EXTENSION_NAME)) {
            var f = VkPhysicalDeviceFaultFeaturesEXT.calloc(stack).sType$Default();
            vkGetPhysicalDeviceFeatures2(device, VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(f.address()));
            if (f.deviceFault()) {
                faults = true;
                extensions.add(VK_EXT_DEVICE_FAULT_EXTENSION_NAME);
                info.pNext(VkPhysicalDeviceFaultFeaturesEXT.calloc(stack).sType$Default().deviceFault(true).pNext(info.pNext()).address());
            }
        }
        Initializer.LOGGER.info("Halcyon: crash recorder: steps of the frame {}, the driver's report {}", markers ? "on" : "not supported", faults ? "on" : "not supported");
    }

    /** A command buffer of the frame begins; the one before it in this slot has ended. */
    public static void begin(VkCommandBuffer cb) {
        if (!markers) return;
        if (seen == null) {
            int slots = Math.max(1, Renderer.getFramesNum());
            seen = AccelUtil.createReadback(Vulkan.getAllocator(), slots * 8L, VK_BUFFER_USAGE_TRANSFER_DST_BIT);
            names = new String[slots][MOST + 1];
            count = new int[slots];
            frames = new long[slots];
        }
        slot = Renderer.getCurrentFrame();
        count[slot] = 0;
        frames[slot] = ++frame;
        MemoryUtil.memPutLong(seen[2] + slot * 8L, 0);
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), seen[1], slot * 8L, 8);
        step(cb, "start of the frame");
    }

    /** From here on the frame does this. */
    public static void step(VkCommandBuffer cb, String name) {
        if (seen == null || count[slot] == MOST) return;
        int n = ++count[slot];
        names[slot][n] = name;
        vkCmdWriteBufferMarkerAMD(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, seen[0], slot * 8L, n);
        vkCmdWriteBufferMarkerAMD(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, seen[0], slot * 8L + 4, n);
    }

    /** A buffer shaders may read through its address: by its maker's name. */
    public static void made(VkDevice device, long buffer, long bytes, int usage) {
        if (!faults || (usage & VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT) == 0) return;
        String by = WALKER.walk(s -> s.map(StackWalker.StackFrame::getClassName).filter(c -> !c.endsWith(".CrashRecorder") && !c.endsWith(".AccelUtil") && !c.contains(".memory."))
                .findFirst().orElse("?"));
        long at = AccelUtil.bufferAddress(device, buffer);
        synchronized (buffers) {
            Map.Entry<Long, Made> before = buffers.lowerEntry(at);
            if (before != null && before.getValue().end > at) buffers.remove(before.getKey());
            buffers.subMap(at, at + Math.max(bytes, 1)).clear();
            if (buffers.size() >= NAMED) {            // the oldest goes
                Long oldest = null;
                long f = Long.MAX_VALUE;
                for (var e : buffers.entrySet()) if (e.getValue().frame < f) { f = e.getValue().frame; oldest = e.getKey(); }
                buffers.remove(oldest);
            }
            buffers.put(at, new Made(at + bytes, by.substring(by.lastIndexOf('.') + 1), bytes, frame));
        }
    }

    /** Something failed with this result: for the exception's text, empty unless the card was lost. The long version goes to the log, once. */
    public static String lost(int result) {
        if (result != VK_ERROR_DEVICE_LOST) return "";
        if (told != null) return told;
        told = "";                                   // whatever goes wrong below, the first error is the one to show
        try {
            List<String> lines = new ArrayList<>();
            String doing = steps(lines), fault = fault(lines);
            if (!markers && !faults) lines.add(OFF ? "the crash recorder is switched off" : "this driver supports neither VK_AMD_buffer_marker nor VK_EXT_device_fault");
            Initializer.LOGGER.error("Halcyon: the graphics card was lost.\n  {}", String.join("\n  ", lines));
            told = " (the graphics card was busy with: " + (doing.isEmpty() ? "unknown" : doing) + (fault.isEmpty() ? "" : "; " + fault) + ")";
        } catch (Throwable t) {
            Initializer.LOGGER.error("Halcyon: the crash recorder itself failed", t);
        }
        return told;
    }

    /** Oldest frame first: the first that has not ended holds the cause, the ones after it only waited. */
    private static String steps(List<String> lines) {
        if (seen == null) return "";
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), seen[1], 0, VK_WHOLE_SIZE);
        Integer[] order = new Integer[count.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, Comparator.comparingLong(i -> frames[i]));
        String doing = "";
        for (int s : order) {
            if (count[s] == 0) continue;
            int begun = Math.min(MemoryUtil.memGetInt(seen[2] + s * 8L), count[s]), ended = Math.min(MemoryUtil.memGetInt(seen[2] + s * 8L + 4), count[s]);
            String which = "frame " + frames[s] + ": ";
            if (begun <= 0) { lines.add(which + "not begun"); continue; }
            if (ended == count[s]) { lines.add(which + "ended"); continue; }
            String busy = String.join(", ", Arrays.asList(names[s]).subList(Math.max(ended, 1), Math.max(begun, 1) + 1));
            lines.add(which + "busy with " + busy + " (step " + Math.max(ended, 1) + " to " + begun + " of " + count[s] + ")");
            if (doing.isEmpty()) doing = busy;
        }
        return doing;
    }

    private static String fault(List<String> lines) {
        if (!faults) return "";
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDevice device = Vulkan.getVkDevice();
            var counts = VkDeviceFaultCountsEXT.calloc(stack).sType$Default();
            int r = vkGetDeviceFaultInfoEXT(device, counts, null);
            if (r < 0) { lines.add("the driver's report could not be read: " + r); return ""; }
            int addresses = Math.min(counts.addressInfoCount(), 32), vendors = Math.min(counts.vendorInfoCount(), 32);
            counts.addressInfoCount(addresses).vendorInfoCount(vendors).vendorBinarySize(0);
            var info = VkDeviceFaultInfoEXT.calloc(stack).sType$Default();
            try (var a = VkDeviceFaultAddressInfoEXT.calloc(Math.max(addresses, 1)); var v = VkDeviceFaultVendorInfoEXT.calloc(Math.max(vendors, 1))) {
                if (addresses > 0) info.pAddressInfos(a.get(0));
                if (vendors > 0) info.pVendorInfos(v.get(0));
                r = vkGetDeviceFaultInfoEXT(device, counts, info);
                if (r < 0) { lines.add("the driver's report could not be read: " + r); return ""; }
                lines.add("the driver says: " + (info.descriptionString().isBlank() ? "nothing" : info.descriptionString()));
                String first = "";
                for (int i = 0; i < Math.min(addresses, counts.addressInfoCount()); i++) {
                    var f = a.get(i);
                    if (f.addressType() == VK_DEVICE_FAULT_ADDRESS_TYPE_NONE_EXT) continue;
                    String line = what(f.addressType()) + " at 0x" + Long.toHexString(f.reportedAddress()) + ", " + where(f.reportedAddress(), f.addressPrecision());
                    lines.add(line);
                    if (first.isEmpty()) first = line;
                }
                for (int i = 0; i < Math.min(vendors, counts.vendorInfoCount()); i++)
                    lines.add("the driver adds: " + v.get(i).descriptionString() + " (code 0x" + Long.toHexString(v.get(i).vendorFaultCode()) + ", data 0x" + Long.toHexString(v.get(i).vendorFaultData()) + ")");
                return first;
            }
        }
    }

    private static String what(int type) {
        return switch (type) {
            case VK_DEVICE_FAULT_ADDRESS_TYPE_READ_INVALID_EXT -> "bad read";
            case VK_DEVICE_FAULT_ADDRESS_TYPE_WRITE_INVALID_EXT -> "bad write";
            case VK_DEVICE_FAULT_ADDRESS_TYPE_EXECUTE_INVALID_EXT -> "bad execution";
            default -> "shader stopped";
        };
    }

    /** The address is known up to {@code precision} bytes, a power of two. */
    private static String where(long address, long precision) {
        long from = address & -Math.max(precision, 1), to = from + Math.max(precision, 1);
        synchronized (buffers) {
            var e = buffers.lowerEntry(to);
            if (e == null) return "below every buffer";
            Made m = e.getValue();
            String it = m.by + "'s " + m.bytes + " bytes (made in frame " + m.frame + ")";
            return m.end > from ? "in or once in " + it : from - m.end < 1 << 28 ? (from - m.end) + " bytes behind the end of " + it : "far from every buffer: a wrong address, not a wrong index";
        }
    }

    public static void destroy() {
        if (seen != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), seen[0], seen[1]);
        seen = null;
    }
}
