package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.vulkanmod.Initializer;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.vulkan.VK12.*;

/**
 * Clouds from the weather (docs/plans/V2/clouds.md). Before the haze and the shading: the maps of where clouds stand and the volume of light behind them, a part of each a frame
 * ({@link #prepare}). After far land: the march along the camera's rays, laid over the picture before the upscaler ({@link #record}). Works on {@link FarPass}' parameters.
 */
final class CloudPass {
    /** 0 none, 1 as in the game, 2 a ray for every pixel of the half-size picture, 3 without those close by in the near grid (bench key "clouds"; -Dhalcyon.clouds). */
    static int mode = Integer.getInteger("halcyon.clouds", 1);
    /** Dev: this many times the steps, to compare with. */
    static float finer = Float.parseFloat(System.getProperty("halcyon.cloudSteps", "1"));
    static final int PARAM_BYTES = 240;

    static final int MAP = 512, COLUMNS = 256, HEIGHTS = 32, LEVELS = 3, TURNS = 16;
    static final double[] WIDTH = {MAP * 32.0, MAP * 128.0, MAP * 512.0};
    /** Seconds one of the two overlapping patterns lives. */
    static final double LIFE = 1800;
    /** The picture of the whole sky (skypicture.glsl) and its soft copy, pixels to a side. */
    static final int PICTURE = 1024, SOFT = 64;
    /** Blocks after which the noise of the heads repeats, the small ones' and the towers' (cloud.glsl). */
    static final double BILLOWS = 1024, WIDE = 3520;
    /** The same of the layers above (veil.glsl): the middle one's cells and the patches they stand in, the high one's fibres and patches. */
    static final double CELLS = 4096, FIBRES = 18432, CELL_PATCHES = 24576, FIBRE_PATCHES = 49152;
    private static final double LEAN_FROM = 463;
    /** The light's way through the clouds is never flatter than 4 degrees. */
    private static final float FLATTEST = 0.07f;

    private record Files(CloudNoise.Flat noise, CloudShapes shapes) {}
    private static CompletableFuture<Files> files;
    private static ImageStage noiseStage, mapStage, lightStage, marchStage, buildStage, layStage, pictureStage, softStage;
    /** {image, allocation, view} each. */
    private static VeilNoise veil;
    private static long[] flat, table, noise, mapA, mapB, mapC, picture, soft, rays, raysFar;
    /** The half-size picture of this frame and of the last: light and what passes, distances. */
    private static final long[][] seen = new long[2][], far = new long[2][];
    private static final long[][] light = new long[2][];
    /** Of each volume of light: xy toward the light, height it counts from, length of the way a block up; lowest, 1 / height, highest. */
    private static final float[][] lies = new float[2][];
    private static int shown, row, turn, width, height, frame;
    /** swap: the volume that was finished in the last frame is read from now on. */
    private static boolean failed, on, tablesRan, marchRan, bySun, swap;
    /** The last picture cannot be used: the clock, the place or the size jumped, or there was none. */
    private static boolean fresh = true, hadSmoke;
    private static float blownX, blownZ;
    /** How much of the light in the clouds goes by the volume ({@link #own}), and the height of their foot over the camera. */
    private static float own, base;
    private static long madeAt;
    /** The picture: which part comes next; there is one; all of it anew; the height it is seen from. */
    private static int round;
    private static boolean pictured, repaint, closeBy;
    private static double lastSeconds = Double.NaN, lastX, lastZ, driftX, driftZ, leanX, leanZ, midX, midZ, highX, highZ;
    private static double mapsMs, marchMs, layMs;
    private static long mapSamples, marchSamples;

    private CloudPass() {}

