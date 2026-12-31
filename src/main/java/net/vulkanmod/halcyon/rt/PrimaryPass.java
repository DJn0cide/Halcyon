package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.vulkanmod.gl.VkGlTexture;
import net.vulkanmod.halcyon.material.Material;
import net.vulkanmod.halcyon.material.Materials;
import net.vulkanmod.halcyon.material.PbrAtlas;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import net.vulkanmod.vulkan.texture.SamplerManager;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;

/**
 * The primary pass (docs/plans/M2/gbuffer.md, 2.6): after the frame's top level is built, one ray per pixel writes the
 * G-buffer, compares its distance with the raster depth buffer, and draws a debug view over the frame when one is
 * selected. Off unless -Dhalcyon.rt.primary=true or a debug view is chosen (-Dhalcyon.rt.debugView=name).
 *
 * <p>The raster depth is read after the main render pass; the camera is the one the game used (FrameCamera), or a
 * debug camera (setCamera) to look at what the structure holds outside the player's view.
 */
public final class PrimaryPass {
    public static final String[] VIEWS = {"off", "albedo", "normal", "depth", "material", "kind", "motion", "depthdiff", "solid", "instance", "rasterz", "sunvis", "shaded", "reference", "flags", "jitter",
            "sigdiff", "sigdiffuse", "sigspec", "sigblock", "sigvis", "dnage", "dnnoise", "cells"};
    /** The views from here on show the denoiser's state in the shaded view's place: frames averaged, noise left (denoise_filter.comp, VIEW). */
    private static final int DENOISE_VIEWS = 21;
    /** The ray traced picture ("shaded") is what the game shows; "off" is the raster one. Bench scenes say what they want and start from "off". */
    public static volatile int debugView = parseView(System.getProperty("halcyon.rt.debugView", System.getProperty("halcyon.bench.scene") == null ? "shaded" : "off"));
    private static final boolean PRIMARY = Boolean.getBoolean("halcyon.rt.primary");
    private static final float RAY_LENGTH = 4096f;
    /** -PhalcyonJitter: the primary sample moves inside its pixel each frame (Halton 2,3), motion vectors stay jitter free (docs/plans/M4/motion.md). */
    private static boolean upscaleReset = true;   // the upscaler drops its history on the next frame (size change, first frame)
    public static final boolean JITTER = Boolean.getBoolean("halcyon.rt.jitter");
    /** Jitter phases: FSR's rule 8 x (display / render)^2, 18 at Quality; -Dhalcyon.rt.jitterPhases overrides. */
    public static final int JITTER_PHASES = Integer.getInteger("halcyon.rt.jitterPhases", 18);
    private static int jitterFrame;
    private static float jitterX, jitterY, prevJitterX, prevJitterY;
    private static final int COUNTERS = 64;
    private static final int UBO_BYTES = 432 + Hulls.BYTES;   // the frame block: matrices, camera, dims, atlas, eye offset, jitter, entity history, wet ground (at 400), hulls (at 432)

    /** Debug camera: x, y, z, yaw, pitch (degrees, the game's convention); null uses the player's camera. */
    private static volatile double[] camera;

    private static GBuffer gbuffer;
    private static long layout, pipelineLayout, module, pipeline, pool, sampler;
    private static long[] sets, uboBuf, uboAlloc, uboPtr, matBuf, matAlloc, matPtr, areaBuf, areaAlloc, areaPtr, cntBuf, cntAlloc, cntPtr;
    private static boolean[] cntUsed;
    private static boolean failed, depthCaptured;
    private static final Stats stats = new Stats();

    private PrimaryPass() {}

    /** Counters of the depth comparison and timing, summed over the frames since resetStats(). */
    public static final class Stats {
        public long frames;
        public final long[] counters = new long[COUNTERS];
        public double cpuMsSum, cpuMsMax;
        public long gpuSamples;
        public double gpuMsSum, gpuMsMax;   // the pass on the GPU: counter clear, dispatch, debug blit (AccelFrame's own span)
    }

    private static boolean dispatched, shown, announced;

    /** True when the last record() put its picture on the screen (FinalImage). */
    static boolean shownLastRecord() { return shown; }

    /** True when the last record() put a dispatch in the command buffer (AccelFrame reads its timestamps then). */
    public static boolean dispatchedLastRecord() { return dispatched; }

    public static void addGpuMs(double ms) {
        stats.gpuSamples++;
        stats.gpuMsSum += ms;
        stats.gpuMsMax = Math.max(stats.gpuMsMax, ms);
    }

    /** Halton sequence value of index i (1-based) in the given base, in [0, 1). */
    static float halton(int i, int base) {
        float f = 1f, r = 0f;
        for (; i > 0; i /= base) {
            f /= base;
            r += f * (i % base);
        }
        return r;
    }

    /** The sub-pixel offset of frame n in pixels, in [-0.5, 0.5): phase (n mod phases) + 1 of Halton(2, 3). */
    static float[] jitterOf(int n, int phases) {
        int i = (n % phases) + 1;
        return new float[]{halton(i, 2) - 0.5f, halton(i, 3) - 0.5f};
    }

