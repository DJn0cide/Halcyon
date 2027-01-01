package net.vulkanmod.halcyon.rt;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.*;
import org.lwjgl.system.windows.WindowsLibrary;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.lwjgl.system.MemoryUtil.*;

/**
 * NVIDIA's Streamline, the way to DLSS (docs/plans/M4/dlss.md), loaded from files the PLAYER supplies: Halcyon ships and downloads none of it. Without
 * the files nothing here does anything. With them Streamline starts before Vulkan does, says which extensions and features DLSS wants, and Halcyon
 * makes its device with those if the card has them. Whether DLSS runs is Streamline's answer, never the card's maker. Struct layouts: sl_core_types.h,
 * sl_core_api.h, sl_consts.h, sl_helpers_vk.h of Streamline 2.14.16. Every struct starts with {next, GUID, version}, 32 bytes.
 */
public final class SlRuntime {
    static final String INTERPOSER = "sl.interposer.dll";
    /** DLSS needs the first three files, Ray Reconstruction the last two as well. */
    static final List<String> FILES = List.of(INTERPOSER, "sl.common.dll", "sl.dlss.dll", "nvngx_dlss.dll"), RR_FILES = List.of("sl.dlss_d.dll", "nvngx_dlssd.dll");
    static final int DLSS = 0, DLSS_RR = 1001;
    private static final long SDK_VERSION = 2L << 48 | 14L << 32 | 16L << 16 | 0xfedcL;
    /** Halcyon's own project id for NVIDIA's runtime: any fixed GUID. */
    private static final String PROJECT = "6d0f3b52-8c1e-4a77-9a5b-2f6f0c7e41d3";
    private static final String[] RESULTS = {"ok", "file error", "the NVIDIA driver is too old", "Windows is too old", "hardware GPU scheduling is off in Windows", "device not created",
            "no graphics card it supports was found", "this graphics card is not supported", "its DLSS files are missing", "Vulkan error", "DXGI error", "D3D error", "NRD error", "NVAPI error",
            "Reflex error", "NVIDIA's NGX failed", "JSON error", "missing proxy", "missing resource state", "invalid integration", "missing input", "not initialized", "compute failed",
            "init not called", "exception", "invalid parameter", "missing constants", "constants set twice", "missing or invalid API", "common constants missing", "unsupported interface",
            "feature missing", "feature not supported", "feature hooks missing", "feature failed to load", "wrong feature priority", "feature dependency missing", "invalid feature manager state",
            "invalid state", "out of video memory"};

    private static boolean started, failed, deviceMade;
    private static String problem = "not checked yet";
    private static final Map<Integer, String> unsupported = new HashMap<>();   // by feature; absent: it runs
    private static final Set<String> deviceExtensions = new LinkedHashSet<>(List.of("VK_KHR_push_descriptor")),
            features12 = new LinkedHashSet<>(List.of("timelineSemaphore", "descriptorIndexing", "bufferDeviceAddress")),   // Streamline's own wishes
            features13 = new LinkedHashSet<>();
    private static String where = "";
    private static SharedLibrary lib;
    private static LogCallback log;   // kept: Streamline calls it as long as it lives
    private static long fnToken, fnConstants, fnTag, fnEvaluate, fnFree, fnFunction;
    private static long fnPresent, fnAcquire, fnCreateSwap, fnDestroySwap, fnSwapImages;

    private SlRuntime() {}

    static Path[] searchDirs() {
        String p = System.getProperty("halcyon.dlss.dir");
        Path game = Path.of("halcyon", "dlss").toAbsolutePath();
        return p == null || p.isBlank() ? new Path[]{game} : new Path[]{Path.of(p).toAbsolutePath(), game};
    }