    static boolean tablesRan() { return tablesRan; }
    static boolean marchRan() { return marchRan; }
    static void newRecord() { tablesRan = marchRan = false; }
    static void addTableMs(double ms) { mapsMs += ms; mapSamples++; }
    static void addMarchMs(double march, double lay) { marchMs += march; layMs += lay; marchSamples++; }
    static double tableMsPerFrame() { return mapSamples == 0 ? 0 : mapsMs / mapSamples; }
    static double marchMsPerFrame() { return marchSamples == 0 ? 0 : marchMs / marchSamples; }
    static double layMsPerFrame() { return marchSamples == 0 ? 0 : layMs / marchSamples; }
    static void resetStats() { mapsMs = marchMs = layMs = 0; mapSamples = marchSamples = 0; }
    /** What the shading and the haze read; before there are clouds {@link #on} keeps them from looking. */
    static long lightView() { return light[shown] == null ? 0 : light[shown][2]; }
    static long picture() { return picture == null ? SkyPass.transView() : picture[2]; }
    static long soft() { return soft == null ? SkyPass.transView() : soft[2]; }
    static long repeating() { return lightStage.repeating(); }
    static boolean ready() { return noiseStage != null && !failed; }

    /** Where the eye is in a map of this width, 0 to 1. A place keeps its pixel wherever the camera goes. */
    static float within(double at, double width) { return (float) ((at / width) - Math.floor(at / width)); }

    /** Which life began when: its age in seconds, and where in the noise it lies. */
    static double age(double seconds, int life) { double t = seconds / LIFE + 0.5 * life; return (t - Math.floor(t)) * LIFE; }
    /** Share of the second life: each is born and dies with none. */
    static double share(double seconds) { return 1 - Math.abs(2 * age(seconds, 1) / LIFE - 1); }
    static double born(double seconds, int life, int axis) {
        long g = (long) Math.floor(seconds / LIFE + 0.5 * life) * 2 + life;
        long h = (g * 0x9E3779B97F4A7C15L ^ axis * 0xC2B2AE3D27D4EB4FL) * 0xD6E8FEB86659FD93L;
        return (h ^ h >>> 32) * 0x9E3779B97F4A7C15L >>> 40 & 0xFFFF;
    }

    /** Toward the light: xz blocks a block up, w the length of the way a block up. */
    static float[] slant(float x, float y, float z) {
        float up = Math.max(y, FLATTEST);
        return new float[]{x / up, z / up, (float) Math.sqrt(x * x / (up * up) + z * z / (up * up) + 1)};
    }

    /** The sine of the sun's height at which the volume of light changes from sun to moon: when a cloud that high above the camera has just lost it. */
    static float turn(float high) {
        double up = Math.max(high - PlanetModel.SURFACE_Y, 0) / PlanetModel.radiusBlocks();
        return (float) -Math.sqrt(up * (2 + up)) / (float) (1 + up) - 0.02f;
    }
    private static float rise(float from, float to, float x) { x = Math.clamp((x - from) / (to - from), 0f, 1f); return x * x * (3 - 2 * x); }
    /** How much of its light the clouds take by way of the volume. None at the change, so nobody sees it: there both lights fall on every cloud as on an average one. */
    static float own(boolean bySun, float sunY, float turn) { return bySun ? rise(turn, turn + 0.02f, sunY) : 1 - rise(turn - 0.04f, turn, sunY); }
    /** The same for the shadows of clouds on the land, which loses the sun earlier than they do. */
    static float onLand(boolean bySun, float sunY, float own) { return bySun ? rise(-0.035f, -0.01f, sunY) : own; }
    /** The game's rain and snow end here, the foot of the clouds over the camera. Without clouds of ours they go up as far as the game likes. */
    /** Between which heights low clouds are, y; the first above the second: none. */
    static float foot() { return on ? base : 1e9f; }
    /** There may be clouds within the near grid's reach: then they are in it, and the march begins behind it (NearAir). */
    static boolean closeBy() { return on && closeBy; }
    /** Is a height that near to a layer? */
    static boolean near(double y, double from, double to) { return y > from - 256 && y < to + 256; }
    /** What near_air.comp reads of the clouds, in the order of its bindings. */
    static long[] views() { return new long[]{mapA[2], mapB[2], mapC[2], table[2], noise[2], light[shown][2], FarPass.airView(), FarPass.hazeSunView(), veil.fibres(), veil.cells()}; }
    /** As the march gets it: which light the volume is of, how much goes by it, over two heights of it or not. */
    static void pushLight(ByteBuffer push, int at) { push.putInt(at, bySun ? 1 : 0).putFloat(at + 4, own).putInt(at + 8, SkyQuality.clouds.smooth ? 1 : 0); }
    static int rainTop() { return on && System.nanoTime() - madeAt < 1_000_000_000L ? (int) Math.floor(base) : Integer.MAX_VALUE; }

