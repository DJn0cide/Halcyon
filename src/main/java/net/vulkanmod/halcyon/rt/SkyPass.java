package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.joml.Vector3f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static net.vulkanmod.halcyon.rt.AccelUtil.createBuffer;
import static org.lwjgl.vulkan.VK10.*;

/**
 * The sky (docs/plans/M3/sky.md, 3.2): the Hillaire 2020 look-up tables, built by three small compute kernels.
 * Transmittance (256x64) once per planet, multiple scattering (32x32) and sky view (192x108) every frame, since the sun moves
 * and the camera climbs. shade.comp reads the sky view and transmittance tables through {@link #skyViewView},
 * {@link #transView} and the per-slot parameter buffer. Sun direction and moon phase come from the game's clock; the planet
 * from {@link PlanetModel}. Its own GPU span is stamps 7 and 8 of AccelFrame's pool.
 */
final class SkyPass {
    static final int TRANS_W = 256, TRANS_H = 64, MS = 32, SKY_W = 192, SKY_H = 2 * 108;      // two tables: from the eye, from the land (skylookup.glsl)
    /** An eye further from the planet's centre than this (km) needs the second table. */
    private static final double LIGHT_TOP = PlanetModel.EARTH_RADIUS_KM + 8;
    /** Sun illuminance at the top of the atmosphere in render units: a clear noon sun gives about 2.6 radiance on white. */
    private static final float SUN_ILLUMINANCE = Float.parseFloat(System.getProperty("halcyon.rt.sunIlluminance", "10.2"));
    private static final float SUN_ANGULAR_RADIUS = 0.00465f * 1.5f;   // the real sun is 0.267 degrees; 1.5x so it reads against the stars
    /** Moonlight against sunlight (a game choice: the real ratio is about 1/400000 and would be black). */
    private static final float MOON_STRENGTH = 1f / 540f;
    private static final float STAR_BRIGHTNESS = 0.25f;
    private static final float[] MOON_PHASE = {1f, 0.75f, 0.5f, 0.25f, 0.06f, 0.25f, 0.5f, 0.75f};

    private static final String[] KERNELS = {"sky_transmittance.comp", "sky_multiscatter.comp", "sky_view.comp"};
    private static long layout, pipelineLayout, pool, sampler;
    private static final long[] module = new long[3], pipeline = new long[3];
    private static long[] sets, uboBuf, uboAlloc, uboPtr;
    private static final long[] img = new long[3], imgView = new long[3], imgAlloc = new long[3];
    private static boolean initialized, imagesReady, transDone, failed, dispatched;
    private static double lastRadius;
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private SkyPass() {}

    static long skyViewView() { return imgView[2]; }
    static long transView() { return imgView[0]; }
    static long scatterView() { return imgView[1]; }
    static long sampler() { return sampler; }
    static long ubo(int slot) { return uboBuf[slot]; }
    static boolean ready() { return initialized && imagesReady && !failed; }
    static boolean dispatchedLastRecord() { return dispatched; }
    static void newRecord() { dispatched = false; }

    static void addGpuMs(double ms) {
        gpuSamples++;
        gpuMsSum += ms;
        gpuMsMax = Math.max(gpuMsMax, ms);
    }