    /** At startup: the folders for AMD's and NVIDIA's files, empty, so that players see where the files go. Both are Windows libraries: no folders elsewhere. */
    public static void makeFolders() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        for (Path[] dirs : new Path[][]{FfxRuntime.searchDirs(), searchDirs()}) {
            Path dir = dirs[dirs.length - 1];
            try { Files.createDirectories(dir); }
            catch (java.io.IOException e) { net.vulkanmod.Initializer.LOGGER.warn("Halcyon: could not make the folder {}: {}", dir, e.toString()); }
        }
    }

    /** Where the files should go, for the tooltip. */
    static String hint() { return searchDirs()[searchDirs().length - 1].toString(); }

    /** Why this feature cannot run, or null. */
    static String problem(int feature) {
        if (!started || failed) return problem;
        if (!deviceMade) return "the graphics device was made without it";
        return unsupported.get(feature);
    }

    static boolean active() { return started && !failed && deviceMade && unsupported.size() < 2; }

    static String describe(int result) { return result >= 0 && result < RESULTS.length ? RESULTS[result] : "error " + result; }

    // ---- structs

    /** A zeroed struct with its header: the GUID as {data1, data2 << 16 | data3 (as Windows writes them), the last 8 bytes in order}. */
    static ByteBuffer struct(MemoryStack stack, int bytes, int version, int d1, int d2, int d3, long d4) {
        ByteBuffer b = stack.calloc(8, bytes);
        b.putInt(8, d1).putShort(12, (short) d2).putShort(14, (short) d3);
        for (int i = 0; i < 8; i++) b.put(16 + i, (byte) (d4 >>> (56 - 8 * i)));
        return b.putLong(24, version);
    }

    // ---- start: before the Vulkan instance

    /** Starts Streamline when the player supplied its files. Called before the Vulkan instance is made. */
    public static void start() {
        Path dir = null;
        for (Path d : searchDirs()) if (FILES.stream().allMatch(f -> Files.isRegularFile(d.resolve(f)))) { dir = d; break; }
        if (dir == null) {
            problem = "NVIDIA's files are not installed: put " + String.join(", ", FILES) + " (and for Ray Reconstruction " + String.join(", ", RR_FILES) + ") into " + hint();
            return;
        }
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) { problem = "DLSS is a Windows library"; return; }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            lib = new WindowsLibrary(dir.resolve(INTERPOSER).toString());
            long init = lib.getFunctionAddress("slInit");
            fnToken = lib.getFunctionAddress("slGetNewFrameToken");
            fnConstants = lib.getFunctionAddress("slSetConstants");
            fnTag = lib.getFunctionAddress("slSetTagForFrame");
            fnEvaluate = lib.getFunctionAddress("slEvaluateFeature");
            fnFree = lib.getFunctionAddress("slFreeResources");
            fnFunction = lib.getFunctionAddress("slGetFeatureFunction");
            if (init == 0 || fnToken == 0 || fnConstants == 0 || fnTag == 0 || fnEvaluate == 0 || fnFree == 0 || fnFunction == 0) {
                problem = "these Streamline files are too old: version 2.14 or newer is needed";
                return;
            }
            Path from = dir;
            boolean rr = RR_FILES.stream().allMatch(f -> Files.isRegularFile(from.resolve(f)));
            if (!rr) unsupported.put(DLSS_RR, "NVIDIA's files for it are not installed: put " + String.join(", ", RR_FILES) + " into " + dir);
            log = new LogCallback();
            ByteBuffer p = struct(stack, 144, 1, 0x1ca10965, 0xbf8e, 0x432b, 0x8da16716d879fb14L);   // Preferences
            p.putInt(36, Boolean.getBoolean("halcyon.dlss.verbose") ? 2 : 1);
            p.putLong(40, memAddress(stack.pointers(memAddress(stack.UTF16(dir.toString()))))).putInt(48, 1);
            p.putLong(80, log.address());
            p.putLong(88, 1 | 4 | 128);   // we restore the command buffer's state; hooks by hand; tags by frame. No downloads.
            p.putLong(96, memAddress(rr ? stack.ints(DLSS, DLSS_RR) : stack.ints(DLSS))).putInt(104, rr ? 2 : 1);
            p.putLong(120, memAddress(stack.UTF8("1.0"))).putLong(128, memAddress(stack.UTF8(PROJECT))).putInt(136, 2);
            int rc = JNI.callPJI(memAddress(p), SDK_VERSION, init);
            if (rc != 0) { problem = "Streamline did not start: " + describe(rc); return; }
            started = true;
            where = dir.toString();
            System.out.println("[Halcyon] Streamline (DLSS) started from " + where);
        } catch (Throwable t) {
            problem = "NVIDIA's files did not load: " + t.getMessage();
        }
    }

    private static final class LogCallback extends Callback implements CallbackI {
        private static final org.lwjgl.system.libffi.FFICIF CIF = APIUtil.apiCreateCIF(org.lwjgl.system.libffi.LibFFI.FFI_DEFAULT_ABI,
                org.lwjgl.system.libffi.LibFFI.ffi_type_void, org.lwjgl.system.libffi.LibFFI.ffi_type_uint32, org.lwjgl.system.libffi.LibFFI.ffi_type_pointer);

        LogCallback() { super(CIF); }
        @Override public org.lwjgl.system.libffi.FFICIF getCallInterface() { return CIF; }
        @Override public long address() { return super.address(); }

        @Override public void callback(long ret, long args) {
            int type = memGetInt(memGetAddress(args));
            String text = memUTF8Safe(memGetAddress(memGetAddress(args + Pointer.POINTER_SIZE)));
            if (text != null && (type > 0 || Boolean.getBoolean("halcyon.dlss.verbose"))) System.out.println("[Streamline] " + text.strip());
        }
    }

    /** Asks what the features want of Vulkan; adds the instance extensions to {@code wanted} when the driver has them. Called before the instance is made. */
    public static void instanceExtensions(Set<String> wanted) {
        if (!started) return;
        Set<String> available = new HashSet<>();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer n = stack.ints(0);
            VK10.vkEnumerateInstanceExtensionProperties((String) null, n, null);
            try (var list = VkExtensionProperties.malloc(n.get(0))) {
                VK10.vkEnumerateInstanceExtensionProperties((String) null, n, list);
                list.forEach(e -> available.add(e.extensionNameString()));
            }
            long fn = lib.getFunctionAddress("slGetFeatureRequirements");
            for (int feature : new int[]{DLSS, DLSS_RR}) {
                if (unsupported.containsKey(feature)) continue;
                ByteBuffer r = struct(stack, 184, 2, 0x66714097, 0xac6d, 0x4bc6, 0x89151e0f55a6b61fL);   // FeatureRequirements
                int rc = JNI.callPPI(feature, memAddress(r), fn);
                if (rc != 0) { unsupported.put(feature, why(rc, r)); continue; }
                if (r.getInt(104) + r.getInt(108) + r.getInt(176) > 0) { unsupported.put(feature, "it wants a graphics queue of its own"); continue; }
                Set<String> inst = names(r, 128, 136);
                inst.removeAll(available);
                if (!inst.isEmpty()) { unsupported.put(feature, "the driver lacks " + String.join(", ", inst)); continue; }
                wanted.addAll(names(r, 128, 136));
                deviceExtensions.addAll(names(r, 112, 120));
                features12.addAll(names(r, 144, 152));
                features13.addAll(names(r, 160, 168));
            }
        } catch (Throwable t) { fail(t); }
    }

    private static String why(int rc, ByteBuffer r) {
        String s = describe(rc);
        return rc == 2 ? s + ": version " + r.getInt(92) + "." + r.getInt(96) + " is needed" : s;
    }

    private static Set<String> names(ByteBuffer r, int count, int list) {
        Set<String> out = new LinkedHashSet<>();
        long at = r.getLong(list);
        for (int i = 0; i < r.getInt(count) && at != 0; i++) out.add(memUTF8(memGetAddress(at + 8L * i)));
        return out;
    }

    private static void fail(Throwable t) {
        failed = true;
        problem = "Streamline failed: " + t.getMessage();
        System.out.println("[Halcyon] " + problem);
    }

    // ---- the device

    /**
     * Adds what DLSS wants to the device about to be made ({@code extensions}, and {@code core12}, the struct already in its chain); drops DLSS when
     * the card lacks any of it ({@code available}: its extensions, {@code has}: the names of the Vulkan 1.2 features DLSS may ask for).
     */
    static void addToDevice(Set<String> available, Set<String> has, Set<String> extensions, VkPhysicalDeviceVulkan12Features core12) {
        if (!started || failed || unsupported.size() > 1) return;
        List<String> missing = new ArrayList<>();
        for (String e : deviceExtensions) if (!available.contains(e)) missing.add(e);
        for (String f : features12) if (!has.contains(f)) missing.add(f);
        missing.addAll(features13);   // DLSS asks for none so far
        if (!missing.isEmpty()) {
            unsupported.put(DLSS, "this graphics card or driver lacks " + String.join(", ", missing));
            unsupported.put(DLSS_RR, unsupported.get(DLSS));
            return;
        }
        for (String e : deviceExtensions) {
            if (e.equals("VK_EXT_buffer_device_address")) continue;   // Vulkan 1.2's own is on; the two exclude each other
            extensions.add(e);
        }
        core12.timelineSemaphore(features12.contains("timelineSemaphore")).descriptorIndexing(features12.contains("descriptorIndexing"));   // bufferDeviceAddress is on already
    }

    /** Hands the finished device over and asks which features run on it. Called right after the device and before the swapchain. */
    public static void deviceReady(VkInstance instance, VkDevice device, int graphicsFamily, int computeFamily) {
        if (!started || failed || unsupported.size() > 1) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer v = struct(stack, 96, 3, 0x0eed6fd5, 0x82cd, 0x43a9, 0xbdb547a5ba2f45d6L);   // VulkanInfo; DLSS makes no queue, so ours are named
            v.putLong(32, device.address()).putLong(40, instance.address()).putLong(48, device.getPhysicalDevice().address());
            v.putInt(60, computeFamily).putInt(68, graphicsFamily);
            int rc = JNI.callPI(memAddress(v), lib.getFunctionAddress("slSetVulkanInfo"));
            if (rc != 0) throw new IllegalStateException(describe(rc));
            ByteBuffer a = struct(stack, 56, 1, 0x0677315f, 0xa746, 0x4492, 0x9f42cb6142c9c3d4L);   // AdapterInfo
            a.putLong(48, device.getPhysicalDevice().address());
            long fn = lib.getFunctionAddress("slIsFeatureSupported");
            for (int feature : new int[]{DLSS, DLSS_RR}) {
                if (unsupported.containsKey(feature)) continue;
                rc = JNI.callPPI(feature, memAddress(a), fn);
                if (rc != 0) unsupported.put(feature, describe(rc));
            }
            deviceMade = true;
            if (!active()) return;
            // Streamline watches frames go by through these; the rest of Vulkan stays direct
            long get = lib.getFunctionAddress("vkGetDeviceProcAddr");
            fnPresent = proxy(stack, device, get, "vkQueuePresentKHR");
            fnAcquire = proxy(stack, device, get, "vkAcquireNextImageKHR");
            fnCreateSwap = proxy(stack, device, get, "vkCreateSwapchainKHR");
            fnDestroySwap = proxy(stack, device, get, "vkDestroySwapchainKHR");
            fnSwapImages = proxy(stack, device, get, "vkGetSwapchainImagesKHR");
        } catch (Throwable t) {
            fail(t);
            fnPresent = fnAcquire = fnCreateSwap = fnDestroySwap = fnSwapImages = 0;
        }
        System.out.println("[Halcyon] DLSS: " + (problem(DLSS) == null ? "available" : problem(DLSS)) + "; Ray Reconstruction: " + (problem(DLSS_RR) == null ? "available" : problem(DLSS_RR)));
    }

    private static long proxy(MemoryStack stack, VkDevice device, long get, String name) {
        long f = JNI.callPPP(device.address(), memAddress(stack.ASCII(name)), get);
        if (f == 0) throw new IllegalStateException("no proxy for " + name);
        return f;
    }

    // ---- the swapchain calls: AMD's presenter while it generates frames, Streamline's when DLSS is available, plain Vulkan otherwise

    public static int present(VkQueue queue, VkPresentInfoKHR info) {
        if (FfxFrameGen.attached()) return FfxFrameGen.present(queue, info);
        return fnPresent == 0 ? KHRSwapchain.vkQueuePresentKHR(queue, info) : JNI.callPPI(queue.address(), info.address(), fnPresent);
    }

    public static int acquire(VkDevice device, long swapchain, long timeout, long semaphore, long fence, IntBuffer index) {
        if (FfxFrameGen.attached()) return FfxFrameGen.acquire(device, swapchain, timeout, semaphore, fence, index);
        return fnAcquire == 0 ? KHRSwapchain.vkAcquireNextImageKHR(device, swapchain, timeout, semaphore, fence, index)
                : JNI.callPJJJJPI(device.address(), swapchain, timeout, semaphore, fence, memAddress(index), fnAcquire);
    }

    public static int createSwapchain(VkDevice device, VkSwapchainCreateInfoKHR info, LongBuffer out) {
        if (FfxFrameGen.create(device, info, out)) return VK10.VK_SUCCESS;
        return fnCreateSwap == 0 ? KHRSwapchain.vkCreateSwapchainKHR(device, info, null, out)
                : JNI.callPPPPI(device.address(), info.address(), NULL, memAddress(out), fnCreateSwap);
    }

    public static void destroySwapchain(VkDevice device, long swapchain) {
        if (FfxFrameGen.attached()) { FfxFrameGen.destroy(device, swapchain); return; }
        if (fnDestroySwap == 0) KHRSwapchain.vkDestroySwapchainKHR(device, swapchain, null);
        else JNI.callPJPV(device.address(), swapchain, NULL, fnDestroySwap);
    }

    public static int swapchainImages(VkDevice device, long swapchain, IntBuffer count, LongBuffer images) {
        if (FfxFrameGen.attached()) return FfxFrameGen.images(device, swapchain, count, images);
        return fnSwapImages == 0 ? KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, images)
                : JNI.callPJPPI(device.address(), swapchain, memAddress(count), memAddressSafe(images), fnSwapImages);
    }

    /** Before the device goes. */
    public static void shutdown() {
        if (!started) return;
        started = false;
        fnPresent = fnAcquire = fnCreateSwap = fnDestroySwap = fnSwapImages = 0;
        try { JNI.callI(lib.getFunctionAddress("slShutdown")); } catch (Throwable ignored) {}
    }

    // ---- a frame

    static long newFrame(MemoryStack stack) {
        PointerBuffer p = stack.callocPointer(1);
        check(JNI.callPPI(memAddress(p), NULL, fnToken), "frame token");
        return p.get(0);
    }
    static void constants(long consts, long frame, long viewport) { check(JNI.callPPPI(consts, frame, viewport, fnConstants), "slSetConstants"); }
    static void tag(long frame, long viewport, long tags, int n, long cmd) { check(JNI.callPPPPPI(frame, viewport, tags, n, cmd, fnTag), "slSetTagForFrame"); }
    static void evaluate(int feature, long frame, long inputs, int n, long cmd) { check(JNI.callPPPPPI(feature, frame, inputs, n, cmd, fnEvaluate), "slEvaluateFeature"); }
    static void free(int feature, long viewport) { if (started) JNI.callPPI(feature, viewport, fnFree); }

    /** A function only the feature's own file has (slDLSSSetOptions...). */
    static long function(int feature, String name) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer p = stack.callocPointer(1);
            check(JNI.callPPPI(feature, memAddress(stack.ASCII(name)), memAddress(p), fnFunction), name);
            return p.get(0);
        }
    }

    static void check(int rc, String what) { if (rc != 0) throw new IllegalStateException(what + ": " + describe(rc)); }
}
