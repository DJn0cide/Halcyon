package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;

import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.vulkan.VK10.*;

/**
 * DLSS frame generation through NVIDIA's Streamline ({@link SlRuntime}): docs/plans/frame-generation.md. Streamline hooks the swapchain while the feature is loaded and
 * makes the extra frames inside present, from this frame's depth, motion, camera and picture without the interface. Reflex, which NVIDIA makes part of it, paces the game:
 * every frame has a token, a sleep before the mouse is read, and six markers. Struct layouts: sl_dlss_g.h, sl_reflex.h, sl_pcl.h of Streamline 2.14.16. Render thread only.
 * Nobody here has had a card that runs it: everything but the generator itself was tried with -Dhalcyon.frameGen.rehearse.
 */
public final class DlssFrameGen {
    private static final int SIMULATION_START = 0, SIMULATION_END = 1, SUBMIT_START = 2, SUBMIT_END = 3, PRESENT_START = 4, PRESENT_END = 5;   // PCLMarker
    private static final int T_PICTURE = 2;   // kBufferTypeHUDLessColor
    private static final int KEEP_MEMORY = 1 << 3;   // DLSSGFlags: a short rest, not the end
    private static final String[] STATUS = {"the window is too small", "Reflex is not running", "HDR is not supported", "the camera data is invalid", "the back buffer index was not asked for"};

    private static String broken;                 // it failed once: not tried again until the game restarts
    private static boolean loaded = true, attached;   // Streamline starts with every feature loaded
    private static int format, most, smallest;    // swapchain format; generated frames per real one this card can make (0: not known yet); smallest window side
    private static long fnOptions, fnState, fnReflex, fnSleep, fnMarker;

    private DlssFrameGen() {}

    static String problem() { return broken != null ? broken : SlRuntime.problem(SlRuntime.DLSS_G); }
    static boolean failed() { return broken != null; }
    static boolean attached() { return attached; }
    static boolean generating() { return attached && enabled; }
    /** The highest multiplier this card offers; 2 until it is known. */
    public static int highestMultiplier() { return Math.max(1, most) + 1; }

    private static void fail(String what) {
        broken = "it stopped: " + what;
        System.out.println("[Halcyon] DLSS frame generation stopped: " + what);
    }

    // ---- the swapchain: loaded before it is made, unloaded before the next one that does not want it (SwapChain destroys the old one first, FrameGen.changesHands)

    static void beforeCreate() {
        if (SlRuntime.problem(SlRuntime.DLSS_G) != null || broken != null && !loaded) return;
        boolean want = FrameGen.target() == FrameGen.Kind.DLSS;
        try {
            if (fnSleep == 0) {
                fnReflex = SlRuntime.function(3, "slReflexSetOptions");
                fnSleep = SlRuntime.function(3, "slReflexSleep");
                fnMarker = SlRuntime.function(4, "slPCLSetMarker");
                learn();
            }
            if (loaded != want) { SlRuntime.load(SlRuntime.DLSS_G, want); loaded = want; fnOptions = fnState = 0; }
            if (want) functions();
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    private static void functions() {
        if (fnOptions != 0 || SlRuntime.REHEARSE) return;
        fnOptions = SlRuntime.function(SlRuntime.DLSS_G, "slDLSSGSetOptions");
        fnState = SlRuntime.function(SlRuntime.DLSS_G, "slDLSSGGetState");
    }

    /** What the card offers, for the setting, before frame generation was ever on. */
    private static void learn() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            functions();
            state(stack);
            System.out.println("[Halcyon] DLSS frame generation: up to " + highestMultiplier() + "x on this card, window side from " + smallest);
        } catch (RuntimeException e) { System.out.println("[Halcyon] DLSS frame generation: its limits are not known yet (" + e.getMessage() + ")"); }
    }

