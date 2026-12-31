package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.api.WeatherSource;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;

import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SFLOAT;
import static org.lwjgl.vulkan.VK10.vkDestroyImageView;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * The falling rain and snow (precip.comp, docs/plans/V2/rain.md): how hard from the weather at the camera (the same the sky is made of), where from a table of the columns around (height of
 * the roof, what the biome lets fall, the lamps). Drawn by the display pass itself while something falls, instead of the game's picture of rain. Also lightning on the land (flash.comp)
 * and how wet the ground is (soak.glsl).
 */
public final class RainPass {
    private static final int ACROSS = 64;
    private static final int HEADER = 192;                    // bytes before the columns (precip.comp)
    private static final double TIME_WRAP = 3600, WRAP = 2048;          // WRAP: precip.comp's

    private static final ShaderAhead.Stage
            flash = new ShaderAhead.Stage("lightning", () -> new ImageStage("flash.comp", "lightning", 3, 1, false, 48, 1)),
            plain = new ShaderAhead.Stage("rain and snow", () -> new ImageStage("precip.comp", "rain and snow", 9, 1, true, 16, 1).linear(0, 5, 6, 7, 8)),
            grid = new ShaderAhead.Stage("rain and snow in fog light", () -> new ImageStage("precip.comp", "rain and snow in fog light", 9, 1, true, 16, 1, "GRID").linear(0, 5, 6, 7, 8)),
            mistPlain = new ShaderAhead.Stage("splash mist", () -> new ImageStage("precip.comp", "splash mist", 9, 1, true, 16, 1, "SPLASH").linear(0, 5, 6, 7)),
            mistGrid = new ShaderAhead.Stage("splash mist in fog light", () -> new ImageStage("precip.comp", "splash mist in fog light", 9, 1, true, 16, 1, "SPLASH", "GRID").linear(0, 5, 6, 7));
    /** Rain may begin any time. */
    static void ahead() {
        if (failed) return;
        flash.ahead();
        (SkyQuality.fog.near ? grid : plain).ahead();
        if (SkyQuality.precipitation.splash) (SkyQuality.fog.near ? mistGrid : mistPlain).ahead();
    }
    private static long[] mist;          // the splash mist at half the picture's size: {image, allocation, view}
    private static int mistWide, mistHigh;
    private static boolean splashing;
    private static boolean failed;
    private static long[][] buffers;
    private static final int[] columns = new int[ACROSS * ACROSS];
    private static final float[] air = new float[WeatherSource.VALUES];
    private static int originX = Integer.MIN_VALUE, originZ, row;
    private static ClientLevel of;
    private static float rain, storm, windX, windZ, leanFrom, frost;
    /** Of FarParams: rainAir, rainFall, strike (farparams.glsl). */
    static final int AIR_BYTES = 48;
    private static long lastNanos, drawnAt, ready;

    /** How much mist an intensity of rain or snow (0 to 1) makes: hardly any from a drizzle, twice a heavy rain's from a downpour. mistOf of rainair.glsl too. */
    static float mistOf(float rain) {
        float s = Math.max(rain - 0.05f, 0) / 0.65f;
        return s * s;
    }

    /** The rain as its mist counts it: a thunderstorm's is up to three times as much, so a heavy one's mist some nine times as thick. cloud_map.comp writes the same for the curtains. */
    static float misty(float rain, float storm) { return Math.min(rain * (1 + 2 * storm), Math.max(rain, 2.1f)); }

    /** The ground's wetness dt seconds on: soaked through in a minute of heavy rain (longer in a light one), dry again in five. */
    static float soaking(float wet, float wanted, float rain, float dt) {
        return wanted > wet ? Math.min(wanted, wet + dt * Math.clamp(rain * 1.5f, 0.2f, 1) / 60) : Math.max(wanted, wet - dt / 300);
    }

    /** How thick the splash mist is: with the square of how hard it rains, so a drizzle barely steams, and more under a thunderstorm. */
    static float splashStrength(float hard, float storm) { return hard * hard * (1 + 0.6f * storm); }

    /** The share of what falls that is snow, by the temperature in degrees: all below -1, none above 2. */
    static float snowShare(float degrees) {
        float s = Math.clamp((2 - degrees) / 3, 0, 1);
        return s * s * (3 - 2 * s);
    }

