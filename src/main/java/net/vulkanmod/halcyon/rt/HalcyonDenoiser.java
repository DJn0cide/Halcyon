package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryBarrier;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Halcyon's own denoiser (docs/plans/M5/denoiser.md): plain Vulkan compute, any GPU. One temporal pass follows every surface back to last frame's
 * picture and averages (denoise_temporal.comp), then a few passes of an edge-stopping wavelet filter with growing steps smooth what noise is left,
 * steered by its measured variance (denoise_filter.comp); the last one multiplies the lobe colours back in.
 */
final class HalcyonDenoiser implements Denoiser {
    /** Filter steps in pixels, one pass each. */
    private static final int[] STEPS = {1, 2, 5, 10};
    private static final int UBO_BYTES = 224;
    private static final int GUIDE = 0, INDIRECT = 1, DIRECT = 2, SPECULAR = 3, MOMENTS = 4;

    private final ImageStage temporal = new ImageStage("denoise_temporal.comp", "denoise temporal", 15, 10, true, 0, 1).linear(8, 9, 10, 11, 14);
    private final ImageStage first = new ImageStage("denoise_filter.comp", "denoise first", 6, 2, true, 16, 1, "FIRST");
    private final ImageStage middle = new ImageStage("denoise_filter.comp", "denoise middle", 4, 2, true, 16, STEPS.length, "MIDDLE");
    private final ImageStage last = new ImageStage("denoise_filter.comp", "denoise last", 7, 1, true, 16, 1, "LAST");
    /** The last pass with the denoiser's debug views; built the first time one is looked at. */
    private ImageStage lastView;
    private final long[] ubo, uboAlloc, uboPtr;
    private final StorageImages[] history = new StorageImages[2];
    private final StorageImages[] temp = new StorageImages[2];
    /** Per 8 x 8 tile: what tells a changed light from noise (denoise_temporal.comp, tile). */
    private final StorageImages[] tiles = new StorageImages[2];
    private final float[] prevBasis = new float[12];
    private final Vector3f prevEye = new Vector3f();
    private int current;
    private boolean valid;

    HalcyonDenoiser() {
        int frames = Math.max(1, Renderer.getFramesNum());
        ubo = new long[frames]; uboAlloc = new long[frames]; uboPtr = new long[frames];
        for (int s = 0; s < frames; s++) {
            long[] u = AccelUtil.createBuffer(Vulkan.getAllocator(), UBO_BYTES, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, true);
            ubo[s] = u[0]; uboAlloc[s] = u[1]; uboPtr[s] = u[2];
        }
    }

    @Override public String name() { return "Halcyon"; }

    @Override public long bytes() {
        long b = 0;
        for (StorageImages i : new StorageImages[]{history[0], history[1], temp[0], temp[1], tiles[0], tiles[1]}) if (i != null) b += i.bytes();
        return b;
    }

    private void ensure(int w, int h) {
        if (history[0] != null && history[0].width == w && history[0].height == h) return;
        closeImages();
        int f = VK_FORMAT_R16G16B16A16_SFLOAT;
        for (int i = 0; i < 2; i++) {
            history[i] = new StorageImages("denoise history", w, h, VK_FORMAT_R32G32_UINT, f, f, f, f);
            temp[i] = new StorageImages("denoise temp", w, h, VK_FORMAT_R32G32_UINT, VK_FORMAT_R32G32_UINT);
            tiles[i] = new StorageImages("denoise tiles", (w + 7) / 8, (h + 7) / 8, f, f, f);
        }
        valid = false;
    }

    /**
     * {a, b, c} (4 floats each) so that eye + (a + b x + c y) z is the camera-relative position seen by pixel (x, y) at view depth z (clip w):
     * directions of constant depth are linear in the pixel, so a filter tap's position costs two multiply-adds.
     */
    static void basis(Matrix4f viewProj, Matrix4f invViewProj, Vector3f eye, int w, int h, float jx, float jy, float[] out) {
        Vector3f[] p = new Vector3f[3];
        for (int i = 0; i < 3; i++) {
            float x = i == 1 ? w : 0, y = i == 2 ? h : 0;
            Vector4f v = invViewProj.transform(new Vector4f((x + 0.5f + jx) / w * 2 - 1, 1 - (y + 0.5f + jy) / h * 2, 0.5f, 1));
            p[i] = new Vector3f(v.x / v.w, v.y / v.w, v.z / v.w);
            float depth = viewProj.transform(new Vector4f(p[i], 1)).w;
            p[i].sub(eye).div(depth);
        }
        p[1].sub(p[0]).div(w);
        p[2].sub(p[0]).div(h);
        for (int i = 0; i < 3; i++) { out[i * 4] = p[i].x; out[i * 4 + 1] = p[i].y; out[i * 4 + 2] = p[i].z; out[i * 4 + 3] = 0; }
    }