    /** What the middle layer lets through of all light, where it is closed. */
    private static final float MIDDLE_LEAVES = 0.7f;
    /** The land's height under the camera; where nothing is loaded, the sea's. */
    private static float ground(double x, double z) {
        var level = Minecraft.getInstance().level;
        return level == null ? 63 : level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
    }
    /** What a closed layer lets through of all light: the rest goes back up. A place in it holds about half of what the thickest cloud does. */
    static float through(float blocks, float wet) { return 1 / (1 + 0.11f * 0.05f * blocks * (1 + wet)); }

    private static final ShaderAhead.Stage[] shaders = {
            new ShaderAhead.Stage("cloud noise", () -> new ImageStage("cloud_noise.comp", "cloud noise", 0, 1, false, 0, 1)),
            new ShaderAhead.Stage("cloud map", () -> new ImageStage("cloud_map.comp", "cloud map", 4, 3, false, 16, 1).linear(1, 2, 3).repeating(0)),
            new ShaderAhead.Stage("cloud light", () -> new ImageStage("cloud_light.comp", "cloud light", 8, 1, false, 48, 1).linear(2).repeating(0, 1, 3, 4, 5, 6, 7)),
            new ShaderAhead.Stage("cloud march", () -> new ImageStage("cloud_march.comp", "cloud march", 14, 2, true, 36, 1).linear(2, 5, 6, 7, 9).repeating(0, 1, 3, 4, 10, 11, 12, 13)),
            new ShaderAhead.Stage("cloud build", () -> new ImageStage("cloud_build.comp", "cloud build", 4, 2, false, 28, 1)),
            new ShaderAhead.Stage("cloud lay", () -> new ImageStage("cloud_lay.comp", "cloud lay", 6, 2, true, 64, 1).linear(0, 3, 4, 5)),
            new ShaderAhead.Stage("sky picture", () -> new ImageStage("sky_picture.comp", "sky picture", 12, 1, true, 32, 1).linear(2, 5, 6, 7, 8).repeating(0, 1, 3, 4, 9, 10, 11)),
            new ShaderAhead.Stage("soft sky", () -> new ImageStage("sky_picture.comp", "soft sky", 1, 1, false, 0, 1, "SOFT").linear(0)),
            new ShaderAhead.Stage("smoke march", () -> new ImageStage("cloud_march.comp", "smoke march", 3, 2, false, 36, 1, "SMOKE").repeating(1, 2))};
    /** Clouds are first needed when the weather is known, or only when the player first comes up from deep below ground. */
    static void ahead() {
        if (failed || mode == 0 || SkyQuality.clouds == SkyQuality.Clouds.OFF) return;
        for (ShaderAhead.Stage s : shaders) s.ahead();
        VeilNoise.ahead();
    }
    private static void init() {
        noiseStage = shaders[0].get();
        mapStage = shaders[1].get();
        lightStage = shaders[2].get();
        marchStage = shaders[3].get();
        buildStage = shaders[4].get();
        layStage = shaders[5].get();
        flat = FarPass.table(CloudNoise.SIZE, CloudNoise.SIZE, 1, VK_FORMAT_R16G16_SFLOAT);
        table = FarPass.table(CloudShapes.STRENGTHS, CloudShapes.HEIGHTS * CloudShapes.TILES, CloudShapes.TILES, VK_FORMAT_R16G16B16A16_SFLOAT);
        if (noise == null) noise = FarPass.table(128, 128, 128, VK_FORMAT_R16G16_SFLOAT);
        mapA = FarPass.table(MAP, MAP, LEVELS, VK_FORMAT_R16G16B16A16_SFLOAT);
        mapB = FarPass.table(MAP, MAP, LEVELS, VK_FORMAT_R16G16B16A16_SFLOAT);
        pictureStage = shaders[6].get();
        softStage = shaders[7].get();
        picture = FarPass.table(PICTURE, PICTURE, 1, VK_FORMAT_R16G16B16A16_SFLOAT);
        soft = FarPass.table(SOFT, SOFT, 1, VK_FORMAT_R16G16B16A16_SFLOAT);
        mapC = FarPass.table(MAP, MAP, LEVELS, VK_FORMAT_R16G16B16A16_SFLOAT);
        veil = new VeilNoise();
        for (int i = 0; i < 2; i++) light[i] = FarPass.table(COLUMNS, COLUMNS, HEIGHTS * LEVELS, VK_FORMAT_R16_SFLOAT);
    }