    public static int parseView(String s) {
        for (int i = 0; i < VIEWS.length; i++) if (VIEWS[i].equalsIgnoreCase(s)) return i;
        try {
            return Math.max(0, Math.min(VIEWS.length - 1, Integer.parseInt(s)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** On with -PhalcyonPrimary, or whenever a debug view is selected (by flag or by a bench scene). */
    public static boolean enabled() { return AccelFrame.ENABLED && (PRIMARY || debugView != 0); }

    public static void setCamera(double[] pose) { camera = pose; }
    public static int bounces() { return ShadePass.bounces(); }
    /** The reference view starts averaging again. */
    public static void resetAccumulation() { ShadePass.resetAccumulation(); }
    /** How often the time of day has jumped so far (SkyPass). */
    public static int sunJumps() { return SkyPass.jumps; }
    /** Frames in the reference average so far. */
    public static int referenceFrames() { return ShadePass.accumulatedFrames(); }
    /** The view the passes draw: the denoiser's own views are the shaded view with another last filter pass. */
    static int drawnView() { return debugView == DENOISE_VIEWS || debugView == DENOISE_VIEWS + 1 ? ShadePass.SHADED : debugView; }
    /** 0: the picture, 1: frames averaged, 2: noise left. */
    static int denoiseView() { return drawnView() == debugView ? 0 : debugView - DENOISE_VIEWS + 1; }

    public static boolean referenceView() { return debugView == ShadePass.REFERENCE; }
    public static GBuffer gbuffer() { return gbuffer; }
    public static Stats stats() { return stats; }
    public static boolean failed() { return failed; }

    public static void resetStats() {
        stats.frames = 0;
        worstLost[0] = worstLost[1] = 0;
        java.util.Arrays.fill(stats.counters, 0);
        stats.cpuMsSum = stats.cpuMsMax = 0;
        stats.gpuSamples = 0;
        stats.gpuMsSum = stats.gpuMsMax = 0;
        ShadePass.resetStats();
        LightList.resetStats();
        LightCells.resetStats();
        SkyPass.resetStats();
        FarPass.resetStats();
        CloudPass.resetStats();
        NearAir.resetStats();
        UpscalePass.resetStats();
        DenoisePass.resetStats();
    }

    /** Where the eye is, relative to the camera position, from the inverse of projection * view (bobbing included). */
    static org.joml.Vector3f eyeOffset(Matrix4f invViewProj) {
        org.joml.Vector4f c = invViewProj.getColumn(2, new org.joml.Vector4f());
        return new org.joml.Vector3f(c.x / c.w, c.y / c.w, c.z / c.w);
    }

    /** The viewing matrices of the frame: the game's, or the debug camera's (no previous frame then). */
    private static void matrices(Matrix4f view, Matrix4f proj, Matrix4f prevViewProj, double[] cam, boolean[] hasPrev) {
        double[] pose = camera;
        if (pose == null) {
            view.set(FrameCamera.view);
            proj.set(FrameCamera.proj);
            cam[0] = FrameCamera.x;
            cam[1] = FrameCamera.y;
            cam[2] = FrameCamera.z;
            hasPrev[0] = FrameCamera.hadPrevious;
            new Matrix4f(FrameCamera.prevProj).mul(FrameCamera.prevView, prevViewProj);
            cam[3] = FrameCamera.x - FrameCamera.prevX;
            cam[4] = FrameCamera.y - FrameCamera.prevY;
            cam[5] = FrameCamera.z - FrameCamera.prevZ;
        } else {
            Quaternionf q = new Quaternionf().rotationYXZ((float) Math.PI - (float) Math.toRadians(pose[3]),
                    (float) -Math.toRadians(pose[4]), 0f);
            view.rotation(q.conjugate());
            proj.set(FrameCamera.proj);
            cam[0] = pose[0];
            cam[1] = pose[1];
            cam[2] = pose[2];
            hasPrev[0] = false;
            prevViewProj.identity();
            cam[3] = cam[4] = cam[5] = 0;
        }
    }

    private static void init() {
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        int frames = Math.max(1, Renderer.getFramesNum());
        String source = ShaderSource.load("primary.comp");
        SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("primary.comp", source, SPIRVUtils.ShaderKind.COMPUTE_SHADER);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int[] types = {VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE};
            var bindings = VkDescriptorSetLayoutBinding.calloc(types.length, stack);
            for (int i = 0; i < types.length; i++)
                bindings.get(i).binding(i).descriptorType(types[i]).descriptorCount(i == ENTITY_TEXTURES ? EntityCapture.TEXTURES : 1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .pBindings(bindings), null, p), "primary set layout");
            layout = p.get(0);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pSetLayouts(stack.longs(layout)), null, p), "primary pipeline layout");
            pipelineLayout = p.get(0);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p),
                    "primary shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            ci.get(0).flags(PipelineStats.flags());
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "primary pipeline");
            pipeline = p.get(0);
            PipelineStats.report("primary", pipeline);

