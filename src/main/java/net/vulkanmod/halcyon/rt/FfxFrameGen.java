package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.joml.Matrix4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.Callback;
import org.lwjgl.system.CallbackI;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Pointer;
import org.lwjgl.system.libffi.FFICIF;
import org.lwjgl.system.libffi.LibFFI;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;

import static org.lwjgl.system.MemoryUtil.*;
import static org.lwjgl.vulkan.VK10.*;

/**
 * AMD's frame generation, 3.1 and the ML one, through the player's runtime ({@link FfxRuntime}): docs/plans/frame-generation.md. AMD's presenter takes the place of the
 * swapchain ({@link #create}), asks for a generated frame while we present ({@link Generate}) and shows both from a thread of its own. Struct layouts (bytes):
 * ffx_framegeneration.h and vk/ffx_api_framegeneration_vk.h of SDK 2.4, worked out with ctypes. Everything here runs on the render thread.
 */
public final class FfxFrameGen {
    private static final long T_CREATE = 0x00020001L, T_CONFIGURE = 0x00020002L, T_GENERATE = 0x00020003L, T_CREATE_HUDLESS = 0x00020009L, T_MEMORY = 0x0002000bL, T_PREPARE = 0x0002000cL, T_VERSION = 0x0002000eL,
            T_SWAP_CREATE = 0x00040001L, T_SWAP_FUNCTIONS = 0x00040005L, T_SWAP_WAIT = 0x00040007L, T_SWAP_VERSION = 0x0004000aL;
    /** The versions of the headers this was written against: generator 4.0.2, presenter 4.0.0. */
    private static final int VERSION = 4 << 22 | 2, SWAP_VERSION = 4 << 22;
    private static final int FMT_RG16F = 18, FMT_R32F = 28, TYPE_TEXTURE2D = 2, USAGE_UAV = 2, STATE_GENERIC_READ = 1 << 4 | 1 << 2;   // as FsrUpscaler: images in GENERAL layout
    /** Dev: -Dhalcyon.frameGen.debug=<flags of FfxApiDispatchFramegenerationFlags>, 4 = the generator's own debug view. */
    private static final int DEBUG = Integer.getInteger("halcyon.frameGen.debug", 0);

    // ---- queues, chosen before the device is made

    /** {family, index} of the present, compute and acquire queue; null until found. Halcyon itself keeps index 0 of each family. */
    private static int[] presentQ, computeQ, acquireQ;

    static boolean hasQueues() { return presentQ != null && acquireQ != null; }

    /** How many more queues each of {@code families} should be made with. None without AMD's files. */
    public static int[] chooseQueues(VkPhysicalDevice device, long surface, int graphics, int[] families) {
        int[] more = new int[families.length];
        if (!FfxRuntime.frameGenFiles()) return more;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer n = stack.ints(0), can = stack.ints(0);
            vkGetPhysicalDeviceQueueFamilyProperties(device, n, null);
            var list = VkQueueFamilyProperties.malloc(n.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(device, n, list);
            int[] flags = new int[families.length], left = new int[families.length];
            boolean[] shows = new boolean[families.length];
            for (int i = 0; i < families.length; i++) {
                flags[i] = list.get(families[i]).queueFlags();
                left[i] = list.get(families[i]).queueCount() - 1;
                KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(device, families[i], surface, can);
                shows[i] = can.get(0) == VK_TRUE;
            }
            presentQ = take(families, left, more, i -> shows[i] && families[i] == graphics, i -> shows[i] && (flags[i] & VK_QUEUE_COMPUTE_BIT) != 0);
            computeQ = take(families, left, more, i -> (flags[i] & VK_QUEUE_COMPUTE_BIT) != 0 && families[i] != graphics, i -> (flags[i] & VK_QUEUE_COMPUTE_BIT) != 0);
            acquireQ = take(families, left, more, i -> families[i] != graphics, i -> true);
            if (!hasQueues() && computeQ != null) {   // the compute queue is a wish, the other two are needed
                if (presentQ == null && shows[index(families, computeQ[0])]) { presentQ = computeQ; computeQ = null; }
                else if (acquireQ == null) { acquireQ = computeQ; computeQ = null; }
            }
        }
        return more;
    }

    private static int index(int[] families, int family) { for (int i = 0; i < families.length; i++) if (families[i] == family) return i; return -1; }

    private static int[] take(int[] families, int[] left, int[] more, java.util.function.IntPredicate... wishes) {
        for (var wish : wishes)
            for (int i = 0; i < families.length; i++)
                if (left[i] > 0 && wish.test(i)) { left[i]--; return new int[]{families[i], ++more[i]}; }
        return null;
    }

