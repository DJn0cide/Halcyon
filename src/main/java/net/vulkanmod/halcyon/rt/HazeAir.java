package net.vulkanmod.halcyon.rt;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.api.WeatherSource;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.lwjgl.vulkan.VK12.*;

/** The haze by the weather on the card: {@link WeatherGrid}'s two marks as two images, three squares side by side in each; the haze in the first 64 rows,
 * the clouds' numbers (CloudModel) in the next five times 64, what is in the water in the next, the wind on the ground in the last. Whoever knows the weather: entry point "halcyon:weather". */
final class HazeAir {
    private static final int W = WeatherGrid.GRIDS * WeatherGrid.ACROSS, H = WeatherGrid.ACROSS, GROUPS = 1 + CloudModel.VALUES / 4 + 2, ROWS = H * GROUPS, BYTES = W * ROWS * 8;
    static final int PARAM_BYTES = 112;

    private static List<WeatherSource> sources;
    /** Bench scenes and -Dhalcyon.weather: the same air everywhere, "damp=0.95,wind=3"; empty: as the world says. */
    private static volatile String fixedText = System.getProperty("halcyon.weather", "");
    private static float[] fixed = parse(fixedText);
    static void fix(String text) { fixedText = text; fixed = parse(text); }
    static String fixed() { return fixedText; }
    /** How wet the ground is to become at a place, 0 to 1: from what fell there in the last five minutes (docs/plans/V2/rain.md). out: room for a point's values. */
    static float soaked(Level level, double x, double z, float[] out) {
        float[] same = fixed;
        WeatherSource s = same != null || level == null ? null : source();
        WeatherGrid.Ask ask = ask(s, same, same != null && level != null ? source() : null);
        if (ask == null) return 0;
        double now = s == null ? 0 : s.seconds();
        float sum = 0;
        for (int k = 0; k <= 10; k++) {
            ask.fill(now - 30 * k, x, z, 1, 1, out);
            if (out[WeatherSource.TEMPERATURE] > 0.5f) sum += Math.clamp(out[WeatherSource.RAIN] * 2.5f, 0, 1) * (1 - k / 11f) / 6;          // snow leaves no puddles; the weights sum to 6
        }
        return Math.min(1, sum);
    }
    /** Bench scenes: weather fixed below freezing snows, whatever the biome says. */
    static boolean fixedFrost() { float[] v = fixed; return v != null && v.length > WeatherSource.TEMPERATURE && v[WeatherSource.TEMPERATURE] < 0; }

    private final long[][] images = {FarPass.table(W, ROWS, VK_FORMAT_R16G16B16A16_SFLOAT), FarPass.table(W, ROWS, VK_FORMAT_R16G16B16A16_SFLOAT)};
    private final long[] staging, stagingAlloc, stagingPtr;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Halcyon weather"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY + 1); return t; });
    private WeatherGrid grid = new WeatherGrid(worker);
    private Level gridOf;
    private float[] gridFixed;
    private boolean fresh = true;

