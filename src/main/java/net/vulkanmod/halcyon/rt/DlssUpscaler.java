package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.joml.Matrix4f;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.vulkan.VK10.*;

/**
 * DLSS Super Resolution, and Ray Reconstruction when {@link DenoisePass} has it chosen, through NVIDIA's Streamline ({@link SlRuntime}, docs/plans/M4/dlss.md).
 * Any error is thrown: {@link UpscalePass} then goes on with Bilinear and says why. Struct layouts: sl_core_types.h, sl_consts.h, sl_dlss.h, sl_dlss_d.h.
 */
final class DlssUpscaler implements Upscaler {
    /** Which way DLSS wants the sample's offset in the pixel: as FSR, minus ours (docs/plans/M4/upscaler.md). Untested on an NVIDIA card. */
    private static final float JITTER_SIGN = Float.parseFloat(System.getProperty("halcyon.dlss.jitterSign", "-1"));
    static final int T_DEPTH = 0, T_MOTION = 1;
    /** How long an image stays as it is: until DLSS has run, or until the frame is presented (frame generation reads it then). */
    static final int UNTIL_PRESENT = 1, UNTIL_EVALUATED = 2;
    private static final int T_IN = 3, T_OUT = 4, T_ALBEDO = 7, T_SPECULAR = 8, T_NORMAL_ROUGHNESS = 14, T_HIT_DISTANCE = 42;
    private static final int STORED = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;

    private final long setDlss = SlRuntime.function(SlRuntime.DLSS, "slDLSSSetOptions");
    private long setRr;
    private int dw, dh;
    private UpscaleQuality quality;
    private boolean usedRr;

    @Override public String name() { return "DLSS 4.5"; }
    @Override public boolean needsMotionAndDepth() { return true; }

    /** NVIDIA's rule is FSR's: 8 x (display / render)^2 phases. */
    @Override public int jitterPhases(int renderWidth, int displayWidth) {
        double r = (double) displayWidth / Math.max(1, renderWidth);
        return Math.max(8, (int) Math.ceil(8.0 * r * r));
    }

    private static int mode(UpscaleQuality q) {
        return switch (q) { case NATIVE -> 6; case QUALITY -> 3; case BALANCED -> 2; case PERFORMANCE -> 1; case ULTRA_PERFORMANCE -> 4; };
    }

    static ByteBuffer viewport(MemoryStack stack) { return SlRuntime.struct(stack, 40, 1, 0x171b6435, 0x9b3c, 0x4fc8, 0x9994fbe52569aaa4L); }

    private void options(MemoryStack stack, long viewport, Inputs in) {
        ByteBuffer o = SlRuntime.struct(stack, 88, 3, 0x6ac826e4, 0x4c61, 0x4101, 0xa92d638d421057b8L);   // DLSSOptions; presets 0: NVIDIA's pick for each mode
        o.putInt(32, mode(UpscalePass.quality)).putInt(36, in.displayWidth()).putInt(40, in.displayHeight()).putFloat(48, 1f).putFloat(52, 1f).put(56, (byte) 1).put(84, (byte) 1);
        SlRuntime.check(JNI.callPPI(viewport, memAddress(o), setDlss), "slDLSSSetOptions");
    }

    private void optionsRr(MemoryStack stack, long viewport, Inputs in) {
        if (setRr == 0) setRr = SlRuntime.function(SlRuntime.DLSS_RR, "slDLSSDSetOptions");
        ByteBuffer o = SlRuntime.struct(stack, 224, 3, 0x0ad87504, 0x774e, 0x4bf3, 0x9633a44d1f7f9cb8L);   // DLSSDOptions
        o.putInt(32, mode(UpscalePass.quality)).putInt(36, in.displayWidth()).putInt(40, in.displayHeight()).putFloat(48, 1f).putFloat(52, 1f).put(56, (byte) 1).putInt(60, 1);
        in.frame().view().get(64, o);   // rows and row vectors: the same bytes as our columns
        new Matrix4f(in.frame().view()).invert().get(128, o);
        SlRuntime.check(JNI.callPPI(viewport, memAddress(o), setRr), "slDLSSDSetOptions");
    }

    private static void constants(ByteBuffer c, Inputs in) {
        Denoiser.Frame f = in.frame();
        Matrix4f toPrev = new Matrix4f(f.prevViewProj()).translate(f.movedX(), f.movedY(), f.movedZ()).mul(f.invViewProj());
        f.proj().get(32, c);
        new Matrix4f(f.proj()).invert().get(96, c);
        new Matrix4f().get(160, c);
        toPrev.get(224, c);
        toPrev.invert(new Matrix4f()).get(288, c);
        c.putFloat(352, in.jitterX() * JITTER_SIGN).putFloat(356, in.jitterY() * JITTER_SIGN).putFloat(360, 1f).putFloat(364, 1f);   // motion: in shares of the picture, to where it was
        Matrix4f v = f.view();
        c.putFloat(388, v.m01()).putFloat(392, v.m11()).putFloat(396, v.m21());        // up; positions are relative to the camera, so its own is 0
        c.putFloat(400, v.m00()).putFloat(404, v.m10()).putFloat(408, v.m20());        // right
        c.putFloat(412, -v.m02()).putFloat(416, -v.m12()).putFloat(420, -v.m22());     // forward
        c.putFloat(424, in.cameraNear()).putFloat(428, in.cameraFar()).putFloat(432, in.fovY()).putFloat(436, (float) in.displayWidth() / in.displayHeight());
        if (DlssFrameGen.attached()) {   // the eye from a point that stays put for thousands of blocks: a float cannot hold planet-wide positions finely
            var eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (origin == null || origin.distanceToSqr(eye) > 4096.0 * 4096.0) origin = eye;
            c.putFloat(376, (float) (eye.x - origin.x)).putFloat(380, (float) (eye.y - origin.y)).putFloat(384, (float) (eye.z - origin.z));
        }
        c.putFloat(440, Float.MIN_VALUE).put(445, (byte) 1).put(447, (byte) (in.reset() ? 1 : 0)).putFloat(452, 40f);   // the camera's motion is in the vectors
    }