    static void resetStats() {
        gpuSamples = 0;
        gpuMsSum = gpuMsMax = 0;
    }

    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }

    private static void init() {
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        int frames = Math.max(1, Renderer.getFramesNum());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int[] types = {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
                    VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
                    VK_DESCRIPTOR_TYPE_STORAGE_IMAGE};
            var bindings = VkDescriptorSetLayoutBinding.calloc(types.length, stack);
            for (int i = 0; i < types.length; i++)
                bindings.get(i).binding(i).descriptorType(types[i]).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings),
                    null, p), "sky set layout");
            layout = p.get(0);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pSetLayouts(stack.longs(layout)), null, p), "sky pipeline layout");
            pipelineLayout = p.get(0);
            for (int k = 0; k < 3; k++) {
                SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader(KERNELS[k], ShaderSource.load(KERNELS[k]), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
                check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p),
                        "sky shader module");
                module[k] = p.get(0);
                var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
                ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module[k]).pName(stack.UTF8("main"));
                check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "sky pipeline");
                pipeline[k] = p.get(0);
            }
            var sizes = VkDescriptorPoolSize.calloc(3, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(frames);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(2 * frames);
            sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(3 * frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames)
                    .pPoolSizes(sizes), null, p), "sky pool");
            pool = p.get(0);
            sets = new long[frames];
            for (int s = 0; s < frames; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                        .descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "sky set");
                sets[s] = p.get(0);
            }
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR)
                    .minFilter(VK_FILTER_LINEAR).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE),
                    null, p), "sky sampler");
            sampler = p.get(0);
            int[][] dims = {{TRANS_W, TRANS_H}, {MS, MS}, {SKY_W, SKY_H}};
            for (int i = 0; i < 3; i++) {
                int w = dims[i][0], h = dims[i][1];
                var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R16G16B16A16_SFLOAT)
                        .extent(e -> e.width(w).height(h).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                        .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
                var ai = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
                PointerBuffer pa = stack.mallocPointer(1);
                check(Vma.vmaCreateImage(allocator, ii, ai, p, pa, null), "create sky lut " + i);
                img[i] = p.get(0);
                imgAlloc[i] = pa.get(0);
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(img[i]).viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(VK_FORMAT_R16G16B16A16_SFLOAT);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                check(vkCreateImageView(dev, vi, null, p), "sky lut view " + i);
                imgView[i] = p.get(0);
            }
        }
        uboBuf = new long[frames]; uboAlloc = new long[frames]; uboPtr = new long[frames];
        for (int s = 0; s < frames; s++) {
            long[] u = createBuffer(allocator, 256, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, true);
            uboBuf[s] = u[0]; uboAlloc[s] = u[1]; uboPtr[s] = u[2];
        }
        initialized = true;
    }

    /** The sun's direction in world space from the game's clock: noon straight up, turning about the east-west axis. */
    static void sunDirection(float timeOfDay, Vector3f out) {
        double a = timeOfDay * 2.0 * Math.PI;
        out.set((float) -Math.sin(a), (float) Math.cos(a), 0f);
    }

    /** The sun has jumped when it moved more than 1.5 degrees (100 ticks) between two frames: a time command, or a night slept through. Light kept from before is then wrong. */
    private static final float JUMP = (float) Math.cos(Math.toRadians(1.5));
    private static final Vector3f lastSun = new Vector3f(Float.NaN);
    private static boolean jumped;
    /** Counts the jumps (the bench waits for one). */
    static int jumps;
    static boolean jumped() { return jumped; }

    /** Records the table updates; false when the game has no level yet or the pass failed. */
    static boolean record(VkCommandBuffer cb, int slot, MemoryStack stack) {
        dispatched = false;
        var level = Minecraft.getInstance().level;
        if (failed || level == null) return false;
        try {
            if (!initialized) init();
            VkDevice dev = Vulkan.getVkDevice();
            float tod = level.getTimeOfDay(1f);
            Vector3f sun = new Vector3f();
            sunDirection(tod, sun);
            jumped = !Float.isNaN(lastSun.x) && lastSun.dot(sun) < JUMP;
            if (jumped) jumps++;
            lastSun.set(sun);
            int phase = Math.floorMod(level.getMoonPhase(), 8);
            double radius = PlanetModel.radiusBlocks();
            double camR = PlanetModel.cameraRadiusKm(FrameCamera.y);
            boolean high = camR > LIGHT_TOP;
            long p = uboPtr[slot];
            MemoryUtil.memPutFloat(p, sun.x); MemoryUtil.memPutFloat(p + 4, sun.y); MemoryUtil.memPutFloat(p + 8, sun.z);
            MemoryUtil.memPutFloat(p + 12, SUN_ANGULAR_RADIUS);
            MemoryUtil.memPutFloat(p + 16, (float) camR); MemoryUtil.memPutFloat(p + 20, SUN_ILLUMINANCE);
            MemoryUtil.memPutFloat(p + 24, (float) PlanetModel.blockKm()); MemoryUtil.memPutFloat(p + 28, high ? 1f : 0f);
            MemoryUtil.memPutFloat(p + 32, -sun.x); MemoryUtil.memPutFloat(p + 36, -sun.y); MemoryUtil.memPutFloat(p + 40, -sun.z);
            MemoryUtil.memPutFloat(p + 44, MOON_STRENGTH * MOON_PHASE[phase]);
            MemoryUtil.memPutFloat(p + 48, (float) (tod * 2.0 * Math.PI)); MemoryUtil.memPutFloat(p + 52, STAR_BRIGHTNESS);
            MemoryUtil.memPutFloat(p + 56, ExposurePass.darkAdapted()); MemoryUtil.memPutFloat(p + 60, 0f);
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), uboAlloc[slot], 0, 64);

            var writes = VkWriteDescriptorSet.calloc(6, stack);
            long set = sets[slot];
            PrimaryPass.buffer(writes.get(0), set, 0, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, uboBuf[slot], 64, stack);
            PrimaryPass.sampledGeneral(writes.get(1), set, 1, imgView[0], sampler, stack);
            PrimaryPass.sampledGeneral(writes.get(2), set, 2, imgView[1], sampler, stack);
            for (int i = 0; i < 3; i++) PrimaryPass.storageImage(writes.get(3 + i), set, 3 + i, imgView[i], stack);
            vkUpdateDescriptorSets(dev, writes, null);

            if (!imagesReady) {
                var b = VkImageMemoryBarrier.calloc(3, stack);
                for (int i = 0; i < 3; i++) {
                    b.get(i).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
                            .oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(img[i])
                            .subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                }
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, b);
                imagesReady = true;
            }
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default()
                    .srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            AccelFrame.stamp(cb, slot, 7);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "sky");
            vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
            if (!transDone || radius != lastRadius) {
                vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline[0]);
                vkCmdDispatch(cb, TRANS_W / 8, TRANS_H / 8, 1);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
                transDone = true;
                lastRadius = radius;
            }
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline[1]);
            vkCmdDispatch(cb, MS, MS, 1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline[2]);
            vkCmdDispatch(cb, (SKY_W + 7) / 8, ((high ? SKY_H : SKY_H / 2) + 7) / 8, 1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            AccelFrame.stamp(cb, slot, 8);
            dispatched = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
            return false;
        }
    }

    static void shutdown() {
        if (!initialized) return;
        VkDevice dev = Vulkan.getVkDevice();
        vkDeviceWaitIdle(dev);
        long allocator = Vulkan.getAllocator();
        for (int i = 0; i < 3; i++) {
            vkDestroyImageView(dev, imgView[i], null);
            Vma.vmaDestroyImage(allocator, img[i], imgAlloc[i]);
            vkDestroyPipeline(dev, pipeline[i], null);
            vkDestroyShaderModule(dev, module[i], null);
        }
        for (int s = 0; s < uboBuf.length; s++) Vma.vmaDestroyBuffer(allocator, uboBuf[s], uboAlloc[s]);
        vkDestroySampler(dev, sampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        initialized = imagesReady = transDone = false;
    }
}
