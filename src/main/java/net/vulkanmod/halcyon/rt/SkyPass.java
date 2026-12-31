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
    static final int TRANS_W = 256, TRANS_H = 64, MS = 32, SKY_W = 192, SKY_H = 4 * 108;      // for the sun: from the eye, from the land; the same for the moon (skylookup.glsl)
    /** An eye further from the planet's centre than this (km) needs the second table. */
    private static final double LIGHT_TOP = PlanetModel.EARTH_RADIUS_KM + 8;
    /** Sun illuminance at the top of the atmosphere in render units: a clear noon sun gives about 2.6 radiance on white. */
    private static final float SUN_ILLUMINANCE = Float.parseFloat(System.getProperty("halcyon.rt.sunIlluminance", "10.2"));
    /** Moonlight against sunlight (a game choice: the real ratio is about 1/400000 and would be black). */
    private static final float MOON_STRENGTH = 1f / 240f;
    /** Radiance per cd/m2 at night, for stars and airglow: as if a full moon's 0.25 lux were 1/540 of the sun. Moonlight alone was made brighter on 2026-12-25: nights without a moon stay as dark. */
    private static final float NIGHT = SUN_ILLUMINANCE / 540f / 0.25f;
    /** Radiance of the moon's disc: real against the sun, but never so bright that eyes used to the dark would see nothing on it. */
    private static final float MOON_DISC = 0.39f, MOON_SHOWN = 0.42f;
    /** Bytes of the parameters: the first 64 for whoever reads the sky, all of them for celestial.glsl. */
    static final int UBO = 208;
    /** Dev: the sky of the test pictures from before the real orbits, the sun straight over the equator and a full moon opposite. */
    private static final boolean PLAIN = Boolean.getBoolean("halcyon.rt.plainSky");
    private static final Astronomy astronomy = new Astronomy();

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

    /** The tables of the sky; in the End the planet below it (skylookup.glsl: earthAt), read with a sampler of its own. */
    static long skyViewView() { return EarthPass.shown() ? EarthPass.view() : imgView[2]; }
    static long skyViewSampler() { return EarthPass.shown() ? EarthPass.sampler() : sampler; }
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

    /** What is around a world. AIR: the Earth's sky; NOTHING: neither sky nor sun, all light is lamps' and lava's (Nether); SPACE: sun and stars in the black, no air (End). */
    enum Around { AIR, NOTHING, SPACE }

    static boolean airless() { var l = Minecraft.getInstance().level; return l != null && around(l) != Around.AIR; }
    static boolean inSpace() { var l = Minecraft.getInstance().level; return l != null && around(l) == Around.SPACE; }

    static Around around(net.minecraft.world.level.Level level) {
        var type = level.dimensionType();
        if (type.effectsLocation().equals(net.minecraft.world.level.dimension.BuiltinDimensionTypes.END_EFFECTS)) return Around.SPACE;
        return type.hasSkyLight() ? Around.AIR : Around.NOTHING;
    }

    /** Where everything stands now, from the game's day count and clock and the latitude the camera is at. */
    static Astronomy sky(net.minecraft.world.level.Level level) {
        double hour = level.getTimeOfDay(1f) * 2.0 * Math.PI;
        if (PLAIN) {
            astronomy.at(78.7, hour, 0);
            double x = -Math.sin(hour), y = Math.cos(hour);
            astronomy.sun[0] = x; astronomy.sun[1] = y; astronomy.sun[2] = 0;
            astronomy.moon[0] = -x; astronomy.moon[1] = -y; astronomy.moon[2] = 0;
            astronomy.moonNorth[0] = astronomy.moonNorth[1] = 0; astronomy.moonNorth[2] = -1;
            astronomy.sunSeen = astronomy.moonLight = 1;
            return astronomy;
        }
        if (around(level) == Around.SPACE) return EarthPass.sky(astronomy);
        double days = level.getDayTime() / 24000.0;
        return astronomy.at(Astronomy.sunDays(days), Astronomy.moonDays(days), hour, PlanetModel.latitude(FrameCamera.z));
    }

    /** An eye used to the dark sees the night sky up to this many times brighter (EV), when no moon and no dusk light the air. */
    private static final double EYES_MOST = 5.5;
    /** Log2 of the night sky's own light (AIRGLOW * NIGHT), the full moon's in the air against it, and how much darker than the exposure's middle grey a sky has to be. */
    private static double nightEyes(double sunY, double moonY, double moonLight) {
        double air = 2.5e-4 * NIGHT + 0.324 * MOON_STRENGTH * moonLight * Math.clamp(moonY * 4 + 0.2, 0, 1);
        double missing = (Math.log(0.18 / air) / Math.log(2)) * 0.75;
        double most = Math.clamp((missing - 6.6) * 2.4, 0, EYES_MOST), dusk = Math.clamp((-0.08 - sunY) / 0.14, 0, 1);
        return Math.pow(2, most * dusk * ExposurePass.darkAdapted());
    }

    /** 0 to 1: how much of the game's own light at night there really is. What the game draws over the picture (particles, rain) is lit by it, without knowing of the moon. */
    static float overlaySky = 1f;

    /** The sun has jumped when it moved more than 1.5 degrees (100 ticks) between two frames: a time command, or a night slept through. Light kept from before is then wrong. */
    private static final float JUMP = (float) Math.cos(Math.toRadians(1.5));
    /** Towards the sun, as of the last frame. */
    static Vector3f sun() { return lastSun; }
    static Vector3f moon() { return lastMoon; }
    private static final Vector3f lastSun = new Vector3f(Float.NaN), lastMoon = new Vector3f();
    private static boolean jumped;
    /** Counts the jumps (the bench waits for one). */
    static int jumps;
    static boolean jumped() { return jumped; }

    private static void put(long p, double x, double y, double z, double w) {
        MemoryUtil.memPutFloat(p, (float) x); MemoryUtil.memPutFloat(p + 4, (float) y); MemoryUtil.memPutFloat(p + 8, (float) z); MemoryUtil.memPutFloat(p + 12, (float) w);
    }

    /** Records the table updates; false when the game has no level yet or the pass failed. */
    static boolean record(VkCommandBuffer cb, int slot, MemoryStack stack) {
        dispatched = false;
        var level = Minecraft.getInstance().level;
        if (failed || level == null) return false;
        try {
            if (!initialized) init();
            VkDevice dev = Vulkan.getVkDevice();
            Astronomy a = sky(level);
            Vector3f sun = new Vector3f((float) a.sun[0], (float) a.sun[1], (float) a.sun[2]), moon = new Vector3f((float) a.moon[0], (float) a.moon[1], (float) a.moon[2]);
            jumped = !Float.isNaN(lastSun.x) && (lastSun.dot(sun) < JUMP || sun.y < 0.1f && lastMoon.dot(moon) < JUMP);
            lastMoon.set(moon);
            if (jumped) jumps++;
            lastSun.set(sun);
            double radius = PlanetModel.radiusBlocks();
            double camR = PlanetModel.cameraRadiusKm(FrameCamera.y);
            boolean high = camR > LIGHT_TOP;
            float left = (float) Math.max(a.sunSeen, Astronomy.DARKEST), moonlight = (float) (MOON_STRENGTH * a.moonLight);
            // the moon's own sky, from when it is as bright as what the sun leaves
            boolean moonSky = (sun.y < 0.02f || left < 0.02f) && moon.y > -0.3f && moonlight > 0f;
            // stars get their strength as the sun goes; in the air skyLum does the rest (celestial.glsl), above it nothing would
            float night = (float) Math.clamp((0.05 - sun.y) / 0.15, 0, 1);
            night = Math.max(night, 1f - Math.min(left * 5f, 1f));
            if (!high) night = 1f;
            Around around = around(level);
            EarthPass.record(cb, slot, stack, level, around == Around.SPACE);
            if (around != Around.AIR) {         // skylookup.glsl: space()
                camR = 1e6;
                high = true;
                left = 1f;
                night = around == Around.SPACE ? 1f : 0f;
                moonSky = false;
                moonlight = 0f;
            }
            double eyes = around == Around.AIR ? nightEyes(sun.y, moon.y, a.moonLight) : 1;
            overlaySky = around != Around.AIR ? 1f : (float) Math.max(Math.clamp((sun.y + 0.15) / 0.2, 0, 1), Math.sqrt(a.moonLight) * Math.clamp(moon.y * 4 + 0.2, 0, 1));
            float strength = around == Around.NOTHING ? 0f : SUN_ILLUMINANCE;
            long p = uboPtr[slot];
            put(p, sun.x, sun.y, sun.z, a.sunRadius);
            put(p + 16, camR, strength * left, PlanetModel.blockKm(), high ? 1 : 0);
            put(p + 32, moon.x, moon.y, moon.z, moonlight / left);
            put(p + 48, left, around == Around.NOTHING ? 0 : NIGHT * Math.max(night, 1f / 740f), around == Around.SPACE ? EarthPass.strength() : moonSky ? 1 : 0, around == Around.NOTHING ? 0 : Math.min(MOON_DISC, MOON_SHOWN / ExposurePass.exposure()));
            for (int i = 0; i < 3; i++) put(p + 64 + 16 * i, a.stars[i][0], a.stars[i][1], a.stars[i][2], i == 0 ? around != Around.NOTHING ? a.moonRadius : -1 : i == 1 ? around == Around.AIR ? a.sunSeen : 1 : eyes);
            put(p + 112, a.moonNorth[0], a.moonNorth[1], a.moonNorth[2], Astronomy.UMBRA);
            for (int i = 0; i < 5; i++) put(p + 128 + 16 * i, a.planets[i][0], a.planets[i][1], a.planets[i][2], 2.54e-6 * Math.pow(10, -0.4 * a.planets[i][3]));
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), uboAlloc[slot], 0, UBO);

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
            if (around == Around.AIR) {      // no air, no tables of it
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline[1]);
            vkCmdDispatch(cb, MS, MS, 1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline[2]);
            vkCmdDispatch(cb, (SKY_W + 7) / 8, ((moonSky ? SKY_H : high ? SKY_H / 2 : SKY_H / 4) + 7) / 8, 1);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            }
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
        StarSky.shutdown();
        EarthPass.close();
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