    private static VkQueue queue(int[] q) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer p = stack.mallocPointer(1);
            vkGetDeviceQueue(Vulkan.getVkDevice(), q[0], q[1], p);
            return new VkQueue(p.get(0), Vulkan.getVkDevice());
        }
    }

    // ---- what this card can run

    private static long[] providers;   // {3.1, ML}; 0: not offered

    /** Why this version cannot run here, or null. The runtime lists the ML one only for a card, a driver and a Windows that run it. */
    static String problem(boolean ml) {
        if (!FfxRuntime.frameGenLoaded()) return "AMD's file for it is missing: put " + FfxRuntime.FRAMEGEN + " into " + FfxRuntime.loadedFrom() + " and start the game again";
        if (!hasQueues()) return "the game was started without AMD's file, or this graphics card offers too few queues; start the game again";
        if (broken != null) return broken;
        if (providers == null) providers = listProviders();
        return providers[ml ? 1 : 0] != 0 ? null : ml ? "AMD's machine-learning version needs a Radeon RX 9000 or newer, a recent driver and Windows 11" : "AMD's file does not hold this version";
    }

    private static long[] listProviders() {
        long[] found = new long[2];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer count = stack.calloc(8, 8), q = stack.calloc(8, 56);
            q.putLong(0, FfxRuntime.T_QUERY_GET_VERSIONS).putLong(16, T_CREATE).putLong(24, memAddress(backend(stack)) + 16).putLong(32, memAddress(count));
            if (FfxRuntime.query(0L, memAddress(q)) != 0) return found;
            int n = (int) count.getLong(0);
            ByteBuffer ids = stack.calloc(8, 8 * n + 8), names = stack.calloc(8, 8 * n + 8);
            q.putLong(40, memAddress(ids)).putLong(48, memAddress(names));
            if (FfxRuntime.query(0L, memAddress(q)) != 0) return found;
            StringBuilder log = new StringBuilder();
            for (int i = 0; i < n; i++) {
                String name = memASCII(names.getLong(8 * i));
                log.append(i == 0 ? "" : ", ").append(name);
                int k = name.startsWith("4.") ? 1 : 0;
                if (found[k] == 0) found[k] = ids.getLong(8 * i);
            }
            System.out.println("[Halcyon] FSR frame generation: " + log);
        }
        return found;
    }

    /** ffxCreateBackendVKDesc: the device, the card, and how to find Vulkan's functions. */
    private static ByteBuffer backend(MemoryStack stack) {
        long find = VK.getFunctionProvider().getFunctionAddress("vkGetDeviceProcAddr");
        return stack.calloc(8, 40).putLong(0, FfxRuntime.T_CREATE_BACKEND_VK).putLong(16, Vulkan.getVkDevice().address()).putLong(24, DeviceManager.physicalDevice.address()).putLong(32, find);
    }

    // ---- the presenter in the swapchain's place

    private static String broken;                     // it failed once: not tried again until the game restarts
    private static FrameGen.Kind attached = FrameGen.Kind.OFF;
    private static long swapSlot, swapchain, fnDestroy, fnImages, fnAcquire, fnPresent, fnCount;
    private static int format;

    static boolean failed() { return broken != null; }
    public static boolean attached() { return attached != FrameGen.Kind.OFF; }
    static FrameGen.Kind attachedKind() { return attached; }
    /** The old swapchain must be gone before the new one is made: AMD's presenter is there, or comes. */
    public static boolean changesHands() { return attached() || broken == null && FrameGen.wanted() != FrameGen.Kind.OFF; }

    private static void fail(String what) {
        broken = what;
        System.out.println("[Halcyon] Frame generation stopped: " + what);
    }

    /** Makes AMD's presenter for this surface when frames are to be generated. False: a plain swapchain is wanted. The old swapchain is gone already. */
    static boolean create(VkDevice device, VkSwapchainCreateInfoKHR info, LongBuffer out) {
        if (broken != null || FrameGen.wanted() == FrameGen.Kind.OFF) return false;
        long t0 = System.nanoTime();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer version = stack.calloc(8, 24).putLong(0, T_SWAP_VERSION).putInt(16, SWAP_VERSION);
            ByteBuffer d = stack.calloc(8, 248);
            LongBuffer chain = stack.callocLong(1);
            d.putLong(0, T_SWAP_CREATE).putLong(8, memAddress(version)).putLong(16, DeviceManager.physicalDevice.address()).putLong(24, device.address()).putLong(32, memAddress(chain));
            memCopy(info.address(), memAddress(d) + 48, VkSwapchainCreateInfoKHR.SIZEOF);
            var mine = net.vulkanmod.vulkan.queue.Queue.getQueueFamilies();
            d.putLong(152, DeviceManager.getGraphicsQueue().queue().address()).putInt(160, mine.graphicsFamily);
            if (computeQ != null) d.putLong(176, queue(computeQ).address()).putInt(184, computeQ[0]);
            d.putLong(200, queue(presentQ).address()).putInt(208, presentQ[0]);
            d.putLong(224, queue(acquireQ).address()).putInt(232, acquireQ[0]);
            swapSlot = nmemCalloc(1, 8);
            int rc = FfxRuntime.createContext(swapSlot, memAddress(d));
            if (rc != 0) {
                nmemFree(swapSlot);
                swapSlot = 0;
                fail("AMD's presenter did not start (" + rc + ")");
                return false;
            }
            ByteBuffer f = stack.calloc(8, 72).putLong(0, T_SWAP_FUNCTIONS);
            rc = FfxRuntime.query(swapSlot, memAddress(f));
            if (rc != 0) throw new IllegalStateException("AMD's presenter gives no functions: " + rc);
            fnDestroy = f.getLong(24); fnImages = f.getLong(32); fnAcquire = f.getLong(40); fnPresent = f.getLong(48); fnCount = f.getLong(64);
            swapchain = chain.get(0);
            out.put(0, swapchain);
            format = info.imageFormat() == VK_FORMAT_B8G8R8A8_UNORM ? 14 : 10;   // FfxApiSurfaceFormat
            attached = FrameGen.wanted();
            shownBefore = 0;
        }
        System.out.printf("[Halcyon] Frame generation %s: presenter made in %.0f ms%n", attached.label, (System.nanoTime() - t0) * 1e-6);
        return true;
    }

    static void destroy(VkDevice device, long chain) {
        long before = shown();
        destroyGenerator();
        drain();
        attached = FrameGen.Kind.OFF;
        FfxRuntime.destroyContext(swapSlot);
        nmemFree(swapSlot);
        swapSlot = swapchain = 0;
        JNI.callPJPPV(device.address(), chain, NULL, NULL, fnDestroy);   // the presenter outlives its context
        shownEarlier = before;
    }

    static int images(VkDevice device, long chain, IntBuffer count, LongBuffer images) { return JNI.callPJPPI(device.address(), chain, memAddress(count), memAddressSafe(images), fnImages); }
    static int acquire(VkDevice device, long chain, long timeout, long semaphore, long fence, IntBuffer index) { return JNI.callPJJJJPI(device.address(), chain, timeout, semaphore, fence, memAddress(index), fnAcquire); }

    static int present(VkQueue queue, VkPresentInfoKHR info) {
        int rc = JNI.callPPI(queue.address(), info.address(), fnPresent);
        if (rc < 0) System.out.println("[Halcyon] Frame generation: presenting returned " + rc);   // the swapchain is made again
        return rc;
    }

    /** Lets AMD's thread show what it holds, so that nobody else uses a queue while we wait for the device. */
    public static void drain() {
        if (!attached()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) { FfxRuntime.dispatch(swapSlot, memAddress(stack.calloc(8, 16).putLong(0, T_SWAP_WAIT))); }
    }

    private static long shownBefore, shownEarlier;
    /** Pictures put on the screen by the presenter since the game started, real and generated. */
    static long shown() { return attached() ? shownEarlier + JNI.callJJ(swapchain, fnCount) - shownBefore : shownEarlier; }

    // ---- the generator

    private static long genSlot, frameId;
    private static int gRw, gRh, gDw, gDh, gFormat, memoryMB;
    private static boolean enabled, prepared, kept;
    private static long picture, pictureAlloc;        // the frame without the interface
    private static Generate generate;                 // kept: AMD calls it as long as it is configured

    static boolean generating() { return enabled; }
    static int memoryMB() { return memoryMB; }

    /** AMD's presenter wants a frame between the last two: {@code ffxReturnCode_t (ffxDispatchDescFrameGeneration*, void*)}. */
    private static final class Generate extends Callback implements CallbackI {
        private static final FFICIF CIF = APIUtil.apiCreateCIF(LibFFI.FFI_DEFAULT_ABI, LibFFI.ffi_type_uint32, LibFFI.ffi_type_pointer, LibFFI.ffi_type_pointer);
        Generate() { super(CIF); }
        @Override public FFICIF getCallInterface() { return CIF; }
        @Override public long address() { return super.address(); }
        @Override public void callback(long ret, long args) {
            int rc = 1;
            try {
                long params = memGetAddress(memGetAddress(args));
                if (genSlot != 0) rc = FfxRuntime.dispatch(genSlot, params);
                if (rc != 0) lastError = rc;
                else FrameGenDump.record(params, gDw, gDh);
            } catch (Throwable t) { t.printStackTrace(); }   // never into AMD's code
            APIUtil.apiClosureRet(ret, rc);
        }
    }
    private static int lastError;

    private static void createGenerator(MemoryStack stack, int rw, int rh, int dw, int dh) {
        long t0 = System.nanoTime();
        destroyGenerator();
        boolean ml = attached == FrameGen.Kind.FSR4;
        ByteBuffer be = backend(stack);
        ByteBuffer hud = stack.calloc(8, 24).putLong(0, T_CREATE_HUDLESS).putInt(16, format);
        ByteBuffer ver = stack.calloc(8, 24).putLong(0, T_VERSION).putInt(16, VERSION);
        ByteBuffer pick = stack.calloc(8, 24).putLong(0, FfxRuntime.T_OVERRIDE_VERSION).putLong(16, providers[ml ? 1 : 0]);
        be.putLong(8, memAddress(hud));
        hud.putLong(8, memAddress(ver));
        ver.putLong(8, memAddress(pick));
        ByteBuffer d = stack.calloc(8, 40).putLong(0, T_CREATE).putLong(8, memAddress(be)).putInt(16, Boolean.getBoolean("halcyon.fsr.check") ? 1 << 6 : 0)
                .putInt(20, dw).putInt(24, dh).putInt(28, rw).putInt(32, rh).putInt(36, format);
        genSlot = nmemCalloc(1, 8);
        int rc = FfxRuntime.createContext(genSlot, memAddress(d));
        if (rc != 0) {
            nmemFree(genSlot);
            genSlot = 0;
            throw new IllegalStateException(attached.label + ": ffxCreateContext returned " + rc);
        }
        gRw = rw; gRh = rh; gDw = dw; gDh = dh; gFormat = format;
        ByteBuffer usage = stack.calloc(8, 16), m = stack.calloc(8, 64), pick2 = stack.calloc(8, 24).putLong(0, FfxRuntime.T_OVERRIDE_VERSION).putLong(16, providers[ml ? 1 : 0]);
        m.putLong(0, T_MEMORY).putLong(8, memAddress(pick2)).putLong(16, memAddress(backend(stack)) + 16).putInt(24, rw).putInt(28, rh).putInt(32, dw).putInt(36, dh).putInt(48, format).putInt(52, format).putLong(56, memAddress(usage));
        memoryMB = FfxRuntime.query(0L, memAddress(m)) == 0 ? (int) (usage.getLong(0) >> 20) : 0;

        var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(format == 14 ? VK_FORMAT_B8G8R8A8_UNORM : VK_FORMAT_R8G8B8A8_UNORM)
                .extent(e -> e.width(dw).height(dh).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL)
                .usage(VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_STORAGE_BIT).sharingMode(VK_SHARING_MODE_EXCLUSIVE);
        LongBuffer p = stack.mallocLong(1);
        PointerBuffer pa = stack.mallocPointer(1);
        AccelUtil.check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), "create the picture without interface");
        picture = p.get(0);
        pictureAlloc = pa.get(0);
        System.out.printf("[Halcyon] Frame generation %s: generator for %dx%d -> %dx%d made in %.0f ms%s%n", attached.label, rw, rh, dw, dh, (System.nanoTime() - t0) * 1e-6, memoryMB > 0 ? ", " + memoryMB + " MB" : "");
    }

    private static void destroyGenerator() {
        if (genSlot == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) { configure(stack, false); }
        Vulkan.waitIdle();
        FrameGenDump.close();
        FfxRuntime.destroyContext(genSlot);
        nmemFree(genSlot);
        genSlot = 0;
        Vma.vmaDestroyImage(Vulkan.getAllocator(), picture, pictureAlloc);
        picture = 0;
    }

    private static void resource(ByteBuffer b, int off, long image, int fmt, int w, int h) {
        b.putLong(off, image).putInt(off + 8, TYPE_TEXTURE2D).putInt(off + 12, fmt).putInt(off + 16, w).putInt(off + 20, h).putInt(off + 24, 1).putInt(off + 28, 1).putInt(off + 36, USAGE_UAV)
                .putInt(off + 40, STATE_GENERIC_READ);
    }

    private static int configure(MemoryStack stack, boolean on) {
        if (generate == null) generate = new Generate();
        ByteBuffer c = stack.calloc(8, 144).putLong(0, T_CONFIGURE).putLong(16, swapchain).putLong(40, generate.address());
        c.put(56, (byte) (on ? 1 : 0));
        if (on) resource(c, 64, picture, format, gDw, gDh);
        c.putInt(112, DEBUG).putInt(128, gDw).putInt(132, gDh).putLong(136, frameId);
        enabled = on;
        return FfxRuntime.configure(genSlot, memAddress(c));
    }

    /** One real frame's depth and motion, at render size; into its command buffer, after the upscaler. */
    static void prepare(VkCommandBuffer cb, MemoryStack stack, Upscaler.Inputs in, boolean on) {
        try {
            prepared = kept = false;
            if (!on) return;   // beforePresent turns it off
            if (genSlot == 0 || gRw != in.renderWidth() || gRh != in.renderHeight() || gDw != in.displayWidth() || gDh != in.displayHeight() || gFormat != format)
                createGenerator(stack, in.renderWidth(), in.renderHeight(), in.displayWidth(), in.displayHeight());
            boolean fresh = !enabled || in.reset();
            frameId++;
            int rc = configure(stack, true);
            if (rc != 0) throw new IllegalStateException("ffxConfigure returned " + rc);
            ByteBuffer d = stack.calloc(8, 232).putLong(0, T_PREPARE).putLong(16, frameId).putInt(24, DEBUG).putLong(32, cb.address());
            d.putInt(40, in.renderWidth()).putInt(44, in.renderHeight());
            d.putFloat(48, -in.jitterX()).putFloat(52, -in.jitterY()).putFloat(56, in.renderWidth()).putFloat(60, in.renderHeight());   // signs as FsrUpscaler's
            d.putFloat(64, in.frameMs()).put(68, (byte) (fresh ? 1 : 0)).putFloat(72, in.cameraNear()).putFloat(76, in.cameraFar()).putFloat(80, in.fovY()).putFloat(84, 1f);
            resource(d, 88, in.depthImage(), FMT_R32F, in.renderWidth(), in.renderHeight());
            resource(d, 136, in.motionImage(), FMT_RG16F, in.renderWidth(), in.renderHeight());
            var eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Matrix4f v = in.frame().view();
            d.putFloat(184, (float) eye.x).putFloat(188, (float) eye.y).putFloat(192, (float) eye.z);
            d.putFloat(196, v.m01()).putFloat(200, v.m11()).putFloat(204, v.m21());        // up
            d.putFloat(208, v.m00()).putFloat(212, v.m10()).putFloat(216, v.m20());        // right
            d.putFloat(220, -v.m02()).putFloat(224, -v.m12()).putFloat(228, -v.m22());     // forward
            rc = FfxRuntime.dispatch(genSlot, memAddress(d));
            if (rc != 0) throw new IllegalStateException("preparing returned " + rc);
            prepared = true;
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    /** Copies the picture before the interface is drawn into it. */
    static void keepPicture(VkCommandBuffer cb, MemoryStack stack, SwapChain swap) {
        if (!prepared || swap.getWidth() != gDw || swap.getHeight() != gDh) return;
        VulkanImage from = swap.getColorAttachment();
        from.transitionImageLayout(stack, cb, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
        barrier(cb, stack, picture, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
        var c = VkImageCopy.calloc(1, stack);
        c.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        c.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        c.extent().set(gDw, gDh, 1);
        vkCmdCopyImage(cb, from.getId(), VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, picture, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, c);
        barrier(cb, stack, picture, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        kept = true;
    }

    static void barrier(VkCommandBuffer cb, MemoryStack stack, long image, int from, int to, int srcStage, int srcAccess, int dstStage, int dstAccess) {
        var b = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(srcAccess).dstAccessMask(dstAccess).oldLayout(from).newLayout(to)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(image);
        b.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        vkCmdPipelineBarrier(cb, srcStage, dstStage, 0, null, null, b);
    }

    /** Without this frame's depth, motion and picture (a menu, the title screen, a loading screen) nothing is generated. */
    static void beforePresent() {
        if (lastError != 0) { fail("the generator returned " + lastError); lastError = 0; }
        if (enabled && !(prepared && kept)) try (MemoryStack stack = MemoryStack.stackPush()) { configure(stack, false); }
        // no Anti-Lag (VK_AMD_anti_lag): the driver then holds the game back up to 200 ms, its Vulkan version has no way to tell generated frames from real ones (profile.md)
        prepared = false;
    }
}
