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
    /** Frame generation: these as well. NVIDIA makes Reflex part of it. */
    static final List<String> FG_FILES = List.of("sl.dlss_g.dll", "nvngx_dlssg.dll", "sl.reflex.dll", "sl.pcl.dll", "NvLowLatencyVk.dll");
    static final int DLSS = 0, DLSS_RR = 1001, DLSS_G = 1000;
    private static final int REFLEX = 3, PCL = 4;
    private static final int[] FEATURES = {DLSS, DLSS_RR, DLSS_G};
    /** Dev: -Dhalcyon.frameGen.rehearse runs all of DLSS frame generation but the generator itself on a card without it (Reflex's file loads on any card). */
    static final boolean REHEARSE = Boolean.getBoolean("halcyon.frameGen.rehearse");
    private static final long SDK_VERSION = 2L << 48 | 14L << 32 | 16L << 16 | 0xfedcL;
    /** Halcyon's own project id for NVIDIA's runtime: any fixed GUID. */
    private static final String PROJECT = "6d0f3b52-8c1e-4a77-9a5b-2f6f0c7e41d3";
    private static final String[] RESULTS = {"ok", "file error", "the NVIDIA driver is too old", "Windows is too old", "hardware GPU scheduling is off in Windows", "device not created",
            "no graphics card it supports was found", "this graphics card is not supported", "its DLSS files are missing", "Vulkan error", "DXGI error", "D3D error", "NRD error", "NVAPI error",
            "Reflex error", "NVIDIA's NGX failed", "JSON error", "missing proxy", "missing resource state", "invalid integration", "missing input", "not initialized", "compute failed",
            "init not called", "exception", "invalid parameter", "missing constants", "constants set twice", "missing or invalid API", "common constants missing", "unsupported interface",
            "feature missing", "feature not supported", "feature hooks missing", "feature failed to load", "wrong feature priority", "feature dependency missing", "invalid feature manager state",
            "invalid state", "out of video memory"};

    private static boolean started, failed, deviceMade, noFiles;
    private static String problem = "not checked yet";
    private static final Map<Integer, String> unsupported = new HashMap<>();   // by feature; absent: it runs
    /** What a feature wants of the device. */
    private static final class Needs {
        final Set<String> extensions = new LinkedHashSet<>(List.of("VK_KHR_push_descriptor")),
                features12 = new LinkedHashSet<>(List.of("timelineSemaphore", "descriptorIndexing", "bufferDeviceAddress")),   // Streamline's own wishes
                features13 = new LinkedHashSet<>();
        int graphicsQueues, computeQueues;
    }
    private static final Map<Integer, Needs> needs = new HashMap<>();
    /** NVIDIA's hardware for these is optional to frame generation: taken when the card has it. */
    private static final Set<String> WISHES = Set.of("VK_NV_optical_flow", "VK_NV_low_latency");
    private static int graphicsIndex, computeIndex;   // where Streamline's own queues start in the two families; 0: it has none
    private static String where = "";
    private static SharedLibrary lib;
    private static LogCallback log;   // kept: Streamline calls it as long as it lives
    private static long fnToken, fnConstants, fnTag, fnEvaluate, fnFree, fnFunction;
    private static long fnPresent, fnAcquire, fnCreateSwap, fnDestroySwap, fnSwapImages, fnWaitIdle;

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
        if (!started || failed) return feature == DLSS_G && noFiles ? "NVIDIA's files are not installed: put " + String.join(", ", FILES) + ", " + String.join(", ", FG_FILES) + " into " + hint() : problem;
        if (!deviceMade) return "the graphics device was made without it";
        return unsupported.get(feature);
    }

    /** True while a feature may still run. */
    private static boolean hopeful() {
        if (!started || failed) return false;
        for (int f : FEATURES) if (!unsupported.containsKey(f)) return true;
        return false;
    }

    static boolean active() { return hopeful() && deviceMade; }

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
            noFiles = true;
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
            boolean fg = FG_FILES.stream().allMatch(f -> Files.isRegularFile(from.resolve(f)));
            if (!fg) unsupported.put(DLSS_G, "NVIDIA's files for it are not installed: put " + String.join(", ", FG_FILES) + " into " + dir);
            IntBuffer features = stack.mallocInt(5).put(DLSS);
            if (rr) features.put(DLSS_RR);
            if (fg) features.put(REFLEX).put(PCL).put(DLSS_G);
            features.flip();
            log = new LogCallback();
            ByteBuffer p = struct(stack, 144, 1, 0x1ca10965, 0xbf8e, 0x432b, 0x8da16716d879fb14L);   // Preferences
            p.putInt(36, Boolean.getBoolean("halcyon.dlss.verbose") ? 2 : 1);
            p.putLong(40, memAddress(stack.pointers(memAddress(stack.UTF16(dir.toString()))))).putInt(48, 1);
            p.putLong(80, log.address());
            p.putLong(88, 1 | 4 | 128);   // we restore the command buffer's state; hooks by hand; tags by frame. No downloads.
            p.putLong(96, memAddress(features)).putInt(104, features.remaining());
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
            for (int feature : FEATURES) {
                if (unsupported.containsKey(feature)) continue;
                Needs need = new Needs();
                Set<String> inst = new LinkedHashSet<>();
                for (int part : feature == DLSS_G ? new int[]{DLSS_G, REFLEX, PCL} : new int[]{feature}) {
                    ByteBuffer r = struct(stack, 184, 2, 0x66714097, 0xac6d, 0x4bc6, 0x89151e0f55a6b61fL);   // FeatureRequirements
                    int rc = JNI.callPPI(part, memAddress(r), fn);
                    if (rc != 0) { unsupported.put(feature, why(rc, r)); break; }
                    need.graphicsQueues += r.getInt(108);   // @176 queues for optical flow: only its native mode uses them, and we do not ask for that
                    need.computeQueues += r.getInt(104);
                    inst.addAll(names(r, 128, 136));
                    need.extensions.addAll(names(r, 112, 120));
                    need.features12.addAll(names(r, 144, 152));
                    need.features13.addAll(names(r, 160, 168));
                }
                if (unsupported.containsKey(feature)) continue;
                Set<String> lacks = new LinkedHashSet<>(inst);
                lacks.removeAll(available);
                if (!lacks.isEmpty()) { unsupported.put(feature, "the driver lacks " + String.join(", ", lacks)); continue; }
                if (feature != DLSS_G && need.graphicsQueues + need.computeQueues > 0) { unsupported.put(feature, "it wants a graphics queue of its own"); continue; }
                if (feature == DLSS_G) System.out.println("[Halcyon] DLSS frame generation wants: " + need.graphicsQueues + " graphics and " + need.computeQueues + " compute queues, "
                        + inst + ", " + need.extensions + ", " + need.features12 + ", " + need.features13);   // no test card here: a player's log tells
                wanted.addAll(inst);
                needs.put(feature, need);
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
     * The queues frame generation wants for itself, next to Halcyon's one in each family ({@code more}: by family, how many on top of it). Streamline
     * takes a run of them, so this comes before AMD's choice. Called before the device is made; without room for them frame generation is off.
     */
    public static void chooseQueues(VkPhysicalDevice device, int graphics, int compute, int[] families, int[] more) {
        Needs need = hopeful() && !unsupported.containsKey(DLSS_G) ? needs.get(DLSS_G) : null;
        if (need == null) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer n = stack.ints(0);
            VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, n, null);
            var list = VkQueueFamilyProperties.malloc(n.get(0), stack);
            VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, n, list);
            int[] plus = new int[families.length];
            for (int i = 0; i < families.length; i++) {
                if (families[i] == graphics) plus[i] += need.graphicsQueues;
                if (families[i] == compute) plus[i] += need.computeQueues;
                if (1 + plus[i] > list.get(families[i]).queueCount()) { unsupported.put(DLSS_G, "this graphics card offers too few queues"); return; }
            }
            for (int i = 0; i < families.length; i++) more[i] += plus[i];
            graphicsIndex = need.graphicsQueues > 0 ? 1 : 0;
            computeIndex = need.computeQueues == 0 ? 0 : compute == graphics ? 1 + need.graphicsQueues : 1;
        }
    }

    /**
     * Adds what the features want to the device about to be made ({@code extensions}, and {@code core12}, the struct already in its chain) and drops each one
     * the card lacks something for ({@code available}: its extensions, {@code has}: the names of the Vulkan 1.2 features they may ask for).
     * Returns the chain behind {@code core12}: {@code tail}, with more in front if needed.
     */
    static long addToDevice(VkPhysicalDevice card, Set<String> available, Set<String> has, Set<String> extensions, VkPhysicalDeviceVulkan12Features core12, long tail, MemoryStack stack) {
        if (!hopeful()) return tail;
        // Vulkan 1.3's features, through the extensions they come from: the device stays a 1.2 one
        var sync = VkPhysicalDeviceSynchronization2FeaturesKHR.calloc(stack).sType$Default();
        var data = VkPhysicalDevicePrivateDataFeaturesEXT.calloc(stack).sType$Default();
        var four = VkPhysicalDeviceMaintenance4FeaturesKHR.calloc(stack).sType$Default();
        long probe = 0;
        if (available.contains("VK_KHR_synchronization2")) { sync.pNext(probe); probe = sync.address(); }
        if (available.contains("VK_EXT_private_data")) { data.pNext(probe); probe = data.address(); }
        if (available.contains("VK_KHR_maintenance4")) { four.pNext(probe); probe = four.address(); }
        VK11.vkGetPhysicalDeviceFeatures2(card, VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(probe));
        Map<String, Boolean> has13 = Map.of("synchronization2", sync.synchronization2(), "privateData", data.privateData(), "maintenance4", four.maintenance4());

        Set<String> f12 = new HashSet<>(), f13 = new HashSet<>();
        for (int feature : FEATURES) {
            Needs need = needs.get(feature);
            if (need == null || unsupported.containsKey(feature)) continue;
            List<String> missing = new ArrayList<>();
            for (String e : need.extensions) if (!available.contains(e) && !WISHES.contains(e)) missing.add(e);
            for (String f : need.features12) if (!has.contains(f)) missing.add(f);
            for (String f : need.features13) if (!has13.getOrDefault(f, false)) missing.add(f);
            if (!missing.isEmpty()) { unsupported.put(feature, "this graphics card or driver lacks " + String.join(", ", missing)); continue; }
            for (String e : need.extensions) if (available.contains(e)) extensions.add(e);
            f12.addAll(need.features12);
            f13.addAll(need.features13);
            if (feature == DLSS_G) {   // it keeps a note on the swapchain with the second, and Reflex's newer way is the third
                f13.addAll(List.of("maintenance4", "privateData"));
                if (available.contains("VK_NV_low_latency2")) extensions.add("VK_NV_low_latency2");
            }
        }
        extensions.remove("VK_EXT_buffer_device_address");   // Vulkan 1.2's own is on; the two exclude each other
        if (f12.contains("timelineSemaphore")) core12.timelineSemaphore(true);   // bufferDeviceAddress is on already
        if (f12.contains("descriptorIndexing")) core12.descriptorIndexing(true);
        if (f13.contains("synchronization2") && sync.synchronization2()) { extensions.add("VK_KHR_synchronization2"); sync.pNext(tail); tail = sync.address(); }
        if (f13.contains("privateData") && data.privateData()) { extensions.add("VK_EXT_private_data"); data.pNext(tail); tail = data.address(); }
        if (f13.contains("maintenance4") && four.maintenance4()) { extensions.add("VK_KHR_maintenance4"); four.pNext(tail); tail = four.address(); }
        return tail;
    }

    /** Hands the finished device over and asks which features run on it. Called right after the device and before the swapchain. */
    public static void deviceReady(VkInstance instance, VkDevice device, int graphicsFamily, int computeFamily) {
        if (!hopeful() && !rehearsing()) {
            if (started) System.out.println("[Halcyon] DLSS: " + problem(DLSS));
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer v = struct(stack, 96, 3, 0x0eed6fd5, 0x82cd, 0x43a9, 0xbdb547a5ba2f45d6L);   // VulkanInfo; only frame generation makes queues, the others name ours
            v.putLong(32, device.address()).putLong(40, instance.address()).putLong(48, device.getPhysicalDevice().address());
            v.putInt(56, computeIndex).putInt(60, computeFamily).putInt(64, graphicsIndex).putInt(68, graphicsFamily);
            int rc = JNI.callPI(memAddress(v), lib.getFunctionAddress("slSetVulkanInfo"));
            if (rc != 0) throw new IllegalStateException(describe(rc));
            ByteBuffer a = struct(stack, 56, 1, 0x0677315f, 0xa746, 0x4492, 0x9f42cb6142c9c3d4L);   // AdapterInfo
            a.putLong(48, device.getPhysicalDevice().address());
            long fn = lib.getFunctionAddress("slIsFeatureSupported");
            for (int feature : FEATURES) {
                if (unsupported.containsKey(feature)) continue;
                rc = JNI.callPPI(feature, memAddress(a), fn);
                if (rc == 0 && feature == DLSS_G) rc = JNI.callPPI(REFLEX, memAddress(a), fn);
                if (rc != 0) unsupported.put(feature, describe(rc));
            }
            deviceMade = true;
            if (rehearsing()) { unsupported.remove(DLSS_G); System.out.println("[Halcyon] DLSS frame generation: REHEARSAL, nothing is generated"); }
            // Streamline watches frames go by through these; the rest of Vulkan stays direct
            long get = lib.getFunctionAddress("vkGetDeviceProcAddr");
            fnPresent = proxy(stack, device, get, "vkQueuePresentKHR");
            fnAcquire = proxy(stack, device, get, "vkAcquireNextImageKHR");
            fnCreateSwap = proxy(stack, device, get, "vkCreateSwapchainKHR");
            fnDestroySwap = proxy(stack, device, get, "vkDestroySwapchainKHR");
            fnSwapImages = proxy(stack, device, get, "vkGetSwapchainImagesKHR");
            if (problem(DLSS_G) == null) fnWaitIdle = proxy(stack, device, get, "vkDeviceWaitIdle");
        } catch (Throwable t) {
            fail(t);
            fnPresent = fnAcquire = fnCreateSwap = fnDestroySwap = fnSwapImages = fnWaitIdle = 0;
        }
        System.out.println("[Halcyon] DLSS: " + say(DLSS) + "; Ray Reconstruction: " + say(DLSS_RR) + "; frame generation: " + say(DLSS_G));
    }

    private static String say(int feature) { String p = problem(feature); return p == null ? "available" : p; }

    private static boolean rehearsing() { return REHEARSE && started && !failed && searchHas(FG_FILES); }
    private static boolean searchHas(List<String> files) { Path dir = Path.of(where); return files.stream().allMatch(f -> Files.isRegularFile(dir.resolve(f))); }

    /**
     * The window's surface once more, made through Streamline: that is how frame generation learns which window it is. {@code surface} itself without it.
     * Right after {@link #deviceReady}, before the first swapchain.
     */
    public static long surface(VkInstance instance, long window, long surface) {
        if (problem(DLSS_G) != null) return surface;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long make = JNI.callPPP(instance.address(), memAddress(stack.ASCII("vkCreateWin32SurfaceKHR")), lib.getFunctionAddress("vkGetInstanceProcAddr"));
            if (make == 0) throw new IllegalStateException("no proxy for vkCreateWin32SurfaceKHR");
            var info = VkWin32SurfaceCreateInfoKHR.calloc(stack).sType$Default().hinstance(org.lwjgl.system.windows.WinBase.GetModuleHandle((CharSequence) null))
                    .hwnd(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window));
            LongBuffer out = stack.longs(0);
            check(JNI.callPPPPI(instance.address(), info.address(), NULL, memAddress(out), make), "vkCreateWin32SurfaceKHR");
            KHRSurface.vkDestroySurfaceKHR(instance, surface, null);
            return out.get(0);
        } catch (RuntimeException e) {
            unsupported.put(DLSS_G, e.getMessage());
            System.out.println("[Halcyon] DLSS frame generation: " + e.getMessage());
            return surface;
        }
    }

    /** Puts a feature's hooks in or takes them out. Only while no swapchain exists. */
    static void load(int feature, boolean on) {
        if (REHEARSE) return;
        check(JNI.callI(feature, on ? 1 : 0, lib.getFunctionAddress("slSetFeatureLoaded")), "slSetFeatureLoaded");
    }

    public static void waitIdle(VkDevice device) {
        if (fnWaitIdle == 0) VK10.vkDeviceWaitIdle(device);
        else JNI.callPI(device.address(), fnWaitIdle);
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
        DlssFrameGen.beforeCreate();
        int rc = fnCreateSwap == 0 ? KHRSwapchain.vkCreateSwapchainKHR(device, info, null, out)
                : JNI.callPPPPI(device.address(), info.address(), NULL, memAddress(out), fnCreateSwap);
        DlssFrameGen.created(rc, info.imageFormat());
        return rc;
    }

    public static void destroySwapchain(VkDevice device, long swapchain) {
        if (FfxFrameGen.attached()) { FfxFrameGen.destroy(device, swapchain); return; }
        DlssFrameGen.beforeDestroy();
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
        fnPresent = fnAcquire = fnCreateSwap = fnDestroySwap = fnSwapImages = fnWaitIdle = 0;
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