    HazeAir() {
        int n = Math.max(1, Renderer.getFramesNum());
        staging = new long[n]; stagingAlloc = new long[n]; stagingPtr = new long[n];
        for (int i = 0; i < n; i++) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), BYTES, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, true);
            staging[i] = b[0]; stagingAlloc[i] = b[1]; stagingPtr[i] = b[2];
        }
    }

    private static final float[] OFF = {};
    /** "off": the plain air everywhere. Else temp degC, damp 0 to 1 (relative humidity), and by their names wind, plants, water, lid (km), ground, low (humidity at the clouds' height), rising, inst, storm, rain, high (wind up there).
     * sx, sz, spot: only within spot blocks of that place, and fair weather around; flash: a flash of lightning that stays there. */
    static float[] parse(String text) {
        if (text == null || text.isBlank()) return null;
        if (text.equals("off")) return OFF;
        double t = 15, damp = 0.6;
        float[] v = new float[WeatherSource.VALUES + 4];
        v[WeatherSource.GROUND] = v[WeatherSource.LOWLAND] = (float) PlanetModel.SURFACE_Y;
        v[WeatherSource.ALGAE] = Float.NaN;               // not said: as the world has it
        for (String part : text.split("[,;]")) {
            String[] kv = part.split("[=:]");
            float f = Float.parseFloat(kv[1].trim());
            switch (kv[0].trim()) {
                case "temp" -> t = f;
                case "damp" -> damp = f;
                case "wind" -> v[WeatherSource.WIND_X] = f;
                case "high" -> v[WeatherSource.WIND_HIGH_X] = v[WeatherSource.CARRY_HIGH_X] = f;
                case "highz" -> v[WeatherSource.WIND_HIGH_Z] = v[WeatherSource.CARRY_HIGH_Z] = f;
                case "mid" -> v[WeatherSource.HUMIDITY_MID] = f;
                case "top" -> v[WeatherSource.HUMIDITY_HIGH] = f;
                case "low" -> v[WeatherSource.HUMIDITY_LOW] = f;
                case "rising" -> v[WeatherSource.RISING] = f;
                case "inst" -> v[WeatherSource.INSTABILITY] = f;
                case "storm" -> v[WeatherSource.STORM] = f;
                case "rain" -> v[WeatherSource.RAIN] = f;
                case "sx" -> v[WeatherSource.VALUES] = f;
                case "sz" -> v[WeatherSource.VALUES + 1] = f;
                case "spot" -> v[WeatherSource.VALUES + 2] = f;
                case "flash" -> v[WeatherSource.VALUES + 3] = f;
                case "plants" -> v[WeatherSource.PLANTS] = f;
                case "chill" -> v[WeatherSource.CHILL] = f;
                case "breath" -> v[WeatherSource.BREATH] = f;
                case "dirt" -> v[WeatherSource.DIRT] = f;
                case "algae" -> v[WeatherSource.ALGAE] = f;
                case "peat" -> v[WeatherSource.PEAT] = f;
                case "lake" -> v[WeatherSource.WATER_TEMPERATURE] = f;
                case "water" -> v[WeatherSource.WATER] = f;
                case "ground" -> v[WeatherSource.GROUND] = v[WeatherSource.LOWLAND] = f;
                case "lid" -> { v[WeatherSource.LID_HEIGHT] = f * 1000; v[WeatherSource.LID_STRENGTH] = 1; }
                default -> throw new IllegalArgumentException("halcyon.weather: " + part);
            }
        }
        double g = Math.log(Math.clamp(damp, 0.01, 1)) + 17.62 * t / (243.12 + t);
        v[WeatherSource.TEMPERATURE] = (float) t;
        v[WeatherSource.DEW_POINT] = (float) (243.12 * g / (17.62 - g));
        return v;
    }

    private static WeatherSource source() {
        if (sources == null) {
            sources = new java.util.ArrayList<>();
            for (var c : FabricLoader.getInstance().getEntrypointContainers("halcyon:weather", WeatherSource.class)) {
                try { sources.add(c.getEntrypoint()); }
                catch (Throwable t) { Initializer.LOGGER.error("Halcyon: the weather of {} cannot be used", c.getProvider().getMetadata().getId(), t); }
            }
        }
        for (WeatherSource s : sources) if (s.ready()) return s;
        return null;
    }

    /** The air at one place now, VALUES numbers; false where nobody knows it. Render thread. */
    static boolean here(Level level, double x, double z, float[] out) {
        float[] same = fixed;
        WeatherSource s = same != null || level == null ? null : source();
        WeatherGrid.Ask ask = ask(s, same, same != null && level != null ? source() : null);
        if (ask == null) return false;
        ask.fill(s == null ? 0 : s.seconds(), x, z, 1, 1, out);
        return true;
    }

    /** The same at another time of the world's clock. Render thread. */
    static boolean at(Level level, double seconds, double x, double z, float[] out) {
        float[] same = fixed;
        WeatherSource s = same != null || level == null ? null : source();
        WeatherGrid.Ask ask = ask(s, same, same != null && level != null ? source() : null);
        if (ask == null) return false;
        ask.fill(seconds, x, z, 1, 1, out);
        return true;
    }

    /** The weather's clock, in seconds; without one the world's. Render thread. */
    static double clock(Level level) {
        WeatherSource s = fixed != null ? null : source();
        return s != null ? s.seconds() : level.getGameTime() / 20.0;
    }

    /** Bench scenes: the wind along x and z that holds everywhere, from how many directions it blows (as Geoforge's Sea), and the place it is kept to (x, z, blocks; 0: none); null: the world's. */
    static double[] fixedWind() {
        float[] v = fixed;
        return v == null || v.length == 0 ? null : new double[] {v[WeatherSource.WIND_X], v[WeatherSource.WIND_Z], Math.min(1, 0.2 + 0.6 * v[WeatherSource.STORM] + 0.2 * v[WeatherSource.INSTABILITY]), v[WeatherSource.VALUES], v[WeatherSource.VALUES + 1], v[WeatherSource.VALUES + 2]};
    }

    /** Bench scenes: "flash:1,sx:..,sz:.." holds one flash of that strength there; else null. */
    static float[] fixedFlash() {
        float[] v = fixed;
        return v == null || v.length == 0 || v[WeatherSource.VALUES + 3] <= 0 ? null : new float[] {v[WeatherSource.VALUES + 3], v[WeatherSource.VALUES], v[WeatherSource.VALUES + 1]};
    }

    /** Below which height caves hold lava there; NaN: nobody knows. Render thread. */
    static double lava(Level level, double x, double z) {
        WeatherSource s = level == null ? null : source();
        return s == null ? Double.NaN : s.lava(x, z);
    }

    static WeatherGrid.Ask ask(WeatherSource s, float[] same) { return ask(s, same, null); }

    /** world: knows what is in the water where fixed weather does not say it. */
    private static WeatherGrid.Ask ask(WeatherSource s, float[] same, WeatherSource world) {
        if (same == OFF) return null;
        if (same != null) return (seconds, x0, z0, step, across, out) -> {
            boolean unsaid = Float.isNaN(same[WeatherSource.ALGAE]);
            if (unsaid && world != null) world.fill(world.seconds(), x0, z0, step, across, out);
            for (int i = 0; i < across * across; i++) {
                int o = i * WeatherSource.VALUES;
                float dirt = out[o + WeatherSource.DIRT], algae = out[o + WeatherSource.ALGAE], peat = out[o + WeatherSource.PEAT];
                System.arraycopy(same, 0, out, o, WeatherSource.VALUES);
                if (unsaid) {
                    out[o + WeatherSource.DIRT] = world == null ? 0 : dirt;
                    out[o + WeatherSource.ALGAE] = world == null ? WaterHere.SEA : algae;
                    out[o + WeatherSource.PEAT] = world == null ? 0 : peat;
                }
                double spot = same[WeatherSource.VALUES + 2];
                if (spot <= 0) continue;
                double far = Math.hypot(x0 + i % across * step - same[WeatherSource.VALUES], z0 + i / across * step - same[WeatherSource.VALUES + 1]) / spot;
                float in = (float) Math.clamp(1.5 - far, 0, 1);         // fair around it
                out[o + WeatherSource.WIND_X] *= 0.1f + 0.9f * in;
                out[o + WeatherSource.WIND_Z] *= 0.1f + 0.9f * in;
                out[o + WeatherSource.STORM] *= in;
                out[o + WeatherSource.RAIN] *= in;
                out[o + WeatherSource.HUMIDITY_LOW] = 0.55f + (out[o + WeatherSource.HUMIDITY_LOW] - 0.55f) * in;
                out[o + WeatherSource.INSTABILITY] = 0.45f + (out[o + WeatherSource.INSTABILITY] - 0.45f) * in;
                out[o + WeatherSource.RISING] = 0.35f + (out[o + WeatherSource.RISING] - 0.35f) * in;
            }
        };
        return s == null ? null : s::fill;
    }

    long view(int i) { return images[i][2]; }
    WeatherGrid.Grids before() { return grid.before(); }
    WeatherGrid.Grids after() { return grid.after(); }
    float on() { return grid.on(); }
    /** One of the clouds' numbers (CloudModel) where the camera is. */
    float cloud(int value) { return grid.cloud(value); }
    /** How many times the sky's own dust is in the air there. */
    float dust() { return grid.dust(); }
    /** The clock the clouds drift by; it jumps when the time is set. */
    double seconds() { return seconds; }
    private double seconds;

    /** Before the haze is made: brings a new mark to the card, and writes where the squares lie (farparams.glsl, weather). */
    void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, double x, double z, ByteBuffer b) {
        Level level = Minecraft.getInstance().level;
        float[] same = fixed;
        if (level != gridOf || same != gridFixed) { grid = new WeatherGrid(worker); gridOf = level; gridFixed = same; }
        WeatherSource s = same != null || level == null ? null : source();
        double wall = System.nanoTime() * 1e-9;
        WeatherSource clock = s != null || level == null ? s : source();
        seconds = clock != null ? clock.seconds() : level == null ? 0 : level.getDayTime() / 20.0;
        boolean anew = grid.update(s != null ? s.seconds() : 0, wall, x, z, ask(s, same, same != null && level != null ? source() : null));
        if (fresh || anew) upload(cb, slot, outer, anew ? grid.after() : null);
        for (int i = 0; i < 2; i++) {
            WeatherGrid.Grids g = i == grid.afterIndex() ? grid.after() : grid.before();
            for (int l = 0; l < WeatherGrid.GRIDS; l++)
                b.putFloat(g == null ? 0 : (float) (x - g.corners()[2 * l])).putFloat(g == null ? 0 : (float) (z - g.corners()[2 * l + 1])).putFloat(1f / WeatherGrid.STEP[l]).putFloat(0);
        }
        b.putFloat(grid.afterIndex() == 1 ? grid.weight() : 1 - grid.weight()).putFloat(grid.on()).putFloat(0).putFloat(0);
    }

    private void upload(VkCommandBuffer cb, int slot, MemoryStack outer, WeatherGrid.Grids g_) {
        try (MemoryStack stack = outer.push()) {
            if (fresh) {
                var i = VkImageMemoryBarrier.calloc(2, stack);
                for (int t = 0; t < 2; t++) {
                    i.get(t).sType$Default().dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(images[t][0]);
                    i.get(t).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                }
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, null, i);
                // the haze mixes both, and a share of 0 of an infinite number left in memory is still no number: the whole picture stayed black (2026-12-25)
                var none = VkClearColorValue.calloc(stack);
                var all = VkImageSubresourceRange.calloc(stack).aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                for (long[] t : images) vkCmdClearColorImage(cb, t[0], VK_IMAGE_LAYOUT_GENERAL, none, all);
                var seen = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT);
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT, 0, seen, null, null);
                fresh = false;
            }
            if (g_ == null) return;
            var out = MemoryUtil.memByteBuffer(stagingPtr[slot], BYTES).order(ByteOrder.nativeOrder()).asShortBuffer();
            for (int g = 0; g < WeatherGrid.GRIDS; g++) for (int y = 0; y < H; y++) for (int x = 0; x < H; x++) {      // squares side by side: row by row
                int i = (g * H + y) * H + x;
                for (int k = 0; k < GROUPS; k++) for (int c = 0; c < 4; c++)
                    out.put(((k * H + y) * W + g * H + x) * 4 + c, Float.floatToFloat16(k == 0 ? g_.haze()[i * HazeModel.VALUES + c] : k >= GROUPS - 2 ? g_.water()[i * WeatherGrid.WATER + (k - GROUPS + 2) * 4 + c] : g_.clouds()[i * CloudModel.VALUES + (k - 1) * 4 + c]));
            }
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), stagingAlloc[slot], 0, BYTES);
            var m = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_READ_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, m, null, null);
            var copy = VkBufferImageCopy.calloc(1, stack);
            copy.imageSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.imageExtent().set(W, ROWS, 1);
            vkCmdCopyBufferToImage(cb, staging[slot], images[grid.afterIndex()][0], VK_IMAGE_LAYOUT_GENERAL, copy);
            m.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, m, null, null);
        }
    }

    void close() {
        worker.shutdownNow();
        for (long[] t : images) {
            vkDestroyImageView(Vulkan.getVkDevice(), t[2], null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
        }
        for (int i = 0; i < staging.length; i++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), staging[i], stagingAlloc[i]);
    }
}
