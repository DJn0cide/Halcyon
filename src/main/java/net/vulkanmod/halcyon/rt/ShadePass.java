package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.joml.Matrix4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;

/**
 * The shading pass (docs/plans/M3/shading.md, 3.1): after the primary pass has filled the G-buffer, lights every pixel
 * with the sun and a constant sky (shade.comp) and writes the result into the G-buffer's debug image, which PrimaryPass
 * blits to the screen. Views "shaded" (one sample per frame) and "reference" (samples averaged over frames, reset when
 * the camera, the view or the size changes; assumes a static world). Debug views until the Lighting page exists (3.4).
 * Shares the frame's uniform buffer, shading table, area table and material table with PrimaryPass.
 */
final class ShadePass {
    static final int SHADED = 12, REFERENCE = 13;
    private static final int PUSH_BYTES = 64, ENTITY_TEXTURES = 24;
    /** shade.comp's local_size (x, y): the dispatch divides the frame by it. */
    private static final int GROUP_X = 8, GROUP_Y = 4;
    /** -Dhalcyon.rt.seed: offsets the random sequence, so two runs can be compared as independent estimates. */
    private static final int SEED = Integer.getInteger("halcyon.rt.seed", 0);
    /** -Dhalcyon.rt.bounces: path vertices after the first surface in the shaded view (default 1); -Dhalcyon.rt.refBounces in the reference (default 6). */
    private static final int BOUNCES = Math.max(0, Integer.getInteger("halcyon.rt.bounces", 1));
    /** -Dhalcyon.rt.bounceAblate (dev): bit 0 no block light, bit 1 no sun ray, bit 2 bounce rays stop at 48 blocks; at the bounce vertex only. */
    private static final int ABLATE = Integer.getInteger("halcyon.rt.bounceAblate", 0);
    /** -Dhalcyon.rt.furnace: the white furnace energy test (shade.comp, docs/plans/M3/furnace.md). */
    static boolean cameraInWater() {
        Boolean waves = WavePass.wet();
        return waves != null ? waves : gameInWater();
    }
    static boolean gameInWater() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.gameRenderer != null && mc.gameRenderer.getMainCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.WATER;
    }

    /** -Dhalcyon.rt.waterLayers: water/glass crossings one ray may bend or reflect at (docs/plans/M4/water.md). */
    private static final int WATER_LAYERS = Math.max(0, Integer.getInteger("halcyon.rt.waterLayers", 4));
    static final boolean FURNACE = Boolean.getBoolean("halcyon.rt.furnace");
    private static final int REF_BOUNCES = Math.max(0, Integer.getInteger("halcyon.rt.refBounces", 6));

    /** -PhalcyonSignals: run the signal build of the shader (per-lobe radiance targets, docs/plans/M4/signals.md); the signal debug views imply it. */
    private static final boolean SIGNALS = Boolean.getBoolean("halcyon.rt.signals");
    private static SignalTargets signals;
    /** Set by PrimaryPass before record: a denoiser takes the signals and writes the picture. */
    static boolean denoise;
    /** Set by PrimaryPass before record: rays that leave the loaded chunks look at far land (FARLAND in shade.comp). */
    static boolean far;
    static SignalTargets signals() { return signals; }
    /** Set by PrimaryPass before record: the render-size HDR image the upscaler reads (the UPSCALE build writes it in place of the 8 bit debug image); 0 = none. */
    static long upscaleView;

    /** True when this view runs the signal build of the shader (the upscaler is not used with it). */
    static boolean signalsOn(int view) { return SIGNALS || view >= SIGNAL_VIEW; }

    private static long layout, pipelineLayout, module, pipeline, pool, accum, accumView, accumAlloc;
    private static long[] sets;
    private static int accumW, accumH, accumulated, frame, lastView = -1;
    private static float[] lastCam;
    private static boolean accumInit, failed, dispatched;
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private ShadePass() {}

    static boolean wants(int view) { return view == SHADED || view == REFERENCE || view >= SIGNAL_VIEW; }
    /** First debug view number drawn from the signals (sigdiff, sigdiffuse, sigspec, sigblock, sigvis); the primary pass draws 14 and 15. */
    static final int SIGNAL_VIEW = 16;
    static boolean dispatchedLastRecord() { return dispatched; }
    /** Called when a frame's recording starts, so a frame that skips the pass does not report the last one's dispatch. */
    static void newRecord() { dispatched = false; }
    /** Frames averaged into the reference so far (0 when not in reference mode). */
    static int accumulatedFrames() { return accumulated; }
    /** The reference starts over (anything it averages changed: blocks, chunks, settings, a new scene). */
    static void resetAccumulation() { accumulated = 0; }
    private static long accumDayTime;

    public static int bounces() { return BOUNCES; }

    static void addGpuMs(double ms) {
        gpuSamples++;
        gpuMsSum += ms;
        gpuMsMax = Math.max(gpuMsMax, ms);
    }

    static void resetStats() {
        RadianceCache.resetStats();
        gpuSamples = 0;
        gpuMsSum = gpuMsMax = 0;
    }

    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }
    /** Video memory of the signal targets (0 when the signal build never ran). */
    static long signalBytes() { return (signals == null ? 0 : signals.bytes()) + (sun == null ? 0 : sun.bytes()) + (pane == null ? 0 : pane.bytes()) + (rest == null ? 0 : rest[2]); }

    /** The defines of a shading build: LEAN (no test switches) unless the furnace test or a dev ablation asks for them. */
    private static String[] variant(String... defines) {
        if (RadianceCache.STATS) { defines = java.util.Arrays.copyOf(defines, defines.length + 1); defines[defines.length - 1] = "RC_STATS"; }
        if (FURNACE || ABLATE != 0) return defines;
        String[] all = java.util.Arrays.copyOf(defines, defines.length + 1);
        all[defines.length] = "LEAN";
        return all;
    }

    private static void init() {
        VkDevice dev = Vulkan.getVkDevice();
        SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("shade.comp", ShaderSource.load("shade.comp", variant()), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
        int frames = Math.max(1, Renderer.getFramesNum());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int[] types = {VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE};   // 39 to 43: NearAir, 46: the haze by direction, 47, 48 and 50: plain glass
            var bindings = VkDescriptorSetLayoutBinding.calloc(types.length, stack);
            for (int i = 0; i < types.length; i++)
                bindings.get(i).binding(i).descriptorType(types[i]).descriptorCount(i == ENTITY_TEXTURES ? EntityCapture.TEXTURES : 1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings),
                    null, p), "shade set layout");
            layout = p.get(0);
            var push = VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(PUSH_BYTES);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pSetLayouts(stack.longs(layout)).pPushConstantRanges(push), null, p), "shade pipeline layout");
            pipelineLayout = p.get(0);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p),
                    "shade shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            ci.get(0).flags(PipelineStats.flags());
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "shade pipeline");
            pipeline = p.get(0);
            PipelineStats.report("shade", pipeline);

            var sizes = VkDescriptorPoolSize.calloc(5, stack);   // 2 uniform buffers, 4 samplers (atlas, material maps, sky view, transmittance)
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).descriptorCount(frames);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(2 * frames);
            sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(9 * frames);
            sizes.get(3).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(((int) java.util.Arrays.stream(types).filter(t -> t == VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).count() - 1 + EntityCapture.TEXTURES) * frames);
            sizes.get(4).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount((int) java.util.Arrays.stream(types).filter(t -> t == VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).count() * frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames)
                    .pPoolSizes(sizes), null, p), "shade pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                        .descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "shade set");
                sets[s] = p.get(0);
            }
        }
    }

    private static void ahead(String[] first, String... defines) {
        String[] all = java.util.Arrays.copyOf(first, first.length + defines.length);
        System.arraycopy(defines, 0, all, first.length, defines.length);
        ahead(all);
    }
    /** Another build of the shade shader, compiled the first time it is needed: SIGNALS (per-lobe targets), + DENOISED (nothing else), UPSCALE (linear HDR colour out). */
    private static long build(String[] first, String... defines) {
        String[] all = java.util.Arrays.copyOf(first, first.length + defines.length);
        System.arraycopy(defines, 0, all, first.length, defines.length);
        return build(all);
    }
    private static long build(String... defines) {
        String name = String.join(" ", defines);
        return builds.computeIfAbsent(name, n -> new ShaderAhead.Job<>(() -> make(n, defines))).get("shade " + name);
    }
    /** The builds that share the screen: what stands in air or water, what light goes through, and the sun's rays before them. under: the eye is in water. */
    private static String opaque(String kind, boolean under, boolean cache, String relief) { return (kind + " OPAQUE" + (under ? " UNDER" : "") + (cache ? " SUN_SPLIT" : "") + relief).trim(); }
    private static String[] clear(String kind, boolean under) { return (kind + (under ? " CLEAR UNDER" : " CLEAR SUN_WATER")).trim().split(" "); }
    private static String[] sunPass(String[] land, boolean under, boolean cache, boolean relief) {
        return (String.join(" ", land) + " OPAQUE SUN_PASS" + (under ? " UNDER" : "") + (!cache ? " ONLY_WATER" : relief ? " RELIEF" : "")).trim().split(" ");
    }
    /** Which build the others were asked for by. */
    private static String aheadOf;
    /** Will be needed: built on another thread. */
    private static void ahead(String... defines) {
        String name = String.join(" ", defines);
        if (!builds.containsKey(name)) builds.put(name, new ShaderAhead.Job<>(() -> make(name, defines)).ahead());
    }
    private static long make(String name, String... defines) {
            VkDevice dev = Vulkan.getVkDevice();
            long since = System.nanoTime();
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("shade.comp", ShaderSource.load("shade.comp", variant(defines)), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                LongBuffer p = stack.mallocLong(1);
                check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "shade module " + name);
                long m = p.get(0);
                var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
                ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(m).pName(stack.UTF8("main"));
                ci.get(0).flags(PipelineStats.flags());
                check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "shade pipeline " + name);
                PipelineStats.report("shade " + name, p.get(0));
                vkDestroyShaderModule(dev, m, null);
                PipelineStats.built("shade " + name, since);
                return p.get(0);
            }
    }
    /** The first rays went straight through plain glass this frame (PrimaryPass); then what it mirrors is traced here and {@link GlassPass} lays it over the picture. */
    static boolean panes;
    private static String glassBuild;
    /** Is the build that traces what glass mirrors there? If not it is asked for; until then glass is drawn the old way, nothing waits. */
    static boolean glassReady() {
        if (glassBuild == null) return false;
        ahead(glassBuild.split(" "));
        return builds.get(glassBuild).ready();
    }
    private static StorageImages pane;
    static long paneLight() { return panes && pane != null ? pane.view[0] : 0; }
    /** Where the view that glass bends ends (paneBends in shade.comp). */
    static long paneBent() { return panes && pane != null ? pane.view[1] : 0; }

    /** What arrives of the sun's light at each pixel, while the sun has its own pass. */
    private static StorageImages sun;
    /** What of the sun's light reaches each surface seen, water's too (SUN_PASS); 0: not traced in this frame. */
    static long sunView() { return sun == null ? 0 : sun.view[0]; }
    /** The bounces left for REST_PASS: buffer, allocation, size (24 bytes a pixel: a picture full of mirrors lists them all). */
    private static long[] rest;

    private static void freeRest() {
        if (rest == null) return;
        vkDeviceWaitIdle(Vulkan.getVkDevice());
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), rest[0], rest[1]);
        rest = null;
    }

    private static final java.util.Map<String, ShaderAhead.Job<Long>> builds = new java.util.HashMap<>();

    /** The float image the reference accumulates into; created when first needed (59 MB at 2560x1440) and on resize or mode change. */
    private static void ensureAccum(int w, int h) {
        if (accum != 0 && accumW == w && accumH == h) return;
        freeAccum();
        long allocator = Vulkan.getAllocator();
        VkDevice dev = Vulkan.getVkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R32G32B32A32_SFLOAT)
                    .extent(e -> e.width(w).height(h).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pi = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(allocator, ii, ai, pi, pa, null), "create reference accumulation image");
            accum = pi.get(0);
            accumAlloc = pa.get(0);
            var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(accum).viewType(VK_IMAGE_VIEW_TYPE_2D)
                    .format(VK_FORMAT_R32G32B32A32_SFLOAT);
            vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(dev, vi, null, pi), "reference accumulation view");
            accumView = pi.get(0);
        }
        accumW = w;
        accumH = h;
        accumInit = false;
    }

    private static void freeAccum() {
        if (accum == 0) return;
        VkDevice dev = Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);
        vkDestroyImageView(dev, accumView, null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), accum, accumAlloc);
        accum = accumView = accumAlloc = 0;
    }

    /** Records the pass; the caller has just dispatched the primary pass. Returns false when it did not record. */
    static boolean record(VkCommandBuffer cb, int slot, SceneAccel scene, GBuffer g, int view, Matrix4f invViewProj, double[] cam,
                          long ubo, long uboRange, long mats, long areas, long areaRange, VulkanImage atlas, MemoryStack stack) {
        dispatched = false;
        PipelineStats.frame();
        if (failed || atlas == null || !SkyPass.ready()) return false;
        try {
            VkDevice dev = Vulkan.getVkDevice();
            if (sets == null) init();
            boolean reference = view == REFERENCE;
            boolean sig = signalsOn(view) || denoise;
            boolean up = upscaleView != 0 && !sig;
            if (sig) {
                if (signals == null || signals.width != g.width || signals.height != g.height) {
                    if (signals != null) signals.close();
                    signals = new SignalTargets(g.width, g.height);
                }
            } else if (signals != null) {   // switched off: give the memory back
                signals.close();
                signals = null;
            }
            ensureAccum(reference ? g.width : 1, reference ? g.height : 1);   // shaded mode binds a 1x1 stand-in: the binding needs a float image

            // the reference restarts whenever what it averages could have changed
            float[] now = new float[24];
            invViewProj.get(now);
            var level = net.minecraft.client.Minecraft.getInstance().level;
            long dayTime = level == null ? 0 : level.getDayTime();
            if (Math.abs(dayTime - accumDayTime) > 100) accumDayTime = dayTime;   // the sun moved (a time command, or five seconds of day)
            now[19] = accumDayTime;
            now[20] = (cameraInWater() ? 1 : 0) | (TraceQuality.shortBounce ? 2 : 0) | (TraceQuality.solidFarLeaves ? 4 : 0) | SwayClock.distance << 3;
            now[21] = TraceQuality.leafLight;
            now[22] = TraceQuality.leafScatter;
            now[23] = TraceQuality.reach();
            now[16] = (float) cam[0];
            now[17] = (float) cam[1];
            now[18] = (float) cam[2];
            boolean same = lastCam != null && java.util.Arrays.equals(lastCam, now) && lastView == view;
            lastCam = now;
            lastView = view;
            accumulated = same ? accumulated : 0;
            frame++;

            boolean cache = TraceQuality.radianceCache && !reference && !FURNACE;
            boolean under = cameraInWater();
            boolean split = (denoise || up) && !(under && Boolean.getBoolean("halcyon.oldUnder"));                         // two shaders that share the screen
            boolean sunPass = split && (cache || !under);                               // and the sun's rays before them (SUN_PASS in shade.comp); without the cache only water's
            if (sunPass) {
                if (sun == null || sun.width != g.width || sun.height != g.height) {
                    if (sun != null) sun.close();
                    sun = new StorageImages("sun", g.width, g.height, VK_FORMAT_R32_UINT);
                }
            } else if (sun != null) {
                sun.close();
                sun = null;
            }
            if (panes && (pane == null || pane.width != g.width || pane.height != g.height)) {
                if (pane != null) pane.close();
                pane = new StorageImages("pane light", g.width, g.height, VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R16G16B16A16_SFLOAT);
            }
            boolean restPass = cache && denoise;                 // and the few bounces the cache cannot answer after them (REST_PASS)
            long restBytes = 16 + 24L * g.width * g.height;
            if (!restPass) freeRest();
            else if (rest == null || rest[2] != restBytes) {
                freeRest();
                long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), restBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT, false);
                rest = new long[]{b[0], b[1], restBytes};
            }
            int signalCount = sig ? SignalTargets.COUNT : 0;
            var writes = VkWriteDescriptorSet.calloc(38 + signalCount + (sunPass ? 1 : 0) + (restPass ? 1 : 0) + (panes ? 3 : 0), stack);
            long set = sets[slot];
            var asWrite = VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).sType$Default()
                    .pAccelerationStructures(stack.longs(scene.liveHandle()));
            writes.get(0).sType$Default().dstSet(set).dstBinding(0).descriptorCount(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).pNext(asWrite.address());
            PrimaryPass.buffer(writes.get(1), set, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, ubo, uboRange, stack);
            PrimaryPass.buffer(writes.get(2), set, 2, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, scene.liveTable(), VK_WHOLE_SIZE, stack);
            PrimaryPass.sampled(writes.get(3), set, 3, atlas.getImageView(), PrimaryPass.atlasSampler(atlas), stack);
            PrimaryPass.buffer(writes.get(4), set, 4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, areas, areaRange, stack);
            PrimaryPass.buffer(writes.get(5), set, 5, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, mats, VK_WHOLE_SIZE, stack);
            int[] targets = {GBuffer.HIT_T, GBuffer.ALBEDO, GBuffer.NORMAL, GBuffer.MATERIAL, GBuffer.IDS};
            for (int i = 0; i < targets.length; i++) PrimaryPass.storageImage(writes.get(6 + i), set, 6 + i, g.view[targets[i]], stack);
            PrimaryPass.storageImage(writes.get(11), set, 11, accumView, stack);
            PrimaryPass.storageImage(writes.get(12), set, 12, up ? upscaleView : g.view[GBuffer.DEBUG], stack);
            PrimaryPass.buffer(writes.get(13), set, 13, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, SkyPass.ubo(slot), SkyPass.UBO, stack);
            PrimaryPass.sampledGeneral(writes.get(14), set, 14, SkyPass.skyViewView(), SkyPass.skyViewSampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(15), set, 15, SkyPass.transView(), SkyPass.sampler(), stack);
            var mc = net.minecraft.client.Minecraft.getInstance();
            int distance = mc.options.getEffectiveRenderDistance();
            LightList.update(slot, mc.level, distance, cam[0], cam[2], scene.rebaseX(), scene.rebaseY(), scene.rebaseZ());
            PrimaryPass.buffer(writes.get(16), set, 16, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, LightList.buffer(slot), LightList.bytes(slot), stack);
            if (level != null) GroundMap.update(level, distance, cam[0], cam[2]);
            PrimaryPass.buffer(writes.get(17), set, 23, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, GroundMap.buffer(), GroundMap.BYTES, stack);
            EntityCapture.get().writeTextures(writes.get(18), set, ENTITY_TEXTURES, stack);
            PrimaryPass.buffer(writes.get(19), set, 25, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, LightCells.buffer(), LightCells.BYTES, stack);
            PrimaryPass.buffer(writes.get(20), set, 26, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, RadianceCache.buffer(), RadianceCache.BYTES, stack);
            PrimaryPass.sampled(writes.get(21), set, 27, net.vulkanmod.halcyon.material.PbrAtlas.material().getImageView(), PrimaryPass.atlasSampler(atlas), stack);
            PrimaryPass.storageImage(writes.get(22), set, 28, g.view[GBuffer.SHADE_NORMAL], stack);
            PrimaryPass.sampled(writes.get(23), set, 29, net.vulkanmod.halcyon.material.PbrAtlas.normal().getImageView(), PrimaryPass.atlasSampler(atlas), stack);
            PrimaryPass.storageImage(writes.get(24), set, 30, g.view[GBuffer.RELIEF], stack);
            PrimaryPass.sampledGeneral(writes.get(25), set, 31, far ? FarPass.airView() : SkyPass.transView(), SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(26), set, 32, far ? FarPass.sunView() : SkyPass.transView(), SkyPass.sampler(), stack);
            StarSky.write(writes, 27, set, 33, stack);
            boolean clouds = far && CloudPass.lightView() != 0;
            PrimaryPass.sampledGeneral(writes.get(30), set, 36, clouds ? CloudPass.lightView() : far ? FarPass.airView() : SkyPass.transView(), clouds ? CloudPass.repeating() : SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(31), set, 37, CloudPass.picture(), SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(32), set, 38, CloudPass.soft(), SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(33), set, NearAir.FOG, FogMap.view(), FogMap.sampler(), stack);
            for (int i = 0; i < 2; i++) PrimaryPass.sampledGeneral(writes.get(34 + i), set, 44 + i, far ? FarPass.weatherView(i) : SkyPass.transView(), SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(36), set, 46, far ? FarPass.roundView() : SkyPass.transView(), SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(writes.get(37), set, 49, far && WavePass.shineView() != 0 ? WavePass.shineView() : far ? FarPass.airView() : SkyPass.transView(), SkyPass.sampler(), stack);
            if (sig) for (int i = 0; i < SignalTargets.COUNT; i++) PrimaryPass.storageImage(writes.get(38 + i), set, 17 + i, signals.view[i], stack);
            if (sunPass) PrimaryPass.storageImage(writes.get(38 + signalCount), set, 21, sun.view[0], stack);
            if (restPass) PrimaryPass.buffer(writes.get(38 + signalCount + (sunPass ? 1 : 0)), set, 22, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, rest[0], restBytes, stack);
            if (panes) {
                int at = 38 + signalCount + (sunPass ? 1 : 0) + (restPass ? 1 : 0);
                PrimaryPass.storageImage(writes.get(at), set, 47, g.view[GBuffer.PANE], stack);
                PrimaryPass.storageImage(writes.get(at + 1), set, 48, pane.view[0], stack);
                PrimaryPass.storageImage(writes.get(at + 2), set, 50, pane.view[1], stack);
            }
            vkUpdateDescriptorSets(dev, writes, null);
            if (far && (split || under)) NearAir.prepare(cb, stack, set);
            if (sig) signals.recordInit(cb, stack);
            if (sunPass) sun.recordInit(cb, stack);
            if (panes) pane.recordInit(cb, stack);

            if (!accumInit) {
                var b = VkImageMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(0)
                        .dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                        .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                        .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(accum);
                b.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
                accumInit = true;
            }
            // the primary pass's G-buffer writes (and the frame's other compute work) must be visible
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            AccelFrame.stamp(cb, slot, 5);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "light");
            LightCells.record(cb, slot, stack, cam[0], cam[1], cam[2]);
            String kind = (cache ? "RADCACHE " : "") + (restPass ? "REST_SPLIT " : "") + (denoise ? "SIGNALS DENOISED" : sig ? "SIGNALS" : up ? "UPSCALE" : "");
            if (far) kind = "FARLAND " + kind;
            String[] land = far ? new String[]{"FARLAND"} : new String[0];
            String relief = g.relief ? " RELIEF" : "";   // parallax: builds of their own
            String opaque = split ? opaque(kind, under, cache, relief) : (kind + relief).trim();
            long first = opaque.isEmpty() ? pipeline : build(opaque.split(" "));
            if (far) FarPass.besideShading(cb, slot, stack);
            vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
            var pc = stack.malloc(PUSH_BYTES).order(java.nio.ByteOrder.nativeOrder());
            pc.putInt(0, frame).putInt(4, accumulated).putInt(8, SEED).putInt(12, reference ? 1 : view >= SIGNAL_VIEW ? view - 14 : 0)
                    .putInt(16, reference ? REF_BOUNCES : BOUNCES).putInt(20, ABLATE).putInt(24, (FURNACE ? 1 : 0) | (cameraInWater() ? 2 : 0) | (TraceQuality.shortBounce ? 4 : 0) | (TraceQuality.solidFarLeaves ? 8 : 0) | (LavaPass.inside() ? LavaPass.safe() ? 48 : 16 : 0)).putInt(28, WATER_LAYERS).putFloat(32, TraceQuality.leafLight).putFloat(36, TraceQuality.leafScatter)
                    .putFloat(40, scene.rebaseY()).putFloat(44, GroundMap.reach(distance)).putInt(48, (int) scene.rebaseX() & GroundMap.SIZE - 1 | ((int) scene.rebaseZ() & GroundMap.SIZE - 1) << 16);
            pc.putLong(56, far ? FarPass.paramsAddress(slot) : 0);
            vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, pc);
            if (sunPass) {   // the cache's bookkeeping that follows waits for it anyway
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, build(sunPass(land, under, cache, g.relief)));
                vkCmdDispatch(cb, (g.width + GROUP_X - 1) / GROUP_X, (g.height + GROUP_Y - 1) / GROUP_Y, 1);
                if (!cache) vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            }
            if (restPass) {   // an empty list; the barrier that makes it visible is the last one of RadianceCache.begin
                mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_INDIRECT_COMMAND_READ_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
                vkCmdUpdateBuffer(cb, rest[0], 0, stack.malloc(16).order(java.nio.ByteOrder.nativeOrder()).putInt(0, 0).putInt(4, 1).putInt(8, 1).putInt(12, 0));
            }
            if (cache) {
                RadianceCache.begin(cb, stack, level);
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, build(land, "RADCACHE", "OPAQUE", "CACHE_UPDATE"));
                vkCmdDispatch(cb, (RadianceCache.BUDGET + RadianceCache.GROUP - 1) / RadianceCache.GROUP, 1, 1);
                // no barrier: the update runs beside the shading, which may read a cell's light from before or after it (one word, both right)
                if (RadianceCache.forgets()) {   // but not here: the light from before the time jumped is wrong
                    mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
                    vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
                }
            }
            if (NearAir.casts()) {       // beside the shading: nothing here reads what it writes
                NearAir.dispatch(cb, pipelineLayout, cache ? build("FARLAND", "RADCACHE", "OPAQUE", "AIR_RAYS") : build("FARLAND", "OPAQUE", "AIR_RAYS"), stack);
                vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, pc);
            }
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, first);
            vkCmdDispatch(cb, (g.width + GROUP_X - 1) / GROUP_X, (g.height + GROUP_Y - 1) / GROUP_Y, 1);
            if (split) {   // each writes its own pixels: no barrier
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, build(clear(kind, under)));
                vkCmdDispatch(cb, (g.width + GROUP_X - 1) / GROUP_X, (g.height + GROUP_Y - 1) / GROUP_Y, 1);
            }
            glassBuild = String.join(" ", land) + (cache ? " RADCACHE GLASS_PASS" : " GLASS_PASS");
            if (panes) {
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, cache ? build(land, "RADCACHE", "GLASS_PASS") : build(land, "GLASS_PASS"));
                vkCmdDispatch(cb, (g.width + GROUP_X - 1) / GROUP_X, (g.height + GROUP_Y - 1) / GROUP_Y, 1);
            }
            if (far) CloudPass.ahead();
            if ((denoise || up) && !opaque.equals(aheadOf)) {       // what the eye needs on the other side of a water's surface
                aheadOf = opaque;
                if (split) {
                    ahead(opaque(kind, !under, cache, relief).split(" "));
                    ahead(clear(kind, !under));
                    if (cache || under) ahead(sunPass(land, !under, cache, g.relief));
                }
            }
            if (far) { NearAir.ahead(); RainPass.ahead(); WaterPass.ahead(); }
            LavaPass.ahead();
            if (restPass) {
                mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_INDIRECT_COMMAND_READ_BIT);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT, 0, mem, null, null);
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, build(land, "RADCACHE", "SIGNALS", "DENOISED", "OPAQUE", "REST_PASS"));
                vkCmdDispatchIndirect(cb, rest[0], 0);
            }
            AccelFrame.stamp(cb, slot, 6);
            if (reference) accumulated++;
            dispatched = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
            return false;
        }
    }

    static void shutdown() {
        if (sets == null && accum == 0) return;
        VkDevice dev = Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);
        freeAccum();
        if (signals != null) { signals.close(); signals = null; }
        if (sun != null) { sun.close(); sun = null; }
        if (pane != null) { pane.close(); pane = null; }
        freeRest();
        LightList.clear();
        LightCells.close();
        RadianceCache.close();
        GroundMap.close();
        if (sets != null) {
            vkDestroyDescriptorPool(dev, pool, null);
            vkDestroyPipeline(dev, pipeline, null);
            for (var b : builds.values()) { Long p = b.drop(); if (p != null) vkDestroyPipeline(dev, p, null); }
            aheadOf = null;
            builds.clear();
            vkDestroyShaderModule(dev, module, null);
            vkDestroyPipelineLayout(dev, pipelineLayout, null);
            vkDestroyDescriptorSetLayout(dev, layout, null);
        }
        sets = null;
    }
}