    /** 1 with the eye at or near the open land, 0 from 24 blocks below it: rooms have the rain's mist, caves have not. */
    static float shallow(double below) {
        float s = (float) Math.clamp((below - 8) / 16, 0, 1);
        return 1 - s * s * (3 - 2 * s);
    }

    /** Rain in the air for FarParams, as of the last frame recorded. */
    static void air(ByteBuffer b, double x, double y, double z) {
        float hard = SkyQuality.fog.near && lastHard > 0 ? mistOf(misty(rain, storm)) : 0;          // with fog off there is none close by
        float[] lean = new float[2];
        lean(lean, windX, windZ, 6, 1);          // without the gusts: the swathes must not jump
        int ix = (int) Math.floor(x) - originX, iz = (int) Math.floor(z) - originZ;
        boolean known = originX != Integer.MIN_VALUE && ix >= 0 && iz >= 0 && ix < ACROSS && iz < ACROSS;
        double open = known ? (columns[iz * ACROSS + ix] & 65535) - 32768 : y;
        b.putFloat(hard).putFloat(frost).putFloat(lean[0]).putFloat(lean[1]);
        // the mist's sheets travel with the wind, as the gusts in the plants do
        b.putFloat(SwayClock.wrap(x - SwayClock.now[0])).putFloat((float) (System.nanoTime() * 1e-9 * 9 % 1024)).putFloat(SwayClock.wrap(z - SwayClock.now[1]))
                .putFloat(shallow(open - y));
        b.putFloat(Lightning.x).putFloat(Lightning.y).putFloat(Lightning.z).putFloat(Lightning.light);
    }

    /** How far a drop is carried for each block it falls: the wind over its fall speed, as a vector no longer than most. */
    static void lean(float[] out, double windX, double windZ, double fall, double most) {
        double x = windX / fall, z = windZ / fall, long_ = Math.hypot(x, z), k = long_ > most ? most / long_ : 1;
        out[0] = (float) (x * k);
        out[1] = (float) (z * k);
    }

    /** The table of open sky (soak.glsl): SOAK x SOAK columns around the eye, built anew a few rows a frame when the eye has gone far. */
    private static final int SOAK = 256;
    private static long[][] soakBuffers;
    private static int[] heights = new int[SOAK * SOAK], building = new int[SOAK * SOAK];
    private static int heightX, heightZ, buildingX, buildingZ, buildRow = -1, freshRow;
    private static ClientLevel soakOf;
    private static float wet, wanted;
    private static long askedAt, soakNanos;

    private RainPass() {}

    /** The rays draw the world, so the rain too, if there is any: the game need not. */
    public static boolean draws() { return !failed && System.nanoTime() - drawnAt < 500_000_000L; }

    /** Is something falling around the camera? The fog's rays then look for lamps, so that the drops by one shine (NearAir). */
    static boolean falls() { return lastHard > 0 && draws(); }
    private static float lastHard;
    /** How hard rain, not snow, falls at the eye, 0 to 1: drops ring in puddles and on water. */
    static float ringing() { return failed ? 0 : rain; }