    @Override
    public void record(VkCommandBuffer cb, int slot, MemoryStack stack, Inputs in) {
        Frame f = in.frame();
        int w = f.width(), h = f.height();
        ensure(w, h);
        for (int i = 0; i < 2; i++) { history[i].recordInit(cb, stack); temp[i].recordInit(cb, stack); tiles[i].recordInit(cb, stack); }

        float[] now = new float[12];
        Vector3f eye = PrimaryPass.eyeOffset(f.invViewProj());
        basis(f.viewProj(), f.invViewProj(), eye, w, h, f.jitterX(), f.jitterY(), now);
        ByteBuffer bb = MemoryUtil.memByteBuffer(uboPtr[slot], UBO_BYTES).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 12; i++) bb.putFloat(i * 4, now[i]).putFloat(48 + i * 4, prevBasis[i]);
        bb.putFloat(96, eye.x).putFloat(100, eye.y).putFloat(104, eye.z).putFloat(108, 0);
        bb.putFloat(112, prevEye.x).putFloat(116, prevEye.y).putFloat(120, prevEye.z).putFloat(124, 0);
        bb.putFloat(128, f.movedX()).putFloat(132, f.movedY()).putFloat(136, f.movedZ()).putFloat(140, valid && !f.reset() ? 1 : 0);
        f.prevViewProj().get(144, bb);
        bb.putInt(208, w).putInt(212, h).putInt(216, f.jitterX() != 0 || f.jitterY() != 0 ? 1 : 0).putInt(220, 0);
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), uboAlloc[slot], 0, UBO_BYTES);
        System.arraycopy(now, 0, prevBasis, 0, 12);
        prevEye.set(eye);

        long[] g = in.guides().view, s = in.signals().view, old = history[current].view, oldTiles = tiles[current].view;
        current ^= 1;
        long[] cur = history[current].view, newTiles = tiles[current].view;
        barrier(cb, stack);
        temporal.record(cb, slot, 0, stack, new long[]{g[GBuffer.HIT_T], g[GBuffer.NORMAL], g[GBuffer.IDS], g[GBuffer.MATERIAL], g[GBuffer.MOTION],
                s[SignalTargets.LIGHT], s[SignalTargets.DIRECT], old[0], old[1], old[2], old[3], old[4], oldTiles[0], oldTiles[1], oldTiles[2]},
                new long[]{cur[0], cur[1], cur[2], cur[3], cur[4], newTiles[0], newTiles[1], newTiles[2], temp[0].view[0], temp[0].view[1]}, ubo[slot], UBO_BYTES, w, h, null);
        AccelFrame.stamp(cb, slot, 14);
        long[] a = temp[0].view, b = temp[1].view;
        for (int i = 0; i < STEPS.length; i++) {
            barrier(cb, stack);
            ByteBuffer push = stack.calloc(16).putInt(0, STEPS[i]).putInt(8, i & 1);
            if (i == 0) first.record(cb, slot, 0, stack, new long[]{cur[GUIDE], a[0], a[1], cur[DIRECT], cur[INDIRECT], cur[MOMENTS]}, b, ubo[slot], UBO_BYTES, w, h, push);
            else if (i < STEPS.length - 1)
                middle.record(cb, slot, i, stack, new long[]{cur[GUIDE], a[0], a[1], cur[DIRECT]}, b, ubo[slot], UBO_BYTES, w, h, push);
            else if (PrimaryPass.denoiseView() == 0)
                last.record(cb, slot, 0, stack, new long[]{cur[GUIDE], a[0], a[1], cur[DIRECT], s[SignalTargets.EXTRA], s[SignalTargets.COLOURS], s[SignalTargets.DIRECT]}, new long[]{in.outView()}, ubo[slot], UBO_BYTES, w, h, push);
            else view(push).record(cb, slot, 0, stack, new long[]{cur[GUIDE], a[0], a[1], cur[DIRECT], cur[INDIRECT], s[SignalTargets.COLOURS]}, new long[]{in.outView()}, ubo[slot], UBO_BYTES, w, h, push);
            if (i < STEPS.length - 1) AccelFrame.stamp(cb, slot, 15 + i);
            long[] t = a; a = b; b = t;
        }
        valid = true;
    }

    private ImageStage view(ByteBuffer push) {
        push.putInt(4, PrimaryPass.denoiseView());
        if (lastView == null) lastView = new ImageStage("denoise_filter.comp", "denoise view", 6, 1, true, 16, 1, "LAST", "VIEW");
        return lastView;
    }

    private static void barrier(VkCommandBuffer cb, MemoryStack stack) {
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
    }

    private void closeImages() {
        for (StorageImages[] set : new StorageImages[][]{history, temp, tiles}) for (int i = 0; i < 2; i++) if (set[i] != null) { set[i].close(); set[i] = null; }
    }

    @Override
    public void close() {
        closeImages();
        temporal.close(); first.close(); middle.close(); last.close();
        if (lastView != null) lastView.close();
        for (int s = 0; s < ubo.length; s++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), ubo[s], uboAlloc[s]);
    }
}