    private static net.minecraft.world.phys.Vec3 origin;
    private static long constantsFor = -1;

    /** This frame's token, with its camera data given to Streamline: once a frame, by the upscaler or by frame generation, whichever comes first. */
    static long frame(MemoryStack stack, long viewport, Inputs in) {
        long frame = DlssFrameGen.token();
        if (frame != 0 && constantsFor == DlssFrameGen.number()) return frame;
        if (frame == 0) frame = SlRuntime.newFrame(stack);
        else constantsFor = DlssFrameGen.number();
        ByteBuffer c = SlRuntime.struct(stack, 456, 2, 0xdcd35ad7, 0x4e4a, 0x4bad, 0xa90ce0c49eb23afeL);   // Constants
        constants(c, in);
        SlRuntime.constants(memAddress(c), frame, viewport);
        return frame;
    }

    /** Writes tag {@code i}: a whole image in GENERAL layout. */
    static void tag(MemoryStack stack, ByteBuffer tags, int i, int type, long image, long view, int format, int w, int h, int lasts) {
        ByteBuffer r = SlRuntime.struct(stack, 112, 1, 0x3a9d70cf, 0x2418, 0x4b72, 0x839113f8721c7261L);   // Resource
        r.putLong(40, image).putLong(56, view).putInt(64, VK_IMAGE_LAYOUT_GENERAL).putInt(68, w).putInt(72, h).putInt(76, format).putInt(80, 1).putInt(84, 1).putInt(100, STORED);
        ByteBuffer t = SlRuntime.struct(stack, 64, 1, 0x4c6a5aad, 0xb445, 0x496c, 0x87ff1af3845be653L);    // ResourceTag
        t.putLong(32, memAddress(r)).putInt(40, type).putInt(44, lasts).putInt(56, w).putInt(60, h);
        for (int b = 0; b < 64; b += 8) tags.putLong(i * 64 + b, t.getLong(b));
    }

    @Override public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {
        int rw = in.renderWidth(), rh = in.renderHeight();
        StorageImages guides = DenoisePass.reconstructionGuides();
        boolean rr = guides != null;
        ByteBuffer vp = viewport(stack);
        long viewport = memAddress(vp);
        boolean changed = dw != in.displayWidth() || dh != in.displayHeight() || quality != UpscalePass.quality;
        if (changed || usedRr != rr) {
            if (usedRr != rr && dw != 0) {   // the other network's memory
                Vulkan.waitIdle();
                SlRuntime.free(rr ? SlRuntime.DLSS : SlRuntime.DLSS_RR, viewport);
            }
            options(stack, viewport, in);
            dw = in.displayWidth(); dh = in.displayHeight(); quality = UpscalePass.quality; usedRr = rr;
        }
        if (rr) optionsRr(stack, viewport, in);   // every frame: it holds the camera

        long frame = frame(stack, viewport, in);
        int shared = DlssFrameGen.attached() ? UNTIL_PRESENT : UNTIL_EVALUATED;
        ByteBuffer tags = stack.calloc(8, 64 * 8);
        int n = 0;
        tag(stack, tags, n++, T_IN, in.colorImage(), in.colorView(), VK_FORMAT_R16G16B16A16_SFLOAT, rw, rh, UNTIL_EVALUATED);
        tag(stack, tags, n++, T_OUT, in.outImage(), in.outView(), VK_FORMAT_R16G16B16A16_SFLOAT, in.displayWidth(), in.displayHeight(), UNTIL_EVALUATED);
        tag(stack, tags, n++, T_DEPTH, in.depthImage(), in.depthView(), VK_FORMAT_R32_SFLOAT, rw, rh, shared);
        tag(stack, tags, n++, T_MOTION, in.motionImage(), in.motionView(), VK_FORMAT_R16G16_SFLOAT, rw, rh, shared);
        if (rr) {
            int[] types = {T_ALBEDO, T_SPECULAR, T_NORMAL_ROUGHNESS, T_HIT_DISTANCE};
            for (int i = 0; i < types.length; i++) tag(stack, tags, n++, types[i], guides.image[i], guides.view[i], RayReconstruction.FORMATS[i], rw, rh, UNTIL_EVALUATED);
        }
        SlRuntime.tag(frame, viewport, memAddress(tags), n, cb.address());
        SlRuntime.evaluate(rr ? SlRuntime.DLSS_RR : SlRuntime.DLSS, frame, memAddress(stack.pointers(viewport)), 1, cb.address());
    }

    /** The device is idle or about to be destroyed. */
    @Override public void close() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            SlRuntime.free(usedRr ? SlRuntime.DLSS_RR : SlRuntime.DLSS, memAddress(viewport(stack)));
        }
    }
}
