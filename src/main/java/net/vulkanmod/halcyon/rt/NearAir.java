package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * The air of the first 256 blocks with the shadows and lamps in it, and fog in the distance (docs/plans/V2/fog.md). Three steps: rays that find out which light reaches a place in the air
 * (shade.comp, AIR_RAYS, in ShadePass), all of it added up from the eye on (near_air.comp), and that laid over the picture (air_lay.comp).
 */
final class NearAir {
    /** As NEAR_RAYS and the group in shade.comp; the grid of the air has twice as many each way across. */
    private static final int WIDE = 80, HIGH = 45, DEEP = 64, GROUP = 4;
    /** Bindings of shade.comp. */
    static final int RAYS = 39, OPEN = 40, RAYS_BEFORE = 41, OPEN_BEFORE = 42, FOG = 43;

    private static final ShaderAhead.Stage
            add = new ShaderAhead.Stage("near air", () -> new ImageStage("near_air.comp", "near air", 7, 1, true, 24, 1).linear(0, 1, 2, 3, 4, 5).repeating(6)),
            addClouds = new ShaderAhead.Stage("near air with clouds", () -> new ImageStage("near_air.comp", "near air with clouds", 17, 1, true, 24, 1, "CLOUDS").linear(0, 1, 2, 3, 4, 5, 10, 13, 14).repeating(6, 7, 8, 9, 11, 12, 15, 16)),
            addSmoke = new ShaderAhead.Stage("near smoke", () -> new ImageStage("near_smoke.comp", "near smoke", 3, 1, false, 8, 1).linear(0).repeating(1, 2)),
            lay = new ShaderAhead.Stage("air laid", () -> new ImageStage("air_lay.comp", "air laid", 7, 1, true, 16, 1).linear(0, 1, 4, 6).repeating(3, 5));
    static void ahead() { add.ahead(); lay.ahead(); addClouds.ahead(); addSmoke.ahead(); }
    private static final long[][] rays = new long[2][], open = new long[2][];
    private static long[] air;
    private static int now, frame;
    private static boolean fresh = true, cast, ran, failed, hadClouds, hadWater, hadSmoke;
    private static double ms, mostMs;
    private static long samples;

    private NearAir() {}

    static void newRecord() { cast = ran = false; }
    static boolean ranLastRecord() { return ran; }
    static void addGpuMs(double v) { ms += v; mostMs = Math.max(mostMs, v); samples++; }
    static double gpuMsPerFrame() { return samples == 0 ? 0 : ms / samples; }
    static void resetStats() { ms = mostMs = samples = 0; }

    /** Is there anything in the air close by to cast rays for? In the clouds always: without the grid they look torn. */
    private static boolean wanted() { return !failed && (SkyQuality.fog.near || CloudPass.closeBy()) && air() && !LavaPass.inside(); }

    /** There is haze or cloud around, the damp air of deep caves, or smoke. */
    private static boolean air() { return FarPass.airBefore() || FarPass.ready() && CaveFog.on() || FarPass.smoky(); }

    /** Before the shading's set is bound: the images of the rays go into it. */
    static void prepare(VkCommandBuffer cb, MemoryStack outer, long set) {
        if (!wanted()) { fresh = true; return; }
        try (MemoryStack stack = outer.push()) {
            if (air == null) {
                air = FarPass.table(2 * WIDE, 2 * HIGH, DEEP, VK_FORMAT_R16G16B16A16_SFLOAT);
                for (int i = 0; i < 2; i++) {
                    rays[i] = FarPass.table(WIDE, HIGH, DEEP, VK_FORMAT_R16G16B16A16_SFLOAT);
                    open[i] = FarPass.table(WIDE, HIGH, DEEP, VK_FORMAT_R16G16_SFLOAT);
                }
                CloudPass.toGeneral(cb, stack, air, rays[0], rays[1], open[0], open[1]);
                fresh = true;
            }
            now = 1 - now;
            var w = VkWriteDescriptorSet.calloc(4, stack);
            PrimaryPass.storageImage(w.get(0), set, RAYS, rays[now][2], stack);
            PrimaryPass.storageImage(w.get(1), set, OPEN, open[now][2], stack);
            PrimaryPass.sampledGeneral(w.get(2), set, RAYS_BEFORE, rays[1 - now][2], SkyPass.sampler(), stack);
            PrimaryPass.sampledGeneral(w.get(3), set, OPEN_BEFORE, open[1 - now][2], SkyPass.sampler(), stack);
            vkUpdateDescriptorSets(net.vulkanmod.vulkan.Vulkan.getVkDevice(), w, null);
            cast = true;
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no fog close by from now on", t);
        }
    }

