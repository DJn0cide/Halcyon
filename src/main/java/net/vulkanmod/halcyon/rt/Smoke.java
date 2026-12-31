package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SFLOAT;

/**
 * Smoke in a world of lava under a roof, the Nether (docs/plans/V2/nether.md): how much there is and of what colour, by the biomes around the camera; how far it has risen; and a map of where open
 * lava lies, 256 x 256 places of 32 blocks fixed to the world, an eighth a frame. The near grid (NearAir) and the clouds' march (CloudPass) draw it.
 */
final class Smoke {
    static final int PARAM_BYTES = 48;
    /** Taken a block at the lava, and e to the minus THINS of it left under the roof (SMOKE_THINS in smoke.glsl): one sees some 50, 140 and 400 blocks far, at the lava, halfway up and at the top. */
    static final double THICKEST = 0.06, THINS = 2.1;
    /** The sea of lava lies so high over the world's floor. */
    private static final int LAVA = 32;
    private static final int SIZE = 256, TURNS = 8, APART = 24;
    private static final double WIDTH = SIZE * 32.0;
    /** Blocks a second; after so many the billows are where they began (8192 / 12, as in smoke.glsl). */
    private static final double RISES = 0.55, AGAIN = WIDTH / 12;
    private static final double SLOW = 3, ASK = 0.3;
    /** What smoke keeps of the light it meets: about half, the least of blue. */
    private static final float[] KEEPS = {0.58f, 0.49f, 0.41f};

    /** How thick, next to the common Nether's, and a colour. */
    record Kind(float amount, float r, float g, float b) {}

    private static final Map<Biome, Kind> known = new IdentityHashMap<>();
    private static final double[] is = {1, 1, 1, 1}, to = {1, 1, 1, 1};
    private static ImageStage stage;
    private static long[] map;
    private static Level of;
    private static boolean on, failed;
    private static int turn;
    private static double risen, asked, last, lastX, lastZ;
    private static long noise;

    private Smoke() {}

    /** There is smoke here, and its numbers and map are written. */
    static boolean on() { return on; }
    static long map() { return map[2]; }
    static long sampler() { return stage.repeating(); }
    static long noise() { return noise; }

    /** How far one sees at a share of the way up, 0 the lava, 1 the roof: until a twentieth is left. */
    static double sees(double up, double amount) { return 3 / (THICKEST * amount * Math.exp(-THINS * up)); }

    /** By a biome's name, and a hint of the fog the game gives it. */
    static Kind kind(String name, int fog) {
        float r = (fog >> 16 & 255) / 255f, g = (fog >> 8 & 255) / 255f, b = (fog & 255) / 255f, most = Math.max(Math.max(r, g), Math.max(b, 0.01f));
        float amount = name.contains("basalt") || name.contains("ash") ? 1.5f : name.contains("soul") ? 0.6f : 1, hint = 0.25f;
        return new Kind(amount, 1 - hint + hint * r / most, 1 - hint + hint * g / most, 1 - hint + hint * b / most);
    }

    /** Writes smoke of farparams.glsl, always; renews a part of the map. land: far land is there. */
    static void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, long params, double x, double y, double z, boolean land, ByteBuffer b) {
        int begin = b.position();
        for (int i = 0; i < PARAM_BYTES; i += 4) b.putFloat(begin + i, 0);
        boolean was = on;
        on = false;
        Level level = Minecraft.getInstance().level;
        float amount = SkyQuality.smoke.amount;
        if (failed || !land || level == null || amount <= 0 || level.dimensionType().hasSkyLight() || !level.dimensionType().hasCeiling() || SkyPass.around(level) != SkyPass.Around.NOTHING) return;
        try {
            double lava = level.getMinBuildHeight() + LAVA, roof = level.getMinBuildHeight() + level.dimensionType().logicalHeight();
            if (roof < lava + 32) return;
            double now = System.nanoTime() * 1e-9, dt = Math.clamp(now - last, 0, 0.25);
            last = now;
            boolean anew = level != of;
            if (anew) { of = level; known.clear(); asked = 0; }
            if (now - asked > ASK) { asked = now; ask(level, x, y, z); }
            double k = anew ? 1 : 1 - Math.exp(-dt / SLOW);
            for (int i = 0; i < 4; i++) is[i] += (to[i] - is[i]) * k;
            if (!Minecraft.getInstance().isPaused()) risen = (risen + RISES * dt) % AGAIN;
            noise = CloudPass.noise(cb, slot, outer);
            boolean whole = !was || anew || Math.max(Math.abs(x - lastX), Math.abs(z - lastZ)) > 300;
            lastX = x;
            lastZ = z;
            if (map == null) {
                stage = new ImageStage("fog_ground.comp", "open lava", 0, 1, false, 16, 1, "LAVA").repeating(0);          // for the sampler alone: it reads no image
                CloudPass.toGeneral(cb, outer, map = FarPass.table(SIZE, SIZE, VK_FORMAT_R16G16B16A16_SFLOAT));
                whole = true;
            }
            b.putFloat((float) lava).putFloat((float) (1 / (roof - lava))).putFloat((float) (THICKEST * amount * is[0])).putFloat(0);
            for (int i = 0; i < 3; i++) b.putFloat((float) (KEEPS[i] * is[i + 1]));
            b.putFloat(0).putFloat(CloudPass.within(x, WIDTH)).putFloat(CloudPass.within(z, WIDTH)).putFloat((float) (1 / WIDTH)).putFloat((float) risen);
            turn = (turn + 1) % TURNS;
            try (MemoryStack stack = outer.push()) {
                int rows = whole ? SIZE : SIZE / TURNS;
                stage.record(cb, slot, 0, stack, new long[0], new long[]{map[2]}, 0, 0, SIZE, rows, stack.calloc(16).putLong(0, params).putInt(8, whole ? 0 : turn * rows));
                CloudPass.barrier(cb, stack);
            }
            on = true;
        } catch (Throwable t) {
            failed = true;
            for (int i = 0; i < PARAM_BYTES; i += 4) b.putFloat(begin + i, 0);
            net.vulkanmod.Initializer.LOGGER.error("Halcyon: no smoke from now on", t);
        }
    }

    private static void ask(Level level, double x, double y, double z) {
        double[] sum = new double[4];
        for (int i = 0; i < 27; i++) {
            int bx = (int) Math.floor(x) + (i % 3 - 1) * APART, by = (int) Math.floor(y) + (i / 3 % 3 - 1) * APART, bz = (int) Math.floor(z) + (i / 9 - 1) * APART;
            Holder<Biome> biome = level.getNoiseBiome(bx >> 2, by >> 2, bz >> 2);
            Kind k = known.computeIfAbsent(biome.value(), v -> kind(biome.unwrapKey().map(key -> key.location().getPath()).orElse(""), v.getFogColor()));
            sum[0] += k.amount; sum[1] += k.r; sum[2] += k.g; sum[3] += k.b;
        }
        for (int i = 0; i < 4; i++) to[i] = sum[i] / 27;
    }

    static void close() {
        if (map != null) { stage.close(); CloudPass.destroy(map); }
        map = null;
        stage = null;
        on = false;
    }
}
