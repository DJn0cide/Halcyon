package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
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
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * Rain and snow near the camera (rain.comp, docs/plans/V2/rain.md): how hard from the weather at the camera (the same the sky is made of), where from a table of the columns around (height of
 * the roof, what the biome lets fall, the lamps). Instead of the game's picture of rain while the rays draw the world.
 */
public final class RainPass {
    private static final int ACROSS = 64;
    private static final double TIME_WRAP = 3600;

    private static ImageStage stage;
    private static boolean failed;
    private static long[][] buffers;
    private static final int[] columns = new int[ACROSS * ACROSS];
    private static final float[] air = new float[WeatherSource.VALUES];
    private static int originX = Integer.MIN_VALUE, originZ, row;
    private static ClientLevel of;
    private static float rain, windX, windZ;
    private static long lastNanos, drawnAt;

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
    public static boolean draws() { return stage != null && !failed && System.nanoTime() - drawnAt < 500_000_000L; }

    private static int column(ClientLevel level, int x, int z, BlockPos.MutableBlockPos pos) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        pos.set(x, top, z);
        Biome.Precipitation p = level.getBiome(pos).value().getPrecipitationAt(pos);
        int kind = p == Biome.Precipitation.NONE ? 0 : p == Biome.Precipitation.SNOW || HazeAir.fixedFrost() ? 2 : 1;
        pos.setY(top + 1);
        return Math.clamp(top + 32768, 0, 65535) | kind << 16 | level.getBrightness(LightLayer.BLOCK, pos) << 18;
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
        if (level != soakOf || dt >= 2) wet = wanted;          // a world just entered, or back from elsewhere
        wet += (wanted - wet) * (float) Math.min(1, dt * 0.3);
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

    /** After the clouds and the near air, over the picture. eye: the camera plus view bobbing, in the world; under: in water or in a world without sky. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, long params, double x, double y, double z, boolean under) {
        ClientLevel level = Minecraft.getInstance().level;
        if (failed || level == null) return;
        long now = System.nanoTime();
        drawnAt = now;
        boolean flash = Lightning.light > 0 || Lightning.bolt > 0;
        if (under || y > CloudPass.rainTop()) return;
        double dt = lastNanos == 0 ? 1 : Math.min(1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        if (!HazeAir.here(level, x, z, air)) return;
        float k = (float) Math.min(1, dt * 0.5);
        if (dt >= 1) { rain = air[WeatherSource.RAIN]; windX = air[WeatherSource.WIND_X]; windZ = air[WeatherSource.WIND_Z]; }
        rain += (air[WeatherSource.RAIN] - rain) * k;
        windX += (air[WeatherSource.WIND_X] - windX) * k;
        windZ += (air[WeatherSource.WIND_Z] - windZ) * k;
        float hard = Math.clamp((rain - 0.05f) / 0.6f, 0, 1);
        if (hard <= 0 && !flash) return;
        try (MemoryStack stack = outer.push()) {
            if (stage == null) init();
            int eyeX = (int) Math.floor(x), eyeZ = (int) Math.floor(z);
            look(level, eyeX, eyeZ);
            long[] b = buffers[slot];
            MemoryUtil.memIntBuffer(b[2], ACROSS * ACROSS).put(columns);
            ByteBuffer push = stack.calloc(96).putLong(0, params).putLong(8, AccelUtil.bufferAddress(Vulkan.getVkDevice(), b[0]));
            double seconds = now * 1e-9 % TIME_WRAP;
            push.putFloat(16, (float) (x - eyeX)).putFloat(20, (float) y).putFloat(24, (float) (z - eyeZ)).putFloat(28, (float) seconds);
            push.putInt(32, eyeX).putInt(36, eyeZ).putInt(40, originX).putInt(44, originZ);
            // a drop falls 13 blocks a second: so far the wind carries it each block
            push.putFloat(48, hard).putFloat(52, Math.clamp(windX / 13, -0.4f, 0.4f)).putFloat(56, Math.clamp(windZ / 13, -0.4f, 0.4f));
            boolean flakes = false;          // flakes sway, so the shader has to look farther aside for them
            for (int c : columns) flakes |= (c >> 16 & 3) == 2;
            push.putFloat(60, flakes ? 1 : 0);
            push.putFloat(64, Lightning.x).putFloat(68, Lightning.y).putFloat(72, Lightning.z).putFloat(76, Lightning.light);
            push.putFloat(80, Lightning.boltFoot).putFloat(84, Lightning.boltTop).putFloat(88, Lightning.seed).putFloat(92, Lightning.bolt);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "rain");
            CloudPass.barrier(cb, stack);
            stage.record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], CloudPass.soft(), SkyPass.skyViewView(), SkyPass.transView(), g.view[GBuffer.ALBEDO], g.view[GBuffer.NORMAL]}, new long[]{colourView}, SkyPass.ubo(slot), 64,
                    g.width, g.height, push);
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: the rays draw no rain from now on", t);
        }
    }

    private static void init() {
        stage = new ImageStage("rain.comp", "rain", 6, 1, true, 96, 1).linear(1, 2, 3);
        buffers = buffers(ACROSS * ACROSS * 4L);
    }

    static void close() {
        if (soakBuffers != null) {
            for (long[] b : soakBuffers) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), b[0], b[1]);
            soakBuffers = null;
        }
        soakOf = null;
        if (stage == null) return;
        stage.close();
        for (long[] b : buffers) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), b[0], b[1]);
        stage = null;
        buffers = null;
        of = null;
        originX = Integer.MIN_VALUE;
    }
}