    /** After {@link #prepare}, with the set bound and its numbers pushed; the second one the caller has to push again. */
    static void dispatch(VkCommandBuffer cb, long pipelineLayout, long pipeline, MemoryStack outer) {
        if (!cast) return;
        fresh |= hadClouds != hasClouds();             // with clouds the rays bring other light
        hadClouds = hasClouds();
        fresh |= hadWater != ShadePass.cameraInWater();      // in water they look for lamps, and the sun's way is bent
        hadWater = ShadePass.cameraInWater();
        fresh |= hadSmoke != Smoke.on();             // another world
        hadSmoke = Smoke.on();
        try (MemoryStack stack = outer.push()) {
            vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 4, stack.ints((fresh ? 1 : 0) | (SkyQuality.fog.every ? 2 : 0) | (RainPass.falls() ? 4 : 0)));
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdDispatch(cb, WIDE / GROUP, (HIGH + GROUP - 1) / GROUP, DEEP / GROUP);
            fresh = false;
        }
    }
    static boolean casts() { return cast; }

    /** What light reaches the cells of the near grid this frame, 0 without one. */
    static long raysView() { return cast && !failed ? rays[now][2] : 0; }
    static long openView() { return open[now][2]; }

    /** The clouds close by are in the grid this frame: it is laid after the march, which begins behind it. */
    static boolean hasClouds() { return cast && !failed && CloudPass.closeBy() && FarPass.airBefore(); }
    private static void lay(VkCommandBuffer cb, int slot, MemoryStack stack, GBuffer g, long colourView, int steps) {
        lay.get().record(cb, slot, 0, stack, new long[]{cast ? air[2] : FarPass.airView(), FarPass.airView(), g.view[GBuffer.HIT_T], FogMap.view(), FarPass.hazeSunView(), FarPass.cloudLight(), SkyPass.transView()},
                new long[]{colourView}, SkyPass.ubo(slot), 64, g.width, g.height, stack.calloc(16).putLong(0, FarPass.paramsAddress(slot)).putInt(8, UpscalePass.collects() ? frame : 0).putInt(12, steps));
        CloudPass.barrier(cb, stack);
    }

    /** Once, before the clouds. */
    static void place(int slot, double[] eyeInScene) { if (!failed && (cast || FogMap.on())) FarPass.nearAir(slot, cast, hasClouds(), eyeInScene); }

    /** Over the picture that has far land in it; before or after the clouds, whichever is nearer. distant: with the fog far off, which the march of the clouds does not have. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, boolean distant) {
        if (failed || !cast && (!distant || !FogMap.on()) || !air() || ShadePass.cameraInWater()) return;
        try (MemoryStack stack = outer.push()) {
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "fog");
            AccelFrame.stamp(cb, slot, AccelFrame.FOG);
            CloudPass.barrier(cb, stack);
            if (cast && FarPass.smoky()) {
                addSmoke.get().record(cb, slot, 0, stack, new long[]{rays[now][2], Smoke.map(), Smoke.noise()}, new long[]{air[2]}, 0, 0, 2 * WIDE, 2 * HIGH, stack.calloc(8).putLong(0, FarPass.paramsAddress(slot)));
                CloudPass.barrier(cb, stack);
            } else if (cast) {
                boolean clouds = hasClouds();
                long[] own = {SkyPass.transView(), SkyPass.scatterView(), rays[now][2], open[now][2], FarPass.weatherView(0), FarPass.weatherView(1), FogMap.view()};
                ByteBuffer push = stack.calloc(24).putLong(0, FarPass.paramsAddress(slot));
                if (clouds) {
                    long[] more = CloudPass.views();
                    own = java.util.Arrays.copyOf(own, own.length + more.length);
                    System.arraycopy(more, 0, own, own.length - more.length, more.length);
                    CloudPass.pushLight(push, 8);
                }
                (clouds ? addClouds : add).get().record(cb, slot, 0, stack, own, new long[]{air[2]}, SkyPass.ubo(slot), 64, 2 * WIDE, 2 * HIGH, push);
                CloudPass.barrier(cb, stack);
            }
            frame++;
            lay(cb, slot, stack, g, colourView, distant ? SkyQuality.fog.steps : 0);
            AccelFrame.stamp(cb, slot, AccelFrame.FOG + 1);
            ran = true;
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no fog from now on", t);
        }
    }

    static void close() {
        add.close();
        addClouds.close();
        addSmoke.close();
        lay.close();
        CloudPass.destroy(air);
        for (int i = 0; i < 2; i++) { CloudPass.destroy(rays[i]); CloudPass.destroy(open[i]); rays[i] = open[i] = null; }
        air = null;
        fresh = true;
    }
}