    private static Files read() {
        try (var in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.fromNamespaceAndPath("vulkanmod", "halcyon/clouds/shape.png"))) {
            return new Files(CloudNoise.make(), CloudShapes.load(in));
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    /** The noise alone, for smoke and lava: there may be no clouds here, or none wanted. */
    static long noise(VkCommandBuffer cb, int slot, MemoryStack outer) {
        if (noise == null) {
            noise = FarPass.table(128, 128, 128, VK_FORMAT_R16G16_SFLOAT);
            toGeneral(cb, outer, noise);
            shaders[0].get().record(cb, slot, 0, outer, new long[0], new long[]{noise[2]}, 0, 0, 128, 128, null);
            barrier(cb, outer);
        }
        return noise[2];
    }

    static void barrier(VkCommandBuffer cb, MemoryStack outer) {
        try (MemoryStack stack = outer.push()) {
            var m = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, m, null, null);
        }
    }
    static void toGeneral(VkCommandBuffer cb, MemoryStack outer, long[]... images) {
        try (MemoryStack stack = outer.push()) {
            var i = VkImageMemoryBarrier.calloc(images.length, stack);
            for (int t = 0; t < images.length; t++) {
                i.get(t).sType$Default().dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                        .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(images[t][0]);
                i.get(t).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(VK_REMAINING_ARRAY_LAYERS);
            }
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, null, i);
        }
    }

    /** Once: noise and table to the card. The buffer stays until {@link #close}: it is small, and the card may still read it. */
    private static long[] staging;
    private static void bring(VkCommandBuffer cb, int slot, MemoryStack outer, Files f) {
        int n = f.noise.v().length, bytes = (n + f.shapes.v.length) * 2;
        staging = AccelUtil.createBuffer(Vulkan.getAllocator(), bytes, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, true);
        var out = MemoryUtil.memByteBuffer(staging[2], bytes).order(ByteOrder.nativeOrder()).asShortBuffer();
        for (float v : f.noise.v()) out.put(Float.floatToFloat16(v));
        for (float v : f.shapes.v) out.put(Float.floatToFloat16(v));
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), staging[1], 0, bytes);
        toGeneral(cb, outer, flat, table, noise, mapA, mapB, mapC, light[0], light[1], picture, soft);
        try (MemoryStack stack = outer.push()) {
            var copy = VkBufferImageCopy.calloc(1, stack);
            copy.imageSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.imageExtent().set(CloudNoise.SIZE, CloudNoise.SIZE, 1);
            vkCmdCopyBufferToImage(cb, staging[0], flat[0], VK_IMAGE_LAYOUT_GENERAL, copy);
            copy.bufferOffset(n * 2L);
            copy.imageExtent().set(CloudShapes.STRENGTHS, CloudShapes.HEIGHTS * CloudShapes.TILES, CloudShapes.TILES);
            vkCmdCopyBufferToImage(cb, staging[0], table[0], VK_IMAGE_LAYOUT_GENERAL, copy);
            var m = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, m, null, null);
            noiseStage.record(cb, slot, 0, stack, new long[0], new long[]{noise[2]}, 0, 0, 128, 128, null);
        }
        barrier(cb, outer);
    }

    /**
     * Before the haze: writes the clouds' part of the parameters, renews a part of the maps and of the light. b stands where that part begins (farparams.glsl, cloudAt); it is always filled.
     * under: the camera is deep below ground, or there is no air here.
     */
    static void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, long params, double x, double y, double z, HazeAir air, boolean under, ByteBuffer b) {
        int begin = b.position();
        if (swap) shown = 1 - shown;
        swap = false;
        for (int i = 0; i < PARAM_BYTES; i += 4) b.putFloat(begin + i, 0);
        boolean was = on;
        on = false;
        if (mode == 0 || SkyQuality.clouds == SkyQuality.Clouds.OFF || failed) return;
        try {
            if (files == null) { files = CompletableFuture.supplyAsync(CloudPass::read); return; }
            if (!files.isDone()) return;
            WeatherGrid.Grids after = air.after(), before = air.before();
            if (under || after == null || air.on() <= 0) { lastSeconds = Double.NaN; return; }
            float low = Math.min(after.low(), before == null ? 1e9f : before.low()), high = Math.max(after.high(), before == null ? -1e9f : before.high());
            boolean some = high > low, middle = after.middle() || before != null && before.middle(), ice = after.ice() || before != null && before.ice();
            if (!some && !middle && !ice) { lastSeconds = Double.NaN; return; }
            if (!some) { low = 896; high = 1024; }              // the light under the layers above still needs a volume to be kept in
            AccelFrame.stamp(cb, slot, AccelFrame.CLOUD);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "clouds: maps and light");
            double seconds = air.seconds(), dt = seconds - lastSeconds;
            boolean anew = lies[shown] == null || !(Math.abs(dt) < 5) || Math.max(Math.abs(x - lastX), Math.abs(z - lastZ)) > 1500;
            if (noiseStage == null) { Files f = files.get(); init(); bring(cb, slot, outer, f); anew = true; }
            boolean had = veil.ready();
            veil.go(cb, slot, outer);
            anew |= veil.ready() != had;
            middle &= veil.ready();
            ice &= veil.ready();
            double toX = air.cloud(CloudModel.LEAN_X), toZ = air.cloud(CloudModel.LEAN_Z), k = anew ? 1 : Math.clamp(dt * 0.3, 0, 1);
            leanX += (toX - leanX) * k;
            leanZ += (toZ - leanZ) * k;
            if (!anew) { driftX += air.cloud(CloudModel.CARRIED_X) * dt; driftZ += air.cloud(CloudModel.CARRIED_Z) * dt; }
            if (!anew) {
                midX += air.cloud(CloudModel.MID_X) * dt; midZ += air.cloud(CloudModel.MID_Z) * dt;
                highX += air.cloud(CloudModel.HIGH_X) * dt; highZ += air.cloud(CloudModel.HIGH_Z) * dt;
            }
            blownX = anew ? 0 : (float) (air.cloud(CloudModel.CARRIED_X) * dt);
            blownZ = anew ? 0 : (float) (air.cloud(CloudModel.CARRIED_Z) * dt);
            fresh |= anew || !was;
            lastSeconds = seconds; lastX = x; lastZ = z;
            low = (float) Math.floor(low / 32) * 32;
            high = (float) Math.ceil(high / 64) * 64;

            int back = 1 - shown;
            if (row == 0 || anew) {            // the next volume of light, for the light as it is now
                Vector3f sun = SkyPass.sun(), l = sun.y > turn(high) ? sun : SkyPass.moon();
                float[] s = slant(l.x, l.y, l.z);
                lies[back] = new float[]{s[0], s[1], Math.min(low + 200, high), s[2], low, 1 / (high - low), high, l == sun ? 1 : 0};
                row = 0;
            }
            boolean whole = row == TURNS - 1 || anew;
            float[] read = anew ? lies[back] : lies[shown];
            bySun = read[7] != 0;
            float sunY = SkyPass.sun().y;
            own = own(bySun, sunY, turn(read[6]));
            base = air.cloud(CloudModel.BASE);
            madeAt = System.nanoTime();
            for (int i = 0; i < LEVELS; i++) b.putFloat(within(x, WIDTH[i])).putFloat(within(z, WIDTH[i])).putFloat((float) (1 / WIDTH[i])).putFloat(0);
            b.putFloat((float) age(seconds, 0)).putFloat((float) age(seconds, 1)).putFloat((float) share(seconds)).putFloat(1);
            for (int i = 0; i < 2; i++) b.putFloat((float) (born(seconds, i, 0) / 65536)).putFloat((float) (born(seconds, i, 1) / 65536)).putFloat(0).putFloat(0);
            b.putFloat((float) leanX).putFloat((float) leanZ).putFloat((float) LEAN_FROM).putFloat(0);
            b.putFloat(within(x - driftX, BILLOWS)).putFloat(within(z - driftZ, BILLOWS)).putFloat(within(x - driftX, WIDE)).putFloat(within(z - driftZ, WIDE));
            for (int i = 0; i < 4; i++) b.putFloat(read[i]);
            for (int i = 4; i < 7; i++) b.putFloat(read[i]);
            b.putFloat(onLand(bySun, sunY, own));
            float cover = air.cloud(CloudModel.COVER), thick = air.cloud(CloudModel.THICK);
            // a grey sky: the low clouds, and where there are none the middle layer
            float mid = middle ? air.cloud(CloudModel.MID_COVER) : 0, covered = 1 - (1 - cover) * (1 - mid), left = through(thick, air.cloud(CloudModel.WET));
            b.putFloat(covered).putFloat(covered <= 0 ? 1 : (cover * left + (1 - cover) * mid * MIDDLE_LEAVES) / covered);
            b.putFloat(cover > 0.01f ? base : (float) CloudModel.MIDDLE).putFloat(1 / (cover > 0.01f ? Math.max(thick, 1) : (float) CloudModel.MIDDLE_THICK));
            b.putFloat(within(x - midX, CELLS)).putFloat(within(z - midZ, CELLS)).putFloat(within(x - highX, FIBRES)).putFloat(within(z - highZ, FIBRES));
            b.putFloat(within(x - midX, CELL_PATCHES)).putFloat(within(z - midZ, CELL_PATCHES)).putFloat(within(x - highX, FIBRE_PATCHES)).putFloat(within(z - highZ, FIBRE_PATCHES));
            b.putFloat(middle ? 1 : 0).putFloat(ice ? 1 : 0).putFloat(some ? high : 0).putFloat(Math.max(after.rain(), before == null ? 0 : before.rain()));
            pictured &= was;
            repaint |= anew || !pictured;
            float seenFrom = Math.max(ground(x, z), 63) + 2, foot = cover > 0.01f ? base : (float) CloudModel.MIDDLE;
            b.putFloat(seenFrom).putFloat(pictured ? 1 : 0).putFloat(seenFrom < foot ? 1 : 0).putFloat(air.dust());
            closeBy = mode != 3 && (some && near(y, low, high) || middle && near(y, CloudModel.MIDDLE, CloudModel.MIDDLE + CloudModel.MIDDLE_THICK));
            on = true;

            try (MemoryStack stack = outer.push()) {
                int rows = MAP / TURNS;
                ByteBuffer push = stack.calloc(16).putLong(0, params).putInt(8, anew ? 0 : turn * rows);
                mapStage.record(cb, slot, 0, stack, new long[]{flat[2], table[2], air.view(0), air.view(1)}, new long[]{mapA[2], mapB[2], mapC[2]}, 0, 0, MAP * LEVELS, anew ? MAP : rows, push);
                barrier(cb, stack);
                turn = (turn + 1) % TURNS;
                rows = COLUMNS / TURNS;
                push = stack.calloc(48).putLong(0, params).putInt(8, anew ? 0 : row * rows);
                for (int i = 0; i < 7; i++) push.putFloat(16 + 4 * i, lies[back][i]);
                lightStage.record(cb, slot, 0, stack, new long[]{mapA[2], mapB[2], table[2], noise[2], light[shown][2], mapC[2], veil.fibres(), veil.cells()}, new long[]{light[back][2]}, 0, 0, COLUMNS * LEVELS, anew ? COLUMNS : rows, push);
                row = whole ? 0 : row + 1;
                if (anew) shown = back;              // read in this frame already
                else swap = whole;
            }
            AccelFrame.stamp(cb, slot, AccelFrame.CLOUD + 1);
            tablesRan = true;
        } catch (Throwable t) {
            failed = true;
            on = false;
            for (int i = 0; i < PARAM_BYTES; i += 4) b.putFloat(begin + i, 0);
            Initializer.LOGGER.error("Halcyon: no clouds from now on", t);
        }
    }

    /** After the haze's tables, before the shading: a part of the picture of the whole sky, and its soft copy. */
    static void pictureOf(VkCommandBuffer cb, int slot, MemoryStack outer) {
        if (!on || failed) return;
        try (MemoryStack stack = outer.push()) {
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "clouds: the whole sky");
            barrier(cb, stack);
            int n = repaint ? PICTURE : PICTURE / 4;
            ByteBuffer push = stack.calloc(32).putLong(0, FarPass.paramsAddress(slot)).putInt(8, round++).putInt(12, repaint ? 1 : 4).putFloat(16, 0.5f * SkyQuality.clouds.steps).putInt(20, bySun ? 1 : 0).putFloat(24, own);
            pictureStage.record(cb, slot, 0, stack, new long[]{mapA[2], mapB[2], table[2], noise[2], light[shown][2], SkyPass.transView(), SkyPass.skyViewView(), FarPass.airView(), FarPass.hazeSunView(),
                    mapC[2], veil.fibres(), veil.cells()}, new long[]{picture[2]}, SkyPass.ubo(slot), 64, n, repaint ? n : n / 2, push);
            barrier(cb, stack);
            softStage.record(cb, slot, 0, stack, new long[]{picture[2]}, new long[]{soft[2]}, 0, 0, SOFT, SOFT, null);
            pictured = true;
            repaint = false;
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no clouds from now on", t);
        }
    }

    /** The march runs, and the far fog is on its rays: air_lay leaves it alone. */
    static boolean carriesFog() { return (on || FarPass.smoky()) && !failed; }

    /** After far land: the march, and its picture over the frame's. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView) {
        boolean smoke = FarPass.smoky();
        if (!on && !smoke || failed || ShadePass.cameraInWater() || LavaPass.inside()) { fresh = true; return; }
        fresh |= smoke != hadSmoke;
        hadSmoke = smoke;
        if (smoke) blownX = blownZ = 0;
        try (MemoryStack stack = outer.push()) {
            SkyQuality.CloudRes res = SkyQuality.cloudRes;
            int w = res.of(g.width), h = res.of(g.height);
            if (rays == null || width != w || height != h) {
                if (rays != null) { Vulkan.waitIdle(); for (long[] t : new long[][]{seen[0], seen[1], far[0], far[1], rays, raysFar}) destroy(t); }
                for (int i = 0; i < 2; i++) {
                    seen[i] = FarPass.table(w, h, 1, VK_FORMAT_R16G16B16A16_SFLOAT);
                    far[i] = FarPass.table(w, h, 1, VK_FORMAT_R16G16_SFLOAT);
                }
                rays = FarPass.table((w + 1) / 2, (h + 1) / 2, 1, VK_FORMAT_R16G16B16A16_SFLOAT);
                raysFar = FarPass.table((w + 1) / 2, (h + 1) / 2, 1, VK_FORMAT_R16G16_SFLOAT);
                width = w;
                height = h;
                fresh = true;
                toGeneral(cb, stack, seen[0], seen[1], far[0], far[1], rays, raysFar);
            }
            SkyQuality.Clouds q = SkyQuality.clouds;
            boolean few = mode != 2 && !q.every;
            int now = ++frame & 1;
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "clouds");
            AccelFrame.stamp(cb, slot, AccelFrame.CLOUD + 2);
            barrier(cb, stack);
            long params = FarPass.paramsAddress(slot);
            ByteBuffer push = stack.calloc(36).putLong(0, params).putInt(8, frame).putInt(12, (few ? 2 : 1) * (UpscalePass.collects() ? 1 : -1)).putFloat(16, finer * q.steps).putInt(20, bySun ? 1 : 0).putFloat(24, own).putInt(28, q.smooth ? 1 : 0).putFloat(32, res.per());
            long[] marched = few ? new long[]{rays[2], raysFar[2]} : new long[]{seen[now][2], far[now][2]};
            int mw = few ? (w + 1) / 2 : w, mh = few ? (h + 1) / 2 : h;
            if (smoke) shaders[8].get().record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], Smoke.map(), Smoke.noise()}, marched, 0, 0, mw, mh, push);
            else marchStage.record(cb, slot, 0, stack, new long[]{mapA[2], mapB[2], table[2], noise[2], light[shown][2], SkyPass.transView(), SkyPass.skyViewView(), FarPass.airView(), g.view[GBuffer.HIT_T], FarPass.hazeSunView(),
                            mapC[2], veil.fibres(), veil.cells(), FogMap.view()},
                    marched, SkyPass.ubo(slot), 64, mw, mh, push);
            barrier(cb, stack);
            if (few) {
                push = stack.calloc(28).putLong(0, params).putInt(8, frame).putInt(12, fresh ? 1 : 0).putFloat(16, blownX).putFloat(20, blownZ).putFloat(24, res.per());
                shaders[4].get().record(cb, slot, 0, stack, new long[]{rays[2], raysFar[2], seen[1 - now][2], far[1 - now][2]}, new long[]{seen[now][2], far[now][2]}, 0, 0, w, h, push);
                barrier(cb, stack);
            }
            fresh = false;
            AccelFrame.stamp(cb, slot, AccelFrame.CLOUD + 3);
            shaders[5].get().record(cb, slot, 0, stack, new long[]{seen[now][2], far[now][2], g.view[GBuffer.HIT_T], FarPass.airView(), SkyPass.skyViewView(), SkyPass.transView()}, new long[]{colourView, g.view[GBuffer.MOTION]}, SkyPass.ubo(slot), 64,
                    g.width, g.height, stack.calloc(64).putLong(0, params).putFloat(8, blownX).putFloat(12, blownZ).putInt(16, UpscalePass.collects() ? 0 : 1).putFloat(20, res.per())
                            .putFloat(32, Lightning.x).putFloat(36, Lightning.y).putFloat(40, Lightning.z).putFloat(44, Lightning.light)
                            .putFloat(48, Lightning.boltFoot).putFloat(52, Lightning.boltTop).putFloat(56, Lightning.seed).putFloat(60, Lightning.bolt));
            barrier(cb, stack);
            AccelFrame.stamp(cb, slot, AccelFrame.CLOUD + 4);
            marchRan = true;
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no clouds from now on", t);
        }
    }
    static void destroy(long[] t) {
        if (t == null) return;
        vkDestroyImageView(Vulkan.getVkDevice(), t[2], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
    }

    static void close() {
        if (veil != null) { veil.close(); veil = null; }
        for (ShaderAhead.Stage s : shaders) s.close();
        VeilNoise.drop();
        for (long[] t : new long[][]{flat, table, noise, mapA, mapB, mapC, picture, soft, seen[0], seen[1], far[0], far[1], rays, raysFar, light[0], light[1]}) destroy(t);
        if (staging != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), staging[0], staging[1]);
        noiseStage = null;
        flat = table = noise = mapA = mapB = mapC = picture = soft = seen[0] = seen[1] = far[0] = far[1] = rays = raysFar = light[0] = light[1] = staging = null;
        lies[0] = lies[1] = null;
        lastSeconds = Double.NaN;
        row = turn = 0;
        on = swap = pictured = false;
    }
}