    static void created(int result, int imageFormat) {
        if (SlRuntime.problem(SlRuntime.DLSS_G) != null || fnReflex == 0) return;
        attached = loaded && result == VK_SUCCESS && FrameGen.target() == FrameGen.Kind.DLSS;
        format = imageFormat;
        enabled = false;
        made = 0;
        trouble = 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer o = SlRuntime.struct(stack, 48, 1, 0xf03af81a, 0x6d0b, 0x4902, 0xa651c4965e215434L);   // ReflexOptions: on for as long as frames are generated
            o.putInt(32, attached ? 1 : 0);
            SlRuntime.check(JNI.callPI(memAddress(o), fnReflex), "slReflexSetOptions");
        } catch (RuntimeException e) { fail(e.getMessage()); }
        if (attached) System.out.println("[Halcyon] Frame generation DLSS: swapchain made");
    }

    static void beforeDestroy() {
        if (!attached) return;
        attached = false;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (enabled) options(stack, false, made, 0);
            Vulkan.waitIdle();
            if (!SlRuntime.REHEARSE) SlRuntime.free(SlRuntime.DLSS_G, memAddress(DlssUpscaler.viewport(stack)));
        } catch (RuntimeException e) { fail(e.getMessage()); }
        enabled = prepared = kept = false;
        if (picture != null) picture.close();
        picture = null;
    }

    // ---- Reflex and the frame's token; also while frame generation is off, as long as Reflex's file is loaded

    private static long token, number;
    private static boolean rendering;

    /** The running frame's token, or 0 when nobody paces the frames: the upscaler then takes its own. */
    static long token() { return token; }
    static long number() { return number; }

    private static void marker(int which) {
        int rc = JNI.callPI(which, token, fnMarker);
        if (rc != 0) fail("slPCLSetMarker: " + SlRuntime.describe(rc));
    }

    private static boolean pacing() {
        if (fnSleep != 0 && problem() == null) return true;
        token = 0;
        return false;
    }

    /** After a frame was shown and before the mouse is read for the next: the next one's token, and Reflex holds the game back until it is needed. */
    public static void nextFrame() {
        if (!pacing()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            token = SlRuntime.newFrame(stack);
            number++;
            rendering = false;
            SlRuntime.check(JNI.callPI(token, fnSleep), "slReflexSleep");
            marker(SIMULATION_START);
        } catch (RuntimeException e) { fail(e.getMessage()); token = 0; }
    }

    /** Commands are recorded from here on. */
    public static void renderStarts() {
        if (!pacing() || rendering) return;
        if (token == 0) nextFrame();
        if (token == 0) return;
        rendering = true;
        marker(SIMULATION_END);
        marker(SUBMIT_START);
    }

    /** The frame's commands are with the card, its picture goes next. */
    static void presentStarts() {
        if (!pacing() || token == 0) return;
        marker(SUBMIT_END);
        try (MemoryStack stack = MemoryStack.stackPush()) { decide(stack); }
        catch (RuntimeException e) { fail(e.getMessage()); return; }
        marker(PRESENT_START);
    }

    static void presentEnds() {
        if (pacing() && token != 0) marker(PRESENT_END);
        if (!attached) return;
        if (!enabled) { shown++; return; }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int status = state(stack);
            trouble = status == 0 ? 0 : trouble + 1;
            if (trouble == 30) fail(describe(status));   // a frame or two after a switch may be off
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    private static String describe(int status) {
        for (int i = 0; i < STATUS.length; i++) if ((status & 1 << i) != 0) return STATUS[i];
        return "status " + status;
    }

    // ---- a frame's input

    private static FramePicture picture;
    private static boolean prepared, kept, enabled;
    private static int renderW, renderH, made, trouble;
    private static long shown;

    /** Pictures put on the screen while it was attached, real and generated. */
    static long shown() { return shown; }

    /** The frame's depth and motion, after the upscaler; {@code on}: no menu is open. */
    static void prepare(VkCommandBuffer cb, MemoryStack stack, Upscaler.Inputs in, boolean on) {
        prepared = kept = false;
        if (!on || token == 0 || broken != null) return;
        try {
            int w = in.displayWidth(), h = in.displayHeight();
            if (Math.min(w, h) < smallest) return;
            if (picture == null || picture.width != w || picture.height != h || picture.format != format) {
                if (picture != null) { Vulkan.waitIdle(); picture.close(); picture = null; }
                picture = new FramePicture(stack, w, h, format);
            }
            renderW = in.renderWidth();
            renderH = in.renderHeight();
            long viewport = memAddress(DlssUpscaler.viewport(stack)), frame = DlssUpscaler.frame(stack, viewport, in);
            ByteBuffer tags = stack.calloc(8, 64 * 2);
            DlssUpscaler.tag(stack, tags, 0, DlssUpscaler.T_DEPTH, in.depthImage(), in.depthView(), VK_FORMAT_R32_SFLOAT, renderW, renderH, DlssUpscaler.UNTIL_PRESENT);
            DlssUpscaler.tag(stack, tags, 1, DlssUpscaler.T_MOTION, in.motionImage(), in.motionView(), VK_FORMAT_R16G16_SFLOAT, renderW, renderH, DlssUpscaler.UNTIL_PRESENT);
            SlRuntime.tag(frame, viewport, memAddress(tags), 2, cb.address());
            prepared = true;
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    /** Copies the picture before the interface is drawn into it. */
    static void keepPicture(VkCommandBuffer cb, MemoryStack stack, SwapChain swap) {
        if (!prepared || swap.getWidth() != picture.width || swap.getHeight() != picture.height) return;
        try {
            picture.copy(cb, stack, swap);
            ByteBuffer tags = stack.calloc(8, 64);
            DlssUpscaler.tag(stack, tags, 0, T_PICTURE, picture.image, picture.view, format, picture.width, picture.height, DlssUpscaler.UNTIL_PRESENT);
            SlRuntime.tag(token, memAddress(DlssUpscaler.viewport(stack)), memAddress(tags), 1, cb.address());
            kept = true;
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    /** On or off and how many, for the present that follows. Without this frame's depth, motion and picture (a menu, a loading screen) nothing is generated. */
    private static void decide(MemoryStack stack) {
        boolean on = attached && prepared && kept;
        prepared = false;
        int n = Math.min(Math.max(1, FrameGen.multiplier - 1), Math.max(1, most));
        if (attached && (on != enabled || on && n != made)) options(stack, on, n, KEEP_MEMORY);
    }

    private static void options(MemoryStack stack, boolean on, int n, int flagsWhenOff) {
        enabled = on;
        made = Math.max(1, n);
        if (SlRuntime.REHEARSE) return;
        ByteBuffer o = SlRuntime.struct(stack, 120, 5, 0xfac5f1cb, 0x2dfd, 0x4f36, 0xa1e63a9e865256c5L);   // DLSSGOptions
        o.putInt(32, on ? 1 : 0).putInt(36, made).putInt(40, on ? 0 : flagsWhenOff).putInt(56, renderW).putInt(60, renderH).put(104, (byte) 2);
        if (picture != null) o.putInt(64, picture.width).putInt(68, picture.height);
        o.putInt(72, format).putInt(76, VK_FORMAT_R16G16_SFLOAT).putInt(80, VK_FORMAT_R32_SFLOAT).putInt(84, format);
        SlRuntime.check(JNI.callPPI(memAddress(DlssUpscaler.viewport(stack)), memAddress(o), fnOptions), "slDLSSGSetOptions");
    }

    /** Asks how it goes: counts the pictures shown since the last time, returns its status (0: fine). */
    private static int state(MemoryStack stack) {
        if (SlRuntime.REHEARSE) { shown += enabled ? 1 : 0; most = 3; return 0; }
        ByteBuffer s = SlRuntime.struct(stack, 88, 4, 0xcc8ac8e1, 0xa179, 0x44f5, 0x97fae74112f9bc61L);   // DLSSGState
        SlRuntime.check(JNI.callPPPI(memAddress(DlssUpscaler.viewport(stack)), memAddress(s), NULL, fnState), "slDLSSGGetState");
        smallest = s.getInt(44);
        shown += s.getInt(48);
        if (s.getInt(52) > 0) most = s.getInt(52);
        return s.getInt(40);
    }
}
