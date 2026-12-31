package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.joml.Vector3f;
import org.joml.Vector4f;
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
    static double latitude(double z) { return MOD ? FarLand.latitude(z) : Double.NaN; }
    static double planetRadius() { return MOD ? FarLand.planetRadius() : 0; }

    /** Bench scenes only: 0 no far land, 1 as in the game, 2 far land over the loaded chunks as well, to compare the two. */
    static int mode = 1;

    static final int FOG_AT = 672 + HazeAir.PARAM_BYTES + CloudPass.PARAM_BYTES;
    private static final int RAIN_AT = FOG_AT + FogMap.PARAM_BYTES + HeldLights.BYTES;
    static final int WATER_AT = RAIN_AT + RainPass.AIR_BYTES, SMOKE_AT = WATER_AT + WaterHere.PARAM_BYTES + WavePass.PARAM_BYTES, PARAM_BYTES = SMOKE_AT + Smoke.PARAM_BYTES, AIR_LAYERS = 66, SUN = 128;      // the grid: airgrid.glsl
    private static ImageStage land, walk, bareWalk, beam, air, round, shadows;
    private static HazeSun hazeSun;
    private static double still = -1;
    private static int stillFor;
    private static HazeAir hazeAir;
    private static long[] params, paramAlloc, paramPtr;
    /** {image, allocation, view}: haze (far_air.comp), and from which height the sun clears far land (far_sun.comp). */
    /** Where far land can begin, a spot for 8 x 8 pixels; pictures wider than this go without at their edge. */
    private static final int BEAMS_X = 640, BEAMS_Y = 360;
    private static long[] airTable, sunTable, beams;
    /** The haze by direction in the world, for mirrors (airgrid.glsl); how many of its quarters are still those of another place. */
    private static final int ROUND = 64;
    private static long[] roundTable;
    private static int roundTurn, roundLeft;
    private static double roundX, roundY, roundZ;
    /** What each pixel's ray met (far_walk.comp), as large as the picture: 16 bytes a pixel. */
    private static long[] hits;
    private static int hitsWide, hitsHigh;
    /** What the haze's grid was made for. */
    private static SkyQuality.Haze airFor;
    /** Where the table of the sun lies (corner, height, blocks a spot) and of which view it is. */
    private static double[] sunLies;
    private static int sunTurn;
    private static double eyeX, eyeZ;
    private static boolean rowsLeft;
    private static boolean tablesReady, failed, ran, prepared;
    private static double gpuMsSum, gpuMsMax, tableMsSum;
    private static long gpuSamples;

    private FarPass() {}

    static boolean ranLastRecord() { return ran; }
    static void newRecord() { ran = prepared = rowsLeft = false; }
    /** The shading may look at far land: compiled in (FARLAND in shade.comp) from the start, so nothing has to be compiled when the first tiles arrive. */
    static boolean inShading() { return MOD && !failed && mode != 0 && FarQuality.chunks > 0; }
    /** Where the shading finds the parameters, 0 before {@link #prepare} had anything. */
    static long paramsAddress(int slot) { return params == null ? 0 : AccelUtil.bufferAddress(Vulkan.getVkDevice(), params[slot]); }
    static long airView() { return airTable == null ? 0 : airTable[2]; }
    static long roundView() { return roundTable == null ? 0 : roundTable[2]; }
    static long hazeSunView() { return hazeSun.view(); }
    static long sunView() { return sunTable == null ? 0 : sunTable[2]; }
    static void addGpuMs(double ms) { gpuSamples++; gpuMsSum += ms; gpuMsMax = Math.max(gpuMsMax, ms); }
    static double gpuMsPerFrame() { return gpuSamples == 0 ? 0 : gpuMsSum / gpuSamples; }
    static double gpuMsMax() { return gpuMsMax; }
    static void addTableMs(double ms) { tableMsSum += ms; }
    static double tableMsPerFrame() { return gpuSamples == 0 ? 0 : tableMsSum / gpuSamples; }
    static void resetStats() { gpuSamples = 0; gpuMsSum = gpuMsMax = tableMsSum = 0; if (MOD) FarLand.get().resetStats(); }
    static boolean settled() { return !inShading() || !FarLand.outdated() && FarLand.get().settled(); }

    private static void init() {
        int frames = Math.max(1, Renderer.getFramesNum());
        params = new long[frames]; paramAlloc = new long[frames]; paramPtr = new long[frames];
        for (int i = 0; i < frames; i++) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), PARAM_BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            params[i] = b[0]; paramAlloc[i] = b[1]; paramPtr[i] = b[2];
        }
        land = new ImageStage("far.comp", "far land", 17, 3, true, 48, 1).linear(0, 1, 2, 8, 12, 13, 16).repeating(7, 9, 15).atlas(11);
        walk = new ImageStage("far_walk.comp", "far walk", 3, 1, false, 8, 1).atlas(2);
        bareWalk = new ImageStage("far_walk.comp", "far walk", 3, 1, false, 8, 1, "NO_PLANTS").atlas(2);
        beam = new ImageStage("far_beam.comp", "far beams", 0, 1, false, 8, 1);
        air = new ImageStage("far_air.comp", "far air", 8, 1, true, 24, 1).linear(0, 1, 2, 3, 4, 5, 7).repeating(6);
        round = new ImageStage("far_air.comp", "far air around", 8, 1, true, 24, 1, "AROUND").linear(0, 1, 2, 3, 4, 5, 7).repeating(6);
        shadows = new ImageStage("far_sun.comp", "far sun", 2, 1, true, 16, 1).linear(0, 1);
        airFor = SkyQuality.haze;
        airTable = table(airFor.wide, airFor.high, AIR_LAYERS, VK_FORMAT_R16G16B16A16_SFLOAT);
        roundTable = table(ROUND, ROUND, 65, VK_FORMAT_R16G16B16A16_SFLOAT);
        hazeSun = new HazeSun();
        hazeAir = new HazeAir();
        sunTable = table(SUN, SUN, VK_FORMAT_R16G16_SFLOAT);
        beams = table(BEAMS_X, BEAMS_Y, VK_FORMAT_R32_SFLOAT);
    }

    /** Another haze quality: the grid anew. The next frame's barrier brings both images into their layout again; the sun's is written whole. */
    private static void regrid() {
        if (airFor == SkyQuality.haze) return;
        Vulkan.waitIdle();
        airFor = SkyQuality.haze;
        long[] made = table(airFor.wide, airFor.high, AIR_LAYERS, VK_FORMAT_R16G16B16A16_SFLOAT);
        vkDestroyImageView(Vulkan.getVkDevice(), airTable[2], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), airTable[0], airTable[1]);
        airTable = made;
        tablesReady = false;
        sunLies = null;
    }

    static long[] table(int w, int h, int format) { return table(w, h, 1, format); }
    /** {image, allocation, view}; with more than one layer a 3D image. */
    static long[] table(int w, int h, int layers, int format) { return table(w, h, layers, format, false); }
    /** Flat layers beside each other, not a volume: nothing is filtered between them, which costs half. */
    static long[] sheets(int w, int h, int layers, int format) { return table(w, h, layers, format, true); }
    private static long[] table(int w, int h, int layers, int format, boolean flat) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(layers > 1 && !flat ? VK_IMAGE_TYPE_3D : VK_IMAGE_TYPE_2D).format(format)
                    .extent(e -> e.width(w).height(h).depth(flat ? 1 : layers)).mipLevels(1).arrayLayers(flat ? layers : 1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL).usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), "far table");
            long image = p.get(0);
            var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image).viewType(flat ? VK_IMAGE_VIEW_TYPE_2D_ARRAY : layers > 1 ? VK_IMAGE_VIEW_TYPE_3D : VK_IMAGE_VIEW_TYPE_2D).format(format);
            vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(flat ? layers : 1);
            check(vkCreateImageView(Vulkan.getVkDevice(), vi, null, p), "far table view");
            return new long[]{image, pa.get(0), p.get(0)};
        }
    }

    /**
     * Before the shading: new tiles, the parameters, the tables of the air and of the sun behind far land. The shading looks at far land, too.
     * cam: position, then the way since the last frame; eye: from the camera position (view bobbing).
     */
    static void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, Matrix4f invViewProj, Matrix4f prevViewProj, double[] cam,
                        boolean hasPrev, org.joml.Vector3f eye, float jitterX, float jitterY) {
        if (MOD && FarLand.outdated()) {           // a setting changed: a still moment is fine
            net.vulkanmod.vulkan.Vulkan.waitIdle();
            FarLand.close();
            sunLies = null;
            failed = false;                        // what did not fit may fit now
        }
        if (!inShading()) return;
        try (MemoryStack stack = outer.push()) {
            if (land == null) init();
            regrid();
            AccelFrame.stamp(cb, slot, AccelFrame.FAR + 2);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "far land: new tiles and tables");
            FarLand far = FarLand.get();
            double x = cam[0] + eye.x, y = cam[1] + eye.y, z = cam[2] + eye.z;
            boolean any = far.update(cb, slot, stack, x, y, z, AccelFrame.scheduler());
            int cx = (int) Math.floor(x) >> 4, cz = (int) Math.floor(z) >> 4;
            int reach = Math.min(net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance() + 2, NearMask.SIDE / 2 - 1);
            ByteBuffer b = MemoryUtil.memByteBuffer(paramPtr[slot], PARAM_BYTES).order(ByteOrder.nativeOrder());
            invViewProj.get(0, b);
            prevViewProj.get(64, b);
            b.position(128);
            b.putFloat(eye.x).putFloat(eye.y).putFloat(eye.z).putFloat((float) y);
            b.putFloat((float) cam[3]).putFloat((float) cam[4]).putFloat((float) cam[5]).putFloat(hasPrev ? 1f : 0f);
            b.putFloat(jitterX).putFloat(jitterY).putFloat((float) (x - cx * 16.0)).putFloat((float) (z - cz * 16.0));
            b.putInt(g.width).putInt(g.height).putInt(far.levels()).putInt(far.wide());
            b.putFloat((float) (0.5 / PlanetModel.radiusBlocks())).putFloat(any ? far.highest() : 0).putFloat(any ? far.floor() : 0).putFloat(far.reach() * 1.5f);
            b.putInt(cx).putInt(cz).putInt(reach).putInt(mode);
            // the table of the sun: its spots stay where they are in the world while the camera moves
            int spot = 1;
            while (spot * SUN < (reach * 2 + 1) * 16) spot *= 2;
            double left = (Math.floor(x / spot) - SUN / 2) * spot, near = (Math.floor(z / spot) - SUN / 2) * spot;
            double base = Math.floor(y / 128) * 128;
            b.putFloat((float) (x - left)).putFloat((float) (z - near)).putFloat(any ? 1f / (spot * SUN) : 0).putFloat((float) base);
            Vector4f mid = invViewProj.transform(new Vector4f(0, 0, 0.5f, 1)), above = invViewProj.transform(new Vector4f(0, 2f / g.height, 0.5f, 1));
            b.putFloat(new Vector3f(mid.x, mid.y, mid.z).div(mid.w).sub(eye).normalize().distance(new Vector3f(above.x, above.y, above.z).div(above.w).sub(eye).normalize())).putFloat(far.complete()).putFloat(far.haze())
                    .putFloat(FarQuality.textureLens(net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance()));
            double[] lies = {left, near, base, spot, far.views()};
            boolean whole = !java.util.Arrays.equals(lies, sunLies);       // else a quarter of the rows a frame
            sunLies = lies;
            if (any) {
                try (MemoryStack before = stack.push()) {       // land that has just arrived, and what the last frame did with the haze's images
                    var all = VkMemoryBarrier.calloc(1, before).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                            .dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
                    vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, all, null, null);
                }
                far.put(b, x, z);
                eyeX = x;
                eyeZ = z;
                hazeSun.prepare(cb, slot, stack, paramsAddress(slot), x, y, z, far.reach(), SkyPass.sun());
                b.position(640);
                hazeSun.put(b, x, z);
                hazeAir.prepare(cb, slot, stack, x, z, b);
                CloudPass.prepare(cb, slot, stack, paramsAddress(slot), x, y, z, hazeAir, far.haze() <= 0 || SkyPass.airless(), b);
                haze = far.haze();
                b.position(FOG_AT);
                FogMap.prepare(cb, slot, stack, paramsAddress(slot), x, z, hazeAir, haze <= 0 || SkyPass.airless(), b);
                b.position(FOG_AT + 32);
                CaveFog.prepare(x, y, z, b);
            }
            b.position(RAIN_AT);
            RainPass.air(b, x, y, z);
            b.position(WATER_AT);
            WaterHere.prepare(x, y, z, b);
            WavePass.prepare(slot, x, y, z, b, any);
            b.position(SMOKE_AT);
            Smoke.prepare(cb, slot, stack, paramsAddress(slot), x, y, z, any, b);
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), paramAlloc[slot], 0, PARAM_BYTES);

            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                    .dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            if (!tablesReady) {
                roundLeft = 4;
                var i = VkImageMemoryBarrier.calloc(4, stack);
                for (int t = 0; t < 4; t++) {
                    i.get(t).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                            .newLayout(VK_IMAGE_LAYOUT_GENERAL).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                            .image((t == 0 ? airTable : t == 1 ? sunTable : t == 2 ? beams : roundTable)[0]);
                    i.get(t).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                }
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, i);
                tablesReady = true;
            }
            // without air the tables say nothing but how light comes from around, and that changes only while the planet below the End comes up
            double now = SkyPass.airless() ? SkyPass.inSpace() ? 1 + EarthPass.strength() : 0 : -1;
            stillFor = now >= 0 && now == still ? stillFor + 1 : 0;
            still = now;
            if (any && stillFor < 8) {
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
                air.record(cb, slot, 0, stack, new long[]{SkyPass.transView(), SkyPass.scatterView(), SkyPass.skyViewView(), hazeSun.view(), hazeAir.view(0), hazeAir.view(1), cloudLight(), CloudPass.soft()}, new long[]{airTable[2]}, SkyPass.ubo(slot), 64, airFor.wide, airFor.high, stack.calloc(24).putLong(0, paramsAddress(slot)).putInt(8, airFor.looks));
                // a quarter of its rows a frame; all of them for a new place
                if (Math.abs(x - roundX) + Math.abs(y - roundY) + Math.abs(z - roundZ) > 64) roundLeft = 4;
                roundX = x; roundY = y; roundZ = z;
                int every = roundLeft > 0 ? 1 : 4;
                roundLeft = 0;
                round.record(cb, slot, 0, stack, new long[]{SkyPass.transView(), SkyPass.scatterView(), SkyPass.skyViewView(), hazeSun.view(), hazeAir.view(0), hazeAir.view(1), cloudLight(), CloudPass.soft()}, new long[]{roundTable[2]}, SkyPass.ubo(slot), 64, ROUND, ROUND / every,
                        stack.calloc(24).putLong(0, paramsAddress(slot)).putInt(8, airFor.looks).putInt(12, every).putInt(16, every == 1 ? 0 : roundTurn++ & 3));
            }
            if (any) {
                if (whole) shadows(cb, slot, stack, 1, 0);
                else rowsLeft = true;
            }
            if (any) CloudPass.pictureOf(cb, slot, stack);
            AccelFrame.stamp(cb, slot, AccelFrame.FAR + 3);       // the shading's own barrier follows
            prepared = any;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
    }

    /** The clouds' light, or any image of its kind while there is none: then nobody looks at it. */
    private static float haze;
    /** Far land is ready, and the haze before it is not only that of a cave deep below ground. */
    static boolean airBefore() { return prepared && !failed && haze > 0 && !SkyPass.airless(); }
    /** Far land's numbers are written, so the air close by can be worked out, whatever is in it. */
    static boolean ready() { return prepared && !failed && !SkyPass.airless(); }
    /** There is smoke in the air here (Smoke.java). */
    static boolean smoky() { return prepared && !failed && Smoke.on(); }
    static long weatherView(int i) { return hazeAir.view(i); }
    /** What the air close by needs that is only known once the lamps are: fogWaves.zw and held (farparams.glsl). The card reads it after this frame is handed over. */
    static void nearAir(int slot, boolean near, boolean clouds, double[] eyeInScene) {
        ByteBuffer b = MemoryUtil.memByteBuffer(paramPtr[slot], PARAM_BYTES).order(ByteOrder.nativeOrder());
        b.position(FOG_AT + FogMap.PARAM_BYTES);
        int held = near ? LightList.heldForAir(b, eyeInScene) : 0;
        b.putFloat(FOG_AT + 24, clouds ? 2 : near ? 1 : 0).putFloat(FOG_AT + 28, held);
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), paramAlloc[slot], FOG_AT, FogMap.PARAM_BYTES + HeldLights.BYTES);
    }
    static long cloudLight() { return CloudPass.lightView() != 0 ? CloudPass.lightView() : airTable[2]; }

    private static void shadows(VkCommandBuffer cb, int slot, MemoryStack stack, int every, int turn) {
        ByteBuffer rows = stack.malloc(16).putLong(0, paramsAddress(slot)).putInt(8, every).putInt(12, turn);
        shadows.record(cb, slot, 0, stack, new long[]{SkyPass.skyViewView(), SkyPass.transView()}, new long[]{sunTable[2]}, SkyPass.ubo(slot), 64, SUN, SUN / every, rows);
    }

    /** A quarter of the sun's table, beside the shading that reads it: a spot is a frame old or new, both are right. A few long marches take longer than all the rest. */
    static void besideShading(VkCommandBuffer cb, int slot, MemoryStack outer) {
        if (prepared) hazeSun.besideShading(cb, slot, outer, paramsAddress(slot), eyeX, eyeZ);
        if (!rowsLeft) return;
        rowsLeft = false;
        try (MemoryStack stack = outer.push()) { shadows(cb, slot, stack, 4, sunTurn++ & 3); }
    }

    /** Far land behind the loaded chunks, after the denoiser. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, SignalTargets signals) {
        if (!prepared || failed || ShadePass.cameraInWater()) return;
        try (MemoryStack stack = outer.push()) {
            var from = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            int ex = net.minecraft.util.Mth.floor(from.x), ez = net.minecraft.util.Mth.floor(from.z);
            long columns = GroundMap.waterAddress();
            ByteBuffer push = stack.calloc(16, 48).putLong(0, paramsAddress(slot)).putLong(8, WavePass.address(slot)).putInt(16, signals == null ? 0 : 1)
                    .putInt(20, ex & GroundMap.SIZE - 1 | (ez & GroundMap.SIZE - 1) << 16).putLong(24, columns)
                    .putFloat(32, (float) (from.x - ex)).putFloat(36, (float) from.y).putFloat(40, (float) (from.z - ez)).putFloat(44, columns == 0 ? 0 : WaterHere.room(from.x, from.y, from.z));
            long none = g.view[GBuffer.IDS];
            AccelFrame.stamp(cb, slot, AccelFrame.FAR);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "far land");
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                    .dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            beam.record(cb, slot, 0, stack, new long[0], new long[]{beams[2]}, 0, 0, Math.min(BEAMS_X, (g.width + 7) / 8), Math.min(BEAMS_Y, (g.height + 7) / 8), push.duplicate().limit(8));
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            if (hits == null || hitsWide != g.width || hitsHigh != g.height) {
                net.vulkanmod.vulkan.Vulkan.waitIdle();
                drop(hits);
                hits = table(hitsWide = g.width, hitsHigh = g.height, VK_FORMAT_R32G32B32A32_UINT);
                var i = VkImageMemoryBarrier.calloc(1, stack);
                i.get(0).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                        .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(hits[0]);
                i.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, i);
            }
            (FarQuality.textures > 0 ? walk : bareWalk).record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], beams[2], 0}, new long[]{hits[2]}, 0, 0, g.width, g.height * 2, push.duplicate().limit(8));
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            // groups of 8 x 4, one wave of 32: twice the rows ImageStage counts with
            land.record(cb, slot, 0, stack, new long[]{SkyPass.skyViewView(), SkyPass.transView(), airTable[2], none, g.view[GBuffer.NORMAL],
                            signals == null ? none : signals.view[SignalTargets.DIRECT], signals == null ? none : signals.view[SignalTargets.EXTRA], cloudLight(), CloudPass.picture(), FogMap.view(), hits[2], 0, hazeAir.view(0), hazeAir.view(1), WavePass.on() ? WavePass.hitsView() : none, WavePass.on() ? WavePass.smallView() : noSheets(cb, stack), roundTable[2]},
                    new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.MOTION], colourView}, SkyPass.ubo(slot), 64, g.width, g.height * 2, push);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            AccelFrame.stamp(cb, slot, AccelFrame.FAR + 1);
            ran = true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
    }

    private static long[] empty;
    /** Where a shader wants sheets and there are none. */
    private static long noSheets(VkCommandBuffer cb, MemoryStack stack) {
        if (empty == null) CloudPass.toGeneral(cb, stack, empty = sheets(1, 1, 2, VK_FORMAT_R16G16B16A16_SFLOAT));
        return empty[2];
    }

    private static void drop(long[] t) {
        if (t == null) return;
        vkDestroyImageView(Vulkan.getVkDevice(), t[2], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
    }

    static void close() {
        if (land != null) {
            land.close(); walk.close(); bareWalk.close(); beam.close(); air.close(); round.close(); shadows.close(); hazeSun.close(); hazeAir.close();
            for (long[] t : new long[][]{airTable, roundTable, sunTable, beams, hits, empty}) drop(t);
            hits = empty = null;
            for (int i = 0; i < params.length; i++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), params[i], paramAlloc[i]);
            land = null;
            params = null;
            airTable = roundTable = sunTable = beams = null;
            tablesReady = false;
            sunLies = null;
        }
        CloudPass.close();
        FogMap.close();
        Smoke.close();
        NearAir.close();
        WaterPass.close();
        GlassPass.close();
        WavePass.close();
        if (MOD) FarLand.close();
    }
}
