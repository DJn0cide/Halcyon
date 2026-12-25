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

    private static ImageStage add, lay;
    private static final long[][] rays = new long[2][], open = new long[2][];
    private static long[] air;
    private static int now, frame;
    private static boolean fresh = true, cast, ran, failed;
    private static double ms, mostMs;
    private static long samples;

    private NearAir() {}

    static void newRecord() { cast = ran = false; }
    static boolean ranLastRecord() { return ran; }
    static void addGpuMs(double v) { ms += v; mostMs = Math.max(mostMs, v); samples++; }
    static double gpuMsPerFrame() { return samples == 0 ? 0 : ms / samples; }
    static void resetStats() { ms = mostMs = samples = 0; }

    /** Is there anything in the air close by to cast rays for? */
    private static boolean wanted() { return !failed && SkyQuality.fog.near && FarPass.airBefore() && !ShadePass.cameraInWater(); }

    /** Before the shading's set is bound: the images of the rays go into it. */
    static void prepare(VkCommandBuffer cb, MemoryStack outer, long set) {
        if (!wanted()) { fresh = true; return; }
        try (MemoryStack stack = outer.push()) {
            if (air == null) {
                add = new ImageStage("near_air.comp", "near air", 7, 1, true, 16, 1).linear(0, 1, 2, 3, 4, 5).repeating(6);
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
        try (MemoryStack stack = outer.push()) {
            vkCmdPushConstants(cb, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 4, stack.ints((fresh ? 1 : 0) | (SkyQuality.fog.every ? 2 : 0)));
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdDispatch(cb, WIDE / GROUP, (HIGH + GROUP - 1) / GROUP, DEEP / GROUP);
            fresh = false;
        }
    }
    static boolean casts() { return cast; }

    /** Over the picture that has far land in it; before or after the clouds, whichever is nearer. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, double[] eyeInScene) {
        if (failed || !cast && !FogMap.on() || !FarPass.airBefore() || ShadePass.cameraInWater()) return;
        try (MemoryStack stack = outer.push()) {
            if (lay == null) lay = new ImageStage("air_lay.comp", "air laid", 7, 1, true, 16, 1).linear(0, 1, 4, 6).repeating(3, 5);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "fog");
            AccelFrame.stamp(cb, slot, AccelFrame.FOG);
            CloudPass.barrier(cb, stack);
            long params = FarPass.paramsAddress(slot);
            FarPass.nearAir(slot, cast, eyeInScene);
            if (cast) {
                add.record(cb, slot, 0, stack, new long[]{SkyPass.transView(), SkyPass.scatterView(), rays[now][2], open[now][2], FarPass.weatherView(0), FarPass.weatherView(1), FogMap.view()},
                        new long[]{air[2]}, SkyPass.ubo(slot), 64, 2 * WIDE, 2 * HIGH, stack.calloc(16).putLong(0, params));
                CloudPass.barrier(cb, stack);
            }
            lay.record(cb, slot, 0, stack, new long[]{cast ? air[2] : FarPass.airView(), FarPass.airView(), g.view[GBuffer.HIT_T], FogMap.view(), FarPass.hazeSunView(), FarPass.cloudLight(), SkyPass.transView()},
                    new long[]{colourView}, SkyPass.ubo(slot), 64, g.width, g.height, stack.calloc(16).putLong(0, params).putInt(8, frame++).putInt(12, SkyQuality.fog.steps));
            CloudPass.barrier(cb, stack);
            AccelFrame.stamp(cb, slot, AccelFrame.FOG + 1);
            ran = true;
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no fog from now on", t);
        }
    }

    static void close() {
        if (add != null) add.close();
        if (lay != null) lay.close();
        CloudPass.destroy(air);
        for (int i = 0; i < 2; i++) { CloudPass.destroy(rays[i]); CloudPass.destroy(open[i]); rays[i] = open[i] = null; }
        add = lay = null;
        air = null;
        fresh = true;
    }
}