            var sizes = VkDescriptorPoolSize.calloc(5, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).descriptorCount(frames);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(frames);
            sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(4 * frames);
            sizes.get(3).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount((4 + EntityCapture.TEXTURES) * frames);
            sizes.get(4).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(11 * frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames)
                    .pPoolSizes(sizes), null, p), "primary pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                        .descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "primary set");
                sets[s] = p.get(0);
            }
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_NEAREST)
                    .minFilter(VK_FILTER_NEAREST).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE),
                    null, p), "depth sampler");
            sampler = p.get(0);
        }
        uboBuf = new long[frames]; uboAlloc = new long[frames]; uboPtr = new long[frames];
        matBuf = new long[frames]; matAlloc = new long[frames]; matPtr = new long[frames];
        areaBuf = new long[frames]; areaAlloc = new long[frames]; areaPtr = new long[frames];
        cntBuf = new long[frames]; cntAlloc = new long[frames]; cntPtr = new long[frames];
        cntUsed = new boolean[frames];
        for (int s = 0; s < frames; s++) {
            long[] u = createBuffer(allocator, 4096, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, true);
            uboBuf[s] = u[0]; uboAlloc[s] = u[1]; uboPtr[s] = u[2];
            long[] m = createBuffer(allocator, Materials.MAX_ROWS * 8L, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, true);
            matBuf[s] = m[0]; matAlloc[s] = m[1]; matPtr[s] = m[2];
            long[] a = createBuffer(allocator, AREA_TABLE * 8L, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, true);
            areaBuf[s] = a[0]; areaAlloc[s] = a[1]; areaPtr[s] = a[2];
            long[] c = createReadback(allocator, COUNTERS * 4L, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT);
            cntBuf[s] = c[0]; cntAlloc[s] = c[1]; cntPtr[s] = c[2];
        }
    }

    /** Records the pass into the frame's command buffer, after the top level is built and before the present transition. */
    public static void record(VkCommandBuffer cb, int slot, SceneAccel scene) {
        dispatched = shown = false;
        ShadePass.newRecord();
        SkyPass.newRecord();
        if (!enabled() || failed || !FrameCamera.valid || scene.liveTable() == 0 || !Float.isFinite(FrameCamera.proj.m00())
                || !Float.isFinite(FrameCamera.proj.m11())) return;   // the title screen's panorama has no usable projection
        long t0 = System.nanoTime();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDevice dev = Vulkan.getVkDevice();
            SwapChain swap = Renderer.getInstance().getSwapChain();
            int dw = swap.getWidth(), dh = swap.getHeight();
            int w = UpscalePass.renderSize(dw, true), h = UpscalePass.renderSize(dh, false);   // the rays run at the render size, the raster at the display size
            boolean relief = TraceQuality.deepFaces() && PbrAtlas.active();
            if (sets == null) init();
            if (gbuffer == null || gbuffer.width != w || gbuffer.height != h || gbuffer.displayWidth != dw || gbuffer.displayHeight != dh || gbuffer.relief != relief) {
                if (gbuffer != null) gbuffer.close();
                gbuffer = new GBuffer(w, h, swap.getDepthAttachment().format, dw, dh, relief);
                upscaleReset = true;
            }
            readCounters(slot);

            // ---- per frame data: camera, materials, where each chunk area's vertex buffer is now
            if (AreaAddresses.count() > AREA_TABLE) throw new IllegalStateException("more than " + AREA_TABLE + " chunk areas");
            AreaAddresses.snapshot(MemoryUtil.memByteBuffer(areaPtr[slot], (int) (AREA_TABLE * 8L)), buf -> AccelUtil.bufferAddress(dev, buf));   // kept per area, never per buffer: a freed buffer's handle can come back

            Matrix4f view = new Matrix4f(), proj = new Matrix4f(), prevViewProj = new Matrix4f();
            double[] cam = new double[6];
            boolean[] hasPrev = new boolean[1];
            matrices(view, proj, prevViewProj, cam, hasPrev);
            Matrix4f viewProj = new Matrix4f(proj).mul(view);
            Matrix4f invViewProj = new Matrix4f(viewProj).invert();
            Matrix4f invProj = new Matrix4f(proj).invert();
            VulkanImage atlasImage = atlas();
            long ubo = uboPtr[slot];
            ByteBuffer bb = MemoryUtil.memByteBuffer(ubo, 4096).order(ByteOrder.nativeOrder());
            invViewProj.get(0, bb);
            prevViewProj.get(64, bb);
            invProj.get(128, bb);
            float spread = 2f / (proj.m11() * h);
            // The view bobbing is a small shift of the eye that the game folds into its matrices (into the projection since 1.20):
            // rays start there, like the raster's. The eye is the point the whole matrix maps to clip w = 0: column 2 of its inverse.
            org.joml.Vector3f eye = eyeOffset(invViewProj);
            bb.putFloat(192, (float) (cam[0] - scene.rebaseX()) + eye.x).putFloat(196, (float) (cam[1] - scene.rebaseY()) + eye.y)
                    .putFloat(200, (float) (cam[2] - scene.rebaseZ()) + eye.z).putFloat(204, spread);
            bb.putFloat(208, (float) cam[3]).putFloat(212, (float) cam[4]).putFloat(216, (float) cam[5])
                    .putFloat(220, hasPrev[0] ? 1f : 0f);
            long entryBase = SceneAccel.tableEntryBaseWords(scene);
            bb.putInt(224, w).putInt(228, h).putInt(232, drawnView()).putInt(236, (int) entryBase);
            bb.putFloat(240, atlasImage == null ? 1f : atlasImage.width).putFloat(244, atlasImage == null ? 1f : atlasImage.height)
                    .putFloat(248, depthCaptured && camera == null ? 1f : 0f).putFloat(252, (float) Math.max(RAY_LENGTH, FrameCamera.y + 2048));      // from high up the loaded chunks are further than that: they were a hole in far land
            WavePass.eye(cam[0] + eye.x, cam[1] + eye.y, cam[2] + eye.z, ShadePass.gameInWater());
            boolean panes = !depthWanted() && !ShadePass.cameraInWater() && GlassPass.on(drawnView()) && GlassNear.any() && glassReady(relief);      // from under water glass is a surface like any
            ShadePass.panes = panes;
            boolean noFlatSea = WavePass.wet() != null;
            bb.putFloat(256, eye.x).putFloat(260, eye.y).putFloat(264, eye.z).putFloat(268, noFlatSea || WavePass.over(cam[1] + eye.y) ? (float) (WavePass.level() - cam[1] - eye.y) : 0f);
            Hulls.put(bb, 432);
            prevJitterX = jitterX;
            prevJitterY = jitterY;
            int phases = JITTER ? JITTER_PHASES : UpscalePass.jitterPhases(dw);   // an upscaler that needs jitter turns it on by itself
            if (phases > 0) {
                float[] j = jitterOf(jitterFrame++, phases);
                jitterX = j[0];
                jitterY = j[1];
            } else {
                jitterX = jitterY = 0f;
            }
            bb.putFloat(272, jitterX).putFloat(276, jitterY).putFloat(280, prevJitterX).putFloat(284, prevJitterY);
            EntityCapture ents = EntityCapture.get();
            int histMask = camera == null && hasPrev[0] ? ents.historyMatches() : 0;
            long ha = ents.historyAddress(EntityCapture.ENTITY), hh = ents.historyAddress(EntityCapture.HAND);
            bb.putInt(288, (int) ha).putInt(292, (int) (ha >>> 32)).putInt(296, (int) hh).putInt(300, (int) (hh >>> 32));
            bb.putInt(304, histMask).putInt(308, (ShadePass.cameraInWater() ? 1 : 0) | (noFlatSea ? 2 : 0) | (panes ? 4 : 0) | (!noFlatSea && WavePass.over(cam[1] + eye.y) ? 8 : 0)).putInt(312, !PbrAtlas.active() ? 0 : 1 | (relief ? 2 : 0) | (relief && TraceQuality.parallax > 1 ? 4 : 0)).putFloat(316, TraceQuality.relief);
            bb.putFloat(320, SwayClock.wrap[0]).putFloat(324, SwayClock.wrap[1]).putFloat(328, SwayClock.wrap[2]).putFloat(332, SwayClock.radius);
            for (int i = 0; i < SwayWind.VALUES; i++) bb.putFloat(336 + 4 * i, SwayClock.now[i]).putFloat(368 + 4 * i, SwayClock.previous[i]);
            RainPass.soak(bb, slot, cam[0], cam[1], cam[2], ShadePass.cameraInWater() || SkyPass.airless());
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), uboAlloc[slot], 0, UBO_BYTES);
            int rows = Math.min(Materials.rowCount(), Materials.MAX_ROWS);
            waterRow = 0;
            for (int r = 0; r < rows; r++) {
                Material m = Materials.material(r);
                if (waterRow == 0 && m.medium() == Material.Medium.WATER) waterRow = r;
                int x = (m.roughness() & 255) | (m.metal() & 255) << 8 | (m.emission() & 255) << 16 | (m.medium().ordinal() & 255) << 24;
                MemoryUtil.memPutInt(matPtr[slot] + r * 8L, x);
                MemoryUtil.memPutInt(matPtr[slot] + r * 8L + 4, (m.flags() & 255) | (m.absorption() & 0xFFFFFF) << 8);
            }
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), matAlloc[slot], 0, Math.max(8, rows * 8L));

            // ---- descriptors
            var writes = VkWriteDescriptorSet.calloc(22, stack);
            ents.writeTextures(writes.get(16), sets[slot], ENTITY_TEXTURES, stack);
            var asWrite = VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).sType$Default()
                    .pAccelerationStructures(stack.longs(scene.liveHandle()));
            long set = sets[slot];
            writes.get(0).sType$Default().dstSet(set).dstBinding(0).descriptorCount(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).pNext(asWrite.address());
            buffer(writes.get(1), set, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, uboBuf[slot], UBO_BYTES, stack);
            buffer(writes.get(2), set, 2, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, scene.liveTable(), VK_WHOLE_SIZE, stack);
            if (atlasImage == null) throw new IllegalStateException("block atlas has no Vulkan image");
            sampled(writes.get(3), set, 3, atlasImage.getImageView(), atlasSampler(atlasImage), stack);
            sampled(writes.get(4), set, 4, gbuffer.rasterDepthView, sampler, stack);
            int[] targets = {GBuffer.HIT_T, GBuffer.BEHIND_T, GBuffer.ALBEDO, GBuffer.NORMAL, GBuffer.MATERIAL, GBuffer.IDS, GBuffer.MOTION};
            for (int i = 0; i < targets.length; i++)
                storageImage(writes.get(5 + i), set, 5 + i, gbuffer.view[targets[i]], stack);
            buffer(writes.get(12), set, 12, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, cntBuf[slot], COUNTERS * 4L, stack);
            buffer(writes.get(13), set, 13, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, matBuf[slot], VK_WHOLE_SIZE, stack);
            storageImage(writes.get(14), set, 14, gbuffer.view[GBuffer.DEBUG], stack);
            buffer(writes.get(15), set, 15, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, areaBuf[slot], AREA_TABLE * 8L, stack);
            sampled(writes.get(17), set, 17, PbrAtlas.material().getImageView(), atlasSampler(atlasImage), stack);
            sampled(writes.get(18), set, 18, PbrAtlas.normal().getImageView(), atlasSampler(atlasImage), stack);
            storageImage(writes.get(19), set, 19, gbuffer.view[GBuffer.SHADE_NORMAL], stack);
            storageImage(writes.get(20), set, 20, gbuffer.view[GBuffer.RELIEF], stack);
            storageImage(writes.get(21), set, 21, gbuffer.view[GBuffer.PANE], stack);
            vkUpdateDescriptorSets(dev, writes, null);

            // ---- commands
            gbuffer.recordInit(cb);
            vkCmdFillBuffer(cb, cntBuf[slot], 0, COUNTERS * 4L, 0);
            cntUsed[slot] = true;
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_READ_BIT)
                    .dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT | VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                    VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, depthWanted() ? checkPipeline() : panes ? throughGlass[relief ? 1 : 0].get("primary, through glass") : relief ? reliefPipeline() : pipeline);
            vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
            int gy = depthWanted() ? 8 : GROUP_Y;
            vkCmdDispatch(cb, (w + 7) / 8, (h + gy - 1) / gy, 1);
            AccelFrame.stamp(cb, slot, 11);
            net.vulkanmod.halcyon.prof.GpuTimers.mark("first rays");
            dispatched = true;
            depthCaptured = false;
            ents.recordHistory(cb, stack);   // keep this frame's entity vertices for the next frame's motion vectors
            UpscalePass.newRecord();
            int debugView = drawnView();
            boolean up = UpscalePass.wanted(debugView) && !ShadePass.signalsOn(debugView) && UpscalePass.ensure(w, h, dw, dh);
            if (up) UpscalePass.recordInit(cb, stack);
            ShadePass.upscaleView = up ? UpscalePass.sceneColorView() : 0;
            DenoisePass.newRecord();
            ShadePass.denoise = up && DenoisePass.wanted(debugView);
            if (!ShadePass.denoise) DenoisePass.close();
            FarPass.newRecord();
            CloudPass.newRecord();
            NearAir.newRecord();
            if (ShadePass.wants(debugView) && SkyPass.record(cb, slot, stack)) {
                if (up) FarPass.prepare(cb, slot, stack, gbuffer, invViewProj, prevViewProj, cam, hasPrev[0], eye, jitterX, jitterY);
                if (up) WavePass.record(cb, slot, stack, gbuffer);
                ShadePass.far = up && FarPass.inShading();
                ShadePass.record(cb, slot, scene, gbuffer, debugView, invViewProj, cam, uboBuf[slot], UBO_BYTES, matBuf[slot], areaBuf[slot],
                        AREA_TABLE * 8L, atlasImage, stack);
                net.vulkanmod.halcyon.prof.GpuTimers.mark("shade");
            }
            Denoiser.Frame frame = new Denoiser.Frame(w, h, view, proj, viewProj, invViewProj, prevViewProj, (float) cam[3], (float) cam[4], (float) cam[5],
                    jitterX, jitterY, prevJitterX, prevJitterY, upscaleReset || !hasPrev[0], ShadePass.cameraInWater());
            if (ShadePass.denoise && ShadePass.dispatchedLastRecord()) {
                AccelFrame.stamp(cb, slot, 12);
                net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "denoiser");
                DenoisePass.record(cb, slot, stack, new Denoiser.Inputs(ShadePass.signals(), gbuffer, UpscalePass.sceneColorImage(), UpscalePass.sceneColorView(), frame));
                AccelFrame.stamp(cb, slot, 13);
            }
            if (up && ShadePass.denoise && ShadePass.dispatchedLastRecord()) WaterPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), ShadePass.signals());
            if (up && ShadePass.dispatchedLastRecord()) FarPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), ShadePass.denoise ? ShadePass.signals() : null);
            if (up && ShadePass.dispatchedLastRecord()) WavePass.spray(cb, slot, stack, gbuffer, UpscalePass.sceneColorView());
            if (up && ShadePass.dispatchedLastRecord()) {
                boolean over = cam[1] + eye.y > CloudPass.foot();      // from above the clouds lie before the fog
                double[] at = {cam[0] + eye.x - scene.rebaseX(), cam[1] + eye.y - scene.rebaseY(), cam[2] + eye.z - scene.rebaseZ()};
                boolean within = NearAir.hasClouds();             // those close by are in the grid, which then lies before all others
                NearAir.place(slot, at);
                boolean marched = CloudPass.carriesFog();
                if (over && !within) NearAir.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), !marched);
                Lightning.update(cam[0], cam[1], cam[2]);
                CloudPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView());
                if (!over || within) NearAir.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), !over && !marched);
                if (ShadePass.denoise) GlassPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), ShadePass.paneLight(), ShadePass.paneBent());
                RainPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), FarPass.paramsAddress(slot), invViewProj, eye, cam[0] + eye.x, cam[1] + eye.y, cam[2] + eye.z,
                        ShadePass.cameraInWater() || SkyPass.airless());
            }
            if (up && ShadePass.dispatchedLastRecord()) LavaPass.record(cb, slot, stack, gbuffer, UpscalePass.sceneColorView(), invViewProj, eye, cam[0] + eye.x, cam[1] + eye.y, cam[2] + eye.z, jitterX, jitterY);
            if (up && ShadePass.dispatchedLastRecord()) {
                AccelFrame.stamp(cb, slot, 9);
                net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "upscaler and exposure");
                UpscalePass.record(cb, slot, stack, gbuffer, frame);
                net.vulkanmod.halcyon.prof.GpuTimers.mark("upscaler and exposure");
                AccelFrame.stamp(cb, slot, 10);
                upscaleReset = false;
            }
            if (debugView != 0) {   // the interface is drawn after this (FinalImage)
                shown = true;
                if (!announced) {
                    announced = true;
                    net.vulkanmod.Initializer.LOGGER.info("Halcyon: the ray traced picture is on screen (view {}, {}x{} to {}x{})", VIEWS[debugView], w, h, dw, dh);
                }
                FinalImage.viewProj.set(viewProj);
                FinalImage.invViewProj.set(invViewProj);
                FinalImage.eye.set(eye);
                FinalImage.jitterX = jitterX;
                FinalImage.jitterY = jitterY;
                if (UpscalePass.ranLastRecord()) blitDebug(cb, swap, UpscalePass.pictureImage(), dw, dh, dw, dh, stack);
                else blitDebug(cb, swap, gbuffer.image[GBuffer.DEBUG], w, h, dw, dh, stack);   // the other views are blitted up to the display size as they are
            }
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
        double ms = (System.nanoTime() - t0) * 1e-6;
        stats.cpuMsSum += ms;
        stats.cpuMsMax = Math.max(stats.cpuMsMax, ms);
    }

    /**
     * When the world and the hand are drawn: copies the raster depth buffer into the G-buffer's depth copy. The game clears the
     * depth buffer before it draws the GUI, so after the main pass it is gone. Ends the render pass for the copy and
     * rebinds the main target (the same path the game uses when it switches targets).
     */
    /** Chunk areas the table can hold (8 bytes each); the pass fails loudly beyond it. */
    private static final int AREA_TABLE = 16384;
    /** Hits without vertices (drawn grey) and with another chunk's vertices (scrambled), percent of the picture in the worst frame. Both must be 0. */
    private static final double[] worstLost = new double[2];
    private static boolean depthFrameDone;

    /** Far land is loaded in full, or there is none (the bench waits for it). */
    public static boolean farSettled() { return FarPass.settled(); }
    /** Bench scenes: FarPass.mode. */
    /** The sea here, for the overlay. */
    public static String waves() { return WavePass.text(); }
    private static int waterRow;
    /** The first material row that is water. */
    static int waterRow() { return waterRow; }
    public static void farMode(int mode) { FarPass.mode = mode; }
    /** Bench scenes: the same air everywhere, as "damp:0.95;wind:3" (HazeAir.parse); empty: as the world says. */
    public static void clouds(int mode) { CloudPass.mode = mode; }
    /** The height at which the game's rain and snow end (RainBelowCloudsM). */
    public static int rainTop() { return CloudPass.rainTop(); }
    public static void fixWeather(String text) { if (FarPass.MOD) HazeAir.fix(text); }
    /** The block textures changed: far land takes its colours from them. */
    public static void texturesChanged() { if (FarPass.MOD) FarLand.texturesChanged(); }

    /** A new world render starts: the next captureDepth() may copy again. */
    public static void newFrame() { depthFrameDone = false; }

    /** -Dhalcyon.rt.depthCheck, or a view that shows the comparison (depthdiff, rasterz): copy the raster depth and compare. */
    private static boolean depthWanted() { return DEPTH_CHECK || debugView == 7 || debugView == 10; }

    /**
     * The traced picture will cover this frame's raster one, so terrain need not be drawn twice. False when a view
     * compares with the raster's depth, and until the last frame's picture was really shown.
     */
    public static boolean coversTerrain() {
        return !failed && shown && debugView != 0 && !depthWanted() && enabled();
    }

    /** Rows of a workgroup in primary.comp without DEPTH_CHECK. */
    private static final int GROUP_Y = 4;
    private static final boolean DEPTH_CHECK = Boolean.getBoolean("halcyon.rt.depthCheck");
    private static long pipelineCheck, pipelineRelief;

    /** primary.comp with the comparison against the raster depth and its counters, built when first wanted. */
    private static long checkPipeline() {
        if (pipelineCheck == 0) pipelineCheck = variant("DEPTH_CHECK");
        return pipelineCheck;
    }

    /** primary.comp with parallax (relief.glsl), built when first wanted. */
    private static long reliefPipeline() {
        if (pipelineRelief == 0) pipelineRelief = variant("RELIEF");
        return pipelineRelief;
    }

    /** primary.comp for rays that go straight through plain glass, without and with parallax: only while there is any near. */
    @SuppressWarnings("unchecked")
    private static final ShaderAhead.Job<Long>[] throughGlass = new ShaderAhead.Job[2];
    private static boolean glassReady(boolean relief) {
        int i = relief ? 1 : 0;
        if (throughGlass[i] == null) throughGlass[i] = new ShaderAhead.Job<>(() -> relief ? variant("PANES", "RELIEF") : variant("PANES")).ahead();
        return ShadePass.glassReady() & throughGlass[i].ready();
    }

    private static long variant(String... define) {
        VkDevice dev = Vulkan.getVkDevice();
        SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("primary.comp", ShaderSource.load("primary.comp", define), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "primary module " + String.join(" ", define));
            long built = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(built).pName(stack.UTF8("main"));
            ci.get(0).flags(PipelineStats.flags());
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "primary pipeline " + String.join(" ", define));
            long made = p.get(0);
            PipelineStats.report("primary " + String.join(" ", define), made);
            vkDestroyShaderModule(dev, built, null);
            return made;
        }
    }

    public static void captureDepth() {
        if (depthFrameDone) return;
        if (!enabled() || failed || !FrameCamera.valid || !Float.isFinite(FrameCamera.proj.m00())) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Renderer r = Renderer.getInstance();
            VkCommandBuffer cb = Renderer.getCommandBuffer();
            if (cb == null || r.getBoundRenderPass() == null) return;
            SwapChain swap = r.getSwapChain();
            int w = swap.getWidth(), h = swap.getHeight();   // the display size: this copies the raster's depth
            int rw = UpscalePass.renderSize(w, true), rh = UpscalePass.renderSize(h, false);
            if (gbuffer == null || gbuffer.width != rw || gbuffer.height != rh || gbuffer.displayWidth != w || gbuffer.displayHeight != h) {
                if (gbuffer != null) gbuffer.close();
                gbuffer = new GBuffer(rw, rh, swap.getDepthAttachment().format, w, h, TraceQuality.deepFaces() && PbrAtlas.active());
                upscaleReset = true;
            }
            if (!depthWanted()) {   // nothing compares: no copy, and the render pass is not broken up
                depthFrameDone = true;
                return;
            }
            VulkanImage depth = swap.getDepthAttachment();
            r.endRenderPass(cb);
            int aspect = VulkanImage.getAspect(depth.format);
            depthBarrier(cb, depth, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT, VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT, stack);
            var toDst = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_READ_BIT)
                    .dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                    .newLayout(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(gbuffer.rasterDepth);
            toDst.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).levelCount(1).layerCount(1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, null, toDst);
            var copy = VkImageCopy.calloc(1, stack);
            copy.srcSubresource().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).layerCount(1);
            copy.dstSubresource().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).layerCount(1);
            copy.extent().set(w, h, 1);
            vkCmdCopyImage(cb, depth.getId(), VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, gbuffer.rasterDepth,
                    VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copy);
            var toRead = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                    .dstAccessMask(VK_ACCESS_SHADER_READ_BIT).oldLayout(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    .newLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(gbuffer.rasterDepth);
            toRead.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).levelCount(1).layerCount(1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, toRead);
            depthBarrier(cb, depth, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT,
                    VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT, VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT
                            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT, stack);
            r.getMainPass().rebindMainTarget();
            depthCaptured = true;
            depthFrameDone = true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
    }

    /**
     * The rays' own sampler for the block atlas: sharp texels, all mip levels. Never the texture's current one, which is whatever the last raster draw set: with it
     * the shadows of grass, sugar cane and glass were solid blocks or right, depending on what had been drawn before.
     */
    static long atlasSampler(VulkanImage atlas) {
        return SamplerManager.getTextureSampler((byte) (atlas.mipLevels - 1), (byte) (SamplerManager.USE_MIPMAPS_BIT | SamplerManager.MIPMAP_LINEAR_FILTERING_BIT));
    }

    private static VulkanImage atlas() {
        var tex = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        var gl = VkGlTexture.getTexture(tex.getId());
        return gl == null ? null : gl.getVulkanImage();
    }

    static void sampledAtlas(VkWriteDescriptorSet w, long set, int binding, MemoryStack stack) {
        VulkanImage a = atlas();
        sampled(w, set, binding, a.getImageView(), atlasSampler(a), stack);
    }

    /** primary.comp's binding of the mobs' textures (EntityCapture). */
    private static final int ENTITY_TEXTURES = 16;

    static void buffer(VkWriteDescriptorSet w, long set, int binding, int type, long buf, long range, MemoryStack stack) {
        w.sType$Default().dstSet(set).dstBinding(binding).descriptorCount(1).descriptorType(type)
                .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(buf).offset(0).range(range));
    }

    static void sampled(VkWriteDescriptorSet w, long set, int binding, long view, long samp, MemoryStack stack) {
        w.sType$Default().dstSet(set).dstBinding(binding).descriptorCount(1)
                .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(view).sampler(samp)
                        .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL));
    }

    /** A sampled image that stays in GENERAL (the sky tables are written and sampled by compute passes). */
    static void sampledGeneral(VkWriteDescriptorSet w, long set, int binding, long view, long samp, MemoryStack stack) {
        w.sType$Default().dstSet(set).dstBinding(binding).descriptorCount(1)
                .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(view).sampler(samp).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
    }

    static void storageImage(VkWriteDescriptorSet w, long set, int binding, long view, MemoryStack stack) {
        w.sType$Default().dstSet(set).dstBinding(binding).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE)
                .pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(view).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
    }

    static void depthBarrier(VkCommandBuffer cb, VulkanImage depth, int from, int to, int srcStage, int srcAccess,
                                     int dstStage, int dstAccess, MemoryStack stack) {
        int aspect = VulkanImage.getAspect(depth.format);
        var b = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(srcAccess).dstAccessMask(dstAccess)
                .oldLayout(from).newLayout(to).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(depth.getId());
        b.get(0).subresourceRange().aspectMask(aspect).levelCount(1).layerCount(1);
        vkCmdPipelineBarrier(cb, srcStage, dstStage, 0, null, null, b);
    }

    /** Copies the debug image over the swapchain image (blit converts the format) and leaves it ready for presenting. */
    private static void blitDebug(VkCommandBuffer cb, SwapChain swap, long src, int sw, int sh, int w, int h, MemoryStack stack) {
        var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                .dstAccessMask(VK_ACCESS_TRANSFER_READ_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, barrier, null, null);
        VulkanImage color = swap.getColorAttachment();
        color.transitionImageLayout(stack, cb, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        var region = VkImageBlit.calloc(1, stack);
        region.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        region.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        region.srcOffsets(0).set(0, 0, 0);
        region.srcOffsets(1).set(sw, sh, 1);
        region.dstOffsets(0).set(0, 0, 0);
        region.dstOffsets(1).set(w, h, 1);
        vkCmdBlitImage(cb, src, VK_IMAGE_LAYOUT_GENERAL, color.getId(),
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, region, VK_FILTER_NEAREST);
    }

    private static void readCounters(int slot) {
        if (!cntUsed[slot]) return;
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), cntAlloc[slot], 0, COUNTERS * 4L);
        long seen = 0;
        for (int i = 1; i < 6; i++) seen += MemoryUtil.memGetInt(cntPtr[slot] + i * 4L) & 0xFFFFFFFFL;
        for (int i = 0; i < 2 && seen > 0; i++)
            worstLost[i] = Math.max(worstLost[i], 100.0 * (MemoryUtil.memGetInt(cntPtr[slot] + (6 + i) * 4L) & 0xFFFFFFFFL) / seen);
        for (int i = 0; i < COUNTERS; i++) stats.counters[i] += MemoryUtil.memGetInt(cntPtr[slot] + i * 4L) & 0xFFFFFFFFL;
        stats.frames++;
        cntUsed[slot] = false;
    }

    /** The depth comparison in the bench report: pixels by class, differences by size, mismatches and extras by kind. */
    public static Map<String, Object> report() {
        long[] c = stats.counters;
        Map<String, Object> m = new LinkedHashMap<>();
        long frames = Math.max(1, stats.frames);
        long compared = c[2] + c[3];
        long all = c[1] + c[2] + c[3] + c[4] + c[5];
        m.put("frames", stats.frames);
        m.put("pixelsPerFrame", all / frames);
        m.put("bothHit", compared / frames);
        m.put("bothMiss", c[1] / frames);
        m.put("handSkipped", c[0] / frames);
        m.put("matchWithinTolerance", c[2] / frames);
        m.put("mismatch", c[3] / frames);
        m.put("rayOnlyHit", c[4] / frames);
        m.put("rasterOnlyHit", c[5] / frames);
        m.put("mismatchPercent", all == 0 ? -1 : Math.round(10000.0 * (c[3] + c[4] + c[5]) / all) / 100.0);
        String[] buckets = {"<0.02", "<0.05", "<0.15", "<0.5", "<1", "<4", ">=4"};
        Map<String, Long> hist = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) hist.put(buckets[i], c[8 + i] / frames);
        m.put("differenceBuckets", hist);
        m.put("noVerticesWorstPercent", Math.round(1000 * worstLost[0]) / 1000.0);
        m.put("wrongVerticesWorstPercent", Math.round(1000 * worstLost[1]) / 1000.0);
        m.put("mismatchByKind", byKind(c, 16, frames));
        m.put("rayOnlyByKind", byKind(c, 24, frames));
        Map<String, Long> rasterDist = new LinkedHashMap<>();
        for (int i = 0; i < 8; i++) rasterDist.put((i * 64) + "-" + (i * 64 + 63), c[32 + i] / frames);
        m.put("rasterOnlyByDistance", rasterDist);
        m.put("hitsByKind", byKind(c, 40, frames));
        Map<String, Long> way = new LinkedHashMap<>();
        String[] wn = {"rayNearer<1", "rayFarther<1", "rayNearer>=1", "rayFarther>=1", "raster<32", "raster<64", "raster<128", "raster>=128", "mismatchFront", "mismatchBack", "hitFront", "hitBack", "mismatchFoliage", "mismatchOther", "matchFoliage", "matchOther"};
        for (int i = 0; i < 16; i++) way.put(wn[i], c[48 + i] / frames);
        m.put("mismatchWhere", way);
        m.put("gpuMsPerFrame", stats.gpuSamples == 0 ? 0 : Math.round(stats.gpuMsSum / stats.gpuSamples * 1000) / 1000.0);
        m.put("gpuMsMax", Math.round(stats.gpuMsMax * 1000) / 1000.0);
        int debugView = drawnView();
        if (ShadePass.wants(debugView)) {
            m.put("shadeGpuMsPerFrame", Math.round(ShadePass.gpuMsPerFrame() * 1000) / 1000.0);
            m.put("shadeGpuMsMax", Math.round(ShadePass.gpuMsMax() * 1000) / 1000.0);
            m.put("denoiser", DenoisePass.wanted(debugView) ? DenoisePass.kind.label : "Off");
            m.put("denoisePassesMs", DenoisePass.passMsPerFrame());
            m.put("denoiseGpuMsPerFrame", Math.round(DenoisePass.gpuMsPerFrame() * 1000) / 1000.0);
            m.put("denoiseMegabytes", (DenoisePass.bytes() + ShadePass.signalBytes()) >> 20);
            m.put("referenceFrames", ShadePass.accumulatedFrames());
            m.put("skyGpuMsPerFrame", Math.round(SkyPass.gpuMsPerFrame() * 1000) / 1000.0);
            float[] ex = UpscalePass.exposureStats();
            if (ex != null) {
                m.put("exposure", Math.round(ex[0] * 10000) / 10000.0);
                m.put("sceneLuminance", Math.round(ex[1] * 100000) / 100000.0);
                m.put("darkAdapted", Math.round(ex[2] * 1000) / 1000.0);
                m.put("glareLog2", Math.round(ex[3] * 100) / 100.0);
                m.put("postGpuMsPerFrame", Math.round(UpscalePass.gpuMsPerFrame() * 1000) / 1000.0);   // exposure, upscaler and tone curve
            }
            if (UpscalePass.active()) {
                m.put("upscaler", UpscalePass.kind.label + " " + UpscalePass.quality.label);
                m.put("upscaleGpuMsPerFrame", Math.round(UpscalePass.gpuMsPerFrame() * 1000) / 1000.0);   // the upscaler and the tonemap pass
                m.put("renderSize", gbuffer == null ? "" : gbuffer.width + "x" + gbuffer.height + " -> " + gbuffer.displayWidth + "x" + gbuffer.displayHeight);
            }
            if (FarPass.MOD) {
                m.put("farGpuMsPerFrame", Math.round(FarPass.gpuMsPerFrame() * 1000) / 1000.0);
                m.put("farTablesGpuMs", Math.round(FarPass.tableMsPerFrame() * 1000) / 1000.0);
                m.put("cloudTablesGpuMs", Math.round(CloudPass.tableMsPerFrame() * 1000) / 1000.0);
                m.put("cloudMarchGpuMs", Math.round(CloudPass.marchMsPerFrame() * 1000) / 1000.0);
                m.put("cloudLayGpuMs", Math.round(CloudPass.layMsPerFrame() * 1000) / 1000.0);
                m.put("fogGpuMs", Math.round(NearAir.gpuMsPerFrame() * 1000) / 1000.0);     // without its rays, which run beside the shading, and its map, which is in the tables
                m.put("farGpuMsMax", Math.round(FarPass.gpuMsMax() * 1000) / 1000.0);
                m.put("far", FarLand.get().report());
            }
            m.put("skyGpuMsMax", Math.round(SkyPass.gpuMsMax() * 1000) / 1000.0);
            if (RadianceCache.STATS) m.put("cacheStats", RadianceCache.stats());
            m.put("lightsUsed", LightList.used());
            m.put("lightTreeKB", LightList.entries() * 16 / 1024);
            m.put("lightCellRuns", LightCells.runs());
            m.put("lightScanMsMax", Math.round(LightList.scanMsMax() * 1000) / 1000.0);
            m.put("lightScanMsPerFrame", Math.round(LightList.scanMsPerFrame() * 1000) / 1000.0);
        }
        m.put("cpuMsPerFrame", stats.frames == 0 ? 0 : Math.round(stats.cpuMsSum / frames * 1000) / 1000.0);
        return m;
    }

    private static Map<String, Long> byKind(long[] c, int base, long frames) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (int k = 0; k < 7; k++) if (c[base + k] != 0) m.put(GBuffer.KIND_NAMES[k], c[base + k] / frames);
        return m;
    }

    public static void shutdown() {
        VkDevice dev = Vulkan.getVkDevice();
        ShadePass.shutdown();
        RainPass.close();
        LavaPass.close();
        DenoisePass.close();
        SkyPass.shutdown();
        FarPass.close();
        if (gbuffer != null) gbuffer.close();
        gbuffer = null;
        if (sets == null) return;
        vkDeviceWaitIdle(dev);
        long allocator = Vulkan.getAllocator();
        for (int s = 0; s < sets.length; s++) {
            Vma.vmaDestroyBuffer(allocator, uboBuf[s], uboAlloc[s]);
            Vma.vmaDestroyBuffer(allocator, matBuf[s], matAlloc[s]);
            Vma.vmaDestroyBuffer(allocator, areaBuf[s], areaAlloc[s]);
            Vma.vmaDestroyBuffer(allocator, cntBuf[s], cntAlloc[s]);
        }
        vkDestroySampler(dev, sampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        if (pipelineCheck != 0) {
            vkDestroyPipeline(dev, pipelineCheck, null);
            pipelineCheck = 0;
        }
        for (int i = 0; i < 2; i++) if (throughGlass[i] != null) {
            Long made = throughGlass[i].drop();
            if (made != null) vkDestroyPipeline(dev, made, null);
            throughGlass[i] = null;
        }
        if (pipelineRelief != 0) {
            vkDestroyPipeline(dev, pipelineRelief, null);
            pipelineRelief = 0;
        }
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        sets = null;
    }
}