    private static int column(ClientLevel level, int x, int z, BlockPos.MutableBlockPos pos) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        pos.set(x, top, z);
        Biome.Precipitation p = level.getBiome(pos).value().getPrecipitationAt(pos);
        int kind = p == Biome.Precipitation.NONE ? 0 : p == Biome.Precipitation.SNOW || HazeAir.fixedFrost() ? 2 : 1;
        int lamps = level.getBrightness(LightLayer.BLOCK, pos.setY(top + 1));
        // where the rain hits within the highest block: a slab, a path, water lie below the heightmap (sixteenths, for the splash mist)
        BlockState block = level.getBlockState(pos.setY(top - 1));
        VoxelShape shape = block.getShape(level, pos);
        double high = Math.max(shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y), block.getFluidState().getOwnHeight());
        int under = (int) Math.clamp(Math.round((1 - high) * 16), 0, 15);
        return Math.clamp(top + 32768, 0, 65535) | kind << 16 | lamps << 18 | under << 22;
    }

    /** All of the table anew when the eye has gone far from its middle, else a few rows a frame. */
    private static void look(ClientLevel level, int eyeX, int eyeZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean all = level != of || Math.abs(eyeX - originX - ACROSS / 2) > 12 || Math.abs(eyeZ - originZ - ACROSS / 2) > 12;
        if (all) { of = level; originX = eyeX - ACROSS / 2; originZ = eyeZ - ACROSS / 2; }
        for (int i = 0, n = all ? ACROSS : 4; i < n; i++) {
            int z = all ? i : row++ % ACROSS;
            for (int x = 0; x < ACROSS; x++) columns[z * ACROSS + x] = column(level, originX + x, originZ + z, pos);
        }
    }

    private static void rows(ClientLevel level, int[] into, int fromX, int fromZ, int row, int count) {
        for (int z = row; z < row + count; z++)
            for (int x = 0; x < SOAK; x++) into[z * SOAK + x] = level.getHeight(Heightmap.Types.MOTION_BLOCKING, fromX + x, fromZ + z);
    }

    /** For primary.comp, at byte 400 of the frame block: how wet the ground is, and from which height up the sky is open around. All zero: dry. */
    static void soak(ByteBuffer frame, int slot, double x, double y, double z, boolean under) {
        frame.putFloat(412, 0);
        ClientLevel level = Minecraft.getInstance().level;
        if (failed || level == null || under || !SkyQuality.wetGround) return;
        long now = System.nanoTime();
        double dt = soakNanos == 0 ? 10 : Math.min(10, (now - soakNanos) * 1e-9);
        soakNanos = now;
        if (level != soakOf || now - askedAt > 2_000_000_000L) {
            wanted = HazeAir.soaked(level, x, z, air);
            askedAt = now;
        }
        if (level != soakOf || dt >= 2 || HazeAir.fixed() != null) wet = wanted;          // a world just entered, back from elsewhere, or a test's weather
        wet = soaking(wet, wanted, rain, (float) dt);
        boolean anew = level != soakOf;
        soakOf = level;
        if (wet < 0.02f) { buildRow = -1; if (anew) heightX = Integer.MIN_VALUE; return; }
        int middleX = (int) Math.floor(x) - SOAK / 2, middleZ = (int) Math.floor(z) - SOAK / 2;
        if (anew || heightX == Integer.MIN_VALUE || Math.abs(middleX - heightX) > SOAK / 2 || Math.abs(middleZ - heightZ) > SOAK / 2) {          // nothing of it is of use: all at once
            heightX = middleX;
            heightZ = middleZ;
            rows(level, heights, heightX, heightZ, 0, SOAK);
            buildRow = -1;
        } else if (buildRow < 0 && (Math.abs(middleX - heightX) > 32 || Math.abs(middleZ - heightZ) > 32)) {
            buildingX = middleX;
            buildingZ = middleZ;
            buildRow = 0;
        }
        if (buildRow >= 0) {
            rows(level, building, buildingX, buildingZ, buildRow, 16);
            buildRow += 16;
            if (buildRow >= SOAK) {
                int[] t = heights;
                heights = building;
                building = t;
                heightX = buildingX;
                heightZ = buildingZ;
                buildRow = -1;
            }
        }
        rows(level, heights, heightX, heightZ, freshRow++ % SOAK, 1);          // blocks placed and broken
        if (soakBuffers == null) soakBuffers = buffers(SOAK * SOAK * 4L);
        long[] b = soakBuffers[slot];
        MemoryUtil.memIntBuffer(b[2], SOAK * SOAK).put(heights);
        frame.putFloat(400, (float) (x - heightX)).putFloat(404, (float) y).putFloat(408, (float) (z - heightZ)).putFloat(412, wet);
        frame.putLong(416, AccelUtil.bufferAddress(Vulkan.getVkDevice(), b[0])).putFloat(424, rain).putFloat(428, (float) (now * 1e-9 % TIME_WRAP));
    }

    private static long[][] buffers(long bytes) {
        long[][] made = new long[Math.max(1, Renderer.getFramesNum())][];
        for (int i = 0; i < made.length; i++)
            made[i] = AccelUtil.createBuffer(Vulkan.getAllocator(), bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
        return made;
    }

    /**
     * After the clouds and the near air: what the falling layers need of this frame, for {@link #display}, and a flash of lightning over the picture.
     * eye: view bobbing; x, y, z: the camera with it, in the world; under: in water or in a world without sky.
     */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, long params, org.joml.Matrix4f invViewProj, org.joml.Vector3f eye,
            double x, double y, double z, boolean under) {
        ready = 0;
        ClientLevel level = Minecraft.getInstance().level;
        if (failed || level == null) return;
        long now = System.nanoTime();
        drawnAt = now;
        boolean lit = Lightning.light > 0, above = y > CloudPass.rainTop();          // the bolt is cloud_lay's
        lastHard = 0;
        if (under || above && !lit) return;
        double dt = lastNanos == 0 ? 1 : Math.min(1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        if (!HazeAir.here(level, x, z, air)) return;
        float k = (float) Math.min(1, dt * 0.5);
        if (dt >= 1) { rain = air[WeatherSource.RAIN]; storm = air[WeatherSource.STORM]; windX = air[WeatherSource.WIND_X]; windZ = air[WeatherSource.WIND_Z]; leanFrom = (float) y; }
        rain += (air[WeatherSource.RAIN] - rain) * k;
        storm += (air[WeatherSource.STORM] - storm) * k;
        windX += (air[WeatherSource.WIND_X] - windX) * k;
        windZ += (air[WeatherSource.WIND_Z] - windZ) * k;
        // the height the wind's lean is counted from follows the eye slowly: a jump must not shift the rain aside
        leanFrom = Math.abs((float) y - leanFrom) > 32 ? (float) y : leanFrom + ((float) y - leanFrom) * (float) Math.min(1, dt * 0.2);
        float hard = above ? 0 : Math.clamp((rain - 0.05f) / 0.6f, 0, 1);          // above the clouds nothing falls, but the land below still flashes
        frost = snowShare(air[WeatherSource.TEMPERATURE]);
        if (hard <= 0 && !lit) return;
        try (MemoryStack stack = outer.push()) {
            int eyeX = (int) Math.floor(x), eyeZ = (int) Math.floor(z);
            look(level, eyeX, eyeZ);
            if (buffers == null) buffers = buffers(HEADER + ACROSS * ACROSS * 4L);
            long[] b = buffers[slot];
            MemoryUtil.memIntBuffer(b[2] + HEADER, ACROSS * ACROSS).put(columns);
            long address = AccelUtil.bufferAddress(Vulkan.getVkDevice(), b[0]);
            if (hard > 0) {
                int any = 0;
                float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
                for (int c : columns) {
                    if ((c >> 16 & 3) == 0) continue;
                    any |= c >> 16 & 3;          // 1 rain, 2 snow
                    float hit = (c & 65535) - 32768 - (c >> 22 & 15) / 16f;
                    lowest = Math.min(lowest, hit);
                    highest = Math.max(highest, hit);
                }
                ByteBuffer h = MemoryUtil.memByteBuffer(b[2], HEADER);
                invViewProj.get(0, h);
                int squareX = Math.floorDiv(eyeX, 64) * 64, squareZ = Math.floorDiv(eyeZ, 64) * 64;
                h.putFloat(64, eye.x).putFloat(68, eye.y).putFloat(72, eye.z);          // the radians a pixel at 76: display's
                h.putFloat(80, (float) (x - squareX)).putFloat(84, (float) y).putFloat(88, (float) (z - squareZ)).putFloat(92, (float) (now * 1e-9 % WRAP));
                h.putInt(96, squareX).putInt(100, squareZ).putInt(104, originX - squareX).putInt(108, originZ - squareZ);
                h.putFloat(112, hard).putFloat(116, 1 - 0.85f * hard).putFloat(120, leanFrom).putFloat(124, SkyQuality.precipitation.layers);
                // the steady wind: the gusts are each place's own (precip.comp)
                float[] sway = SwayClock.now, lean = new float[2];
                lean(lean, windX, windZ, 6, 1);          // a drop falls some 9 blocks a second; leaning as if 6, the wind reads at a glance
                h.putFloat(128, lean[0]).putFloat(132, lean[1]);
                lean(lean, windX, windZ, 1.25, 2);
                h.putFloat(136, lean[0]).putFloat(140, lean[1]);
                h.putInt(144, any).putInt(148, Math.floorMod(squareX, 1024)).putInt(152, Math.floorMod(squareZ, 1024)).putInt(156, 0);
                h.putFloat(160, sway[0]).putFloat(164, sway[1]).putFloat(168, sway[3]).putFloat(172, 0);
                splashing = SkyQuality.precipitation.splash && any != 0;
                h.putFloat(176, lowest).putFloat(180, highest).putFloat(184, (float) Math.hypot(windX, windZ)).putFloat(188, splashing ? splashStrength(hard, storm) : 0);
                ready = address;
                lastHard = hard;
            }
            if (!lit) return;
            ByteBuffer push = stack.calloc(48).putLong(0, params).putLong(8, address + HEADER);
            push.putFloat(16, (float) (x - originX)).putFloat(20, (float) y).putFloat(24, (float) (z - originZ));
            push.putFloat(32, Lightning.x).putFloat(36, Lightning.y).putFloat(40, Lightning.z).putFloat(44, Lightning.light);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "lightning");
            CloudPass.barrier(cb, stack);
            flash.get().record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.ALBEDO], g.view[GBuffer.NORMAL]}, new long[]{colourView}, 0, 0, g.width, g.height, push);
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        ready = 0;
        Initializer.LOGGER.error("Halcyon: the rays draw no rain from now on", t);
    }

    /**
     * The display pass while something falls (precip.comp): the upscaled picture, the layers over it, exposure and tone curve. False when nothing falls:
     * then the plain tone map is the pass. radians: how wide a pixel of the picture is.
     */
    static boolean display(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long source, long exposure, long picture, int width, int height, float radians, int curve) {
        long data = ready;
        ready = 0;
        if (data == 0 || failed) return false;
        try (MemoryStack stack = outer.push()) {
            long rays = NearAir.raysView();
            ImageStage stage = (rays != 0 ? grid : plain).get();
            MemoryUtil.memPutFloat(buffers[slot][2] + 76, radians);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "rain and snow");
            ByteBuffer push = stack.calloc(16).putLong(0, data).putInt(8, curve).putInt(12, NearAir.hasClouds() ? 1 : 0);
            int wide = (width + 1) / 2, high = (height + 1) / 2;
            if (mist == null || wide != mistWide || high != mistHigh) {
                closeMist();
                mist = FarPass.table(wide, high, VK_FORMAT_R16G16B16A16_SFLOAT);
                mistWide = wide;
                mistHigh = high;
                CloudPass.toGeneral(cb, stack, mist);
            }
            long[] in = {source, exposure, g.view[GBuffer.HIT_T], g.view[GBuffer.BEHIND_T], g.view[GBuffer.IDS], SkyPass.skyViewView(), SkyPass.transView(), rays != 0 ? rays : exposure, exposure};
            if (splashing) {          // the mist first, a quarter of the pixels
                ImageStage march = (rays != 0 ? mistGrid : mistPlain).get();
                march.record(cb, slot, 0, stack, in, new long[]{mist[2]}, SkyPass.ubo(slot), 64, wide, high, push);
                CloudPass.barrier(cb, stack);
            }
            in[8] = mist[2];
            stage.record(cb, slot, 0, stack, in, new long[]{picture}, SkyPass.ubo(slot), 64, width, height, push);
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    private static void closeMist() {
        if (mist == null) return;
        Vulkan.waitIdle();
        vkDestroyImageView(Vulkan.getVkDevice(), mist[2], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), mist[0], mist[1]);
        mist = null;
    }

    static void close() {
        closeMist();
        if (soakBuffers != null) {
            for (long[] b : soakBuffers) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), b[0], b[1]);
            soakBuffers = null;
        }
        soakOf = null;
        for (ShaderAhead.Stage made : new ShaderAhead.Stage[]{flash, plain, grid, mistPlain, mistGrid}) made.close();
        if (buffers != null) for (long[] b : buffers) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), b[0], b[1]);
        buffers = null;
        ready = 0;
        of = null;
        originX = Integer.MIN_VALUE;
    }
}
