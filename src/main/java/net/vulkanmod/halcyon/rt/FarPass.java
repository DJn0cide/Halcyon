package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.joml.Matrix4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static org.lwjgl.vulkan.VK12.*;

/**
 * Draws far land behind the loaded chunks (docs/plans/M7/far-land.md): after the denoiser, before the upscaler, into the pixels whose ray left the
 * scene. It fills in distance and motion there, so the upscaler treats far land like the rest. Its GPU span is its own pair of stamps.
 */
final class FarPass {
    /** Farfield is installed. Dev: -Dhalcyon.far=false draws without it. */
    static final boolean MOD = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farfield") && !"false".equals(System.getProperty("halcyon.far"));
    static double planetRadius() { return MOD ? FarLand.planetRadius() : 0; }

    /** Bench scenes only: 0 no far land, 1 as in the game, 2 far land over the loaded chunks as well, to compare the two. */
    static int mode = 1;

    private static final int PARAM_BYTES = 640, AIR_W = 1024, AIR_H = 33;
    private static ImageStage land, air;
    private static long[] params, paramAlloc, paramPtr;
    private static long airImage, airAlloc, airView;
    private static boolean airReady, failed, ran;
    private static double gpuMsSum, gpuMsMax;
    private static long gpuSamples;

    private FarPass() {}

    static boolean ranLastRecord() { return ran; }
    static void newRecord() { ran = false; }
    static void addGpuMs(double ms) { gpuSamples++; gpuMsSum += ms; gpuMsMax = Math.max(gpuMsMax, ms); }
    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }
    static void resetStats() { gpuSamples = 0; gpuMsSum = gpuMsMax = 0; if (MOD) FarLand.get().resetStats(); }
    static boolean settled() { return !MOD || failed || mode == 0 || FarLand.get().settled(); }

    private static void init() {
        int frames = Math.max(1, Renderer.getFramesNum());
        params = new long[frames]; paramAlloc = new long[frames]; paramPtr = new long[frames];
        for (int i = 0; i < frames; i++) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), PARAM_BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            params[i] = b[0]; paramAlloc[i] = b[1]; paramPtr[i] = b[2];
        }
        land = new ImageStage("far.comp", "far land", 3, 3, true, 8, 1).linear(0, 1, 2);
        air = new ImageStage("far_air.comp", "far air", 3, 1, true, 8, 1).linear(0, 1, 2);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R16G16B16A16_SFLOAT)
                    .extent(e -> e.width(AIR_W).height(AIR_H).depth(1)).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), "far air");
            airImage = p.get(0); airAlloc = pa.get(0);
            var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(airImage).viewType(VK_IMAGE_VIEW_TYPE_2D).format(VK_FORMAT_R16G16B16A16_SFLOAT);
            vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(Vulkan.getVkDevice(), vi, null, p), "far air view");
            airView = p.get(0);
        }
    }

    /** cam: position, then the way since the last frame; eye: from the camera position (view bobbing). */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, Matrix4f invViewProj, Matrix4f prevViewProj, double[] cam,
                       boolean hasPrev, org.joml.Vector3f eye, float jitterX, float jitterY) {
        if (!MOD || failed || mode == 0 || ShadePass.cameraInWater()) return;
        try (MemoryStack stack = outer.push()) {
            if (land == null) init();
            FarLand far = FarLand.get();
            double x = cam[0] + eye.x, y = cam[1] + eye.y, z = cam[2] + eye.z;
            if (!far.update(cb, slot, stack, x, y, z, AccelFrame.scheduler())) return;
            int cx = (int) Math.floor(x) >> 4, cz = (int) Math.floor(z) >> 4;
            ByteBuffer b = MemoryUtil.memByteBuffer(paramPtr[slot], PARAM_BYTES).order(ByteOrder.nativeOrder());
            invViewProj.get(0, b);
            prevViewProj.get(64, b);
            b.position(128);
            b.putFloat(eye.x).putFloat(eye.y).putFloat(eye.z).putFloat((float) y);
            b.putFloat((float) cam[3]).putFloat((float) cam[4]).putFloat((float) cam[5]).putFloat(hasPrev ? 1f : 0f);
            b.putFloat(jitterX).putFloat(jitterY).putFloat((float) (x - cx * 16.0)).putFloat((float) (z - cz * 16.0));
            b.putInt(g.width).putInt(g.height).putInt(FarLand.levels()).putInt(FarLand.wide());
            b.putFloat((float) (0.5 / PlanetModel.radiusBlocks())).putFloat(far.highest()).putFloat(far.floor()).putFloat(FarLand.reach() * 1.5f);
            b.putInt(cx).putInt(cz).putInt(Math.min(net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance() + 2, NearMask.SIDE / 2 - 1)).putInt(mode);
            far.put(b, x, z);
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), paramAlloc[slot], 0, PARAM_BYTES);
            ByteBuffer push = stack.malloc(8).putLong(0, AccelUtil.bufferAddress(Vulkan.getVkDevice(), params[slot]));

            AccelFrame.stamp(cb, slot, AccelFrame.FAR);
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                    .dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            if (!airReady) {
                var i = VkImageMemoryBarrier.calloc(1, stack).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                        .newLayout(VK_IMAGE_LAYOUT_GENERAL).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(airImage);
                i.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, i);
                airReady = true;
            }
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            air.record(cb, slot, 0, stack, new long[]{SkyPass.transView(), SkyPass.scatterView(), SkyPass.skyViewView()}, new long[]{airView}, SkyPass.ubo(slot), 64, 32, 33, push);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            // groups of 8 x 4, one wave of 32: twice the rows ImageStage counts with
            land.record(cb, slot, 0, stack, new long[]{SkyPass.skyViewView(), SkyPass.transView(), airView},
                    new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.MOTION], colourView}, SkyPass.ubo(slot), 64, g.width, g.height * 2, push);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            AccelFrame.stamp(cb, slot, AccelFrame.FAR + 1);
            ran = true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
    }

    static void close() {
        if (land != null) {
            land.close(); air.close();
            vkDestroyImageView(Vulkan.getVkDevice(), airView, null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), airImage, airAlloc);
            for (int i = 0; i < params.length; i++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), params[i], paramAlloc[i]);
            land = null;
            airReady = false;
        }
        if (MOD) FarLand.close();
    }
}
