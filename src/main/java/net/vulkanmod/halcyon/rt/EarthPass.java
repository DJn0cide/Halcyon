package net.vulkanmod.halcyon.rt;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.api.PlanetPicture;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;
import java.util.concurrent.CompletableFuture;

import static net.vulkanmod.halcyon.rt.AccelUtil.check;
import static net.vulkanmod.halcyon.rt.AccelUtil.createBuffer;
import static org.lwjgl.vulkan.VK12.*;

/**
 * The End's sky (docs/plans/V2/nether.md): all of it stands still. The player's own planet hangs below, lit once by earth.comp, some rows a frame, into one picture in all
 * sizes; from then on it costs a look into it. The small copies are the light it throws on the islands. The ground comes through {@link PlanetPicture}, or from the seed.
 */
final class EarthPass {
    /** The planet fills 130 degrees; the picture holds its air, too. As EARTH_HALF and EARTH_LIMB in skylookup.glsl. */
    private static final double GROUND_HALF = Math.toRadians(65), AWAY = 1 / Math.sin(GROUND_HALF);
    static final double HALF = Math.toRadians(76);
    private static final int SIZE = 3072, GROUND = 2688, SIZES = 11, ROWS = 96, FORMAT = VK_FORMAT_B10G11R11_UFLOAT_PACK32;
    /** The sun: degrees over the horizon, and from the west towards the south. The game sets players down in the east of the island, looking west. Dev: -Dhalcyon.endSun=12,35 */
    private static final double[] SUN = {12, 35}, MOON = {25, 180 + 35};
    /** As large as in the Overworld it would be a dot. */
    private static final double MOON_LARGER = 3;

    static {
        String s = System.getProperty("halcyon.endSun");
        if (s != null) for (int i = 0; i < 2; i++) { SUN[i] = Double.parseDouble(s.split(",")[i]); if (i == 1) MOON[1] = SUN[1] + 180; }
    }

    private static final ShaderAhead.Stage TRANS = new ShaderAhead.Stage("planet's air", () -> new ImageStage("sky_transmittance.comp", "planet's air", 1, 1, false, 0, 1, "SMALL_PLANET")),
            SCATTER = new ShaderAhead.Stage("planet's air 2", () -> new ImageStage("sky_multiscatter.comp", "planet's air 2", 2, 1, false, 0, 1, "SMALL_PLANET").linear(0, 1)),
            PAINT = new ShaderAhead.Stage("planet", () -> new ImageStage("earth.comp", "planet", 3, 1, false, 48, 1, "SMALL_PLANET").linear(0, 1, 2));

    private static PlanetPicture source;
    private static boolean searched, failed;
    private static CompletableFuture<PlanetPicture.Ground> coming;
    private static ClientLevel of;
    /** Rows painted; past SIZE the smaller copies are made, then the frames still under way are waited for. */
    private static int made = -1, free;
    private static long since, asked, sampler;
    private static long[] picture, ground, trans, scatter, staging;         // image, allocation, view (, view of the largest size)
    private static double latitude;

    private EarthPass() {}

    static boolean shown() { return made > SIZE && of != null && of == Minecraft.getInstance().level; }
    static long view() { return picture[2]; }
    static long sampler() { return sampler; }
    /** Comes up within a second and a half. */
    static double strength() {
        double t = shown() ? Math.clamp((System.nanoTime() - since) / 1.5e9, 0, 1) : 0;
        return t * t * (3 - 2 * t);
    }

    private static void towards(double[] out, double up, double west) {
        double e = Math.toRadians(up), a = Math.toRadians(west);
        out[0] = -Math.cos(e) * Math.cos(a); out[1] = Math.sin(e); out[2] = Math.cos(e) * Math.sin(a);
    }

    /** Sun, moon and stars over the End. */
    static Astronomy sky(Astronomy a) {
        a.at(80, 12, 2.2, 38);
        towards(a.sun, SUN[0], SUN[1]);
        towards(a.moon, MOON[0], MOON[1]);
        double y = a.moon[1], l = Math.sqrt(1 - y * y);
        for (int i = 0; i < 3; i++) a.moonNorth[i] = ((i == 1 ? 1 : 0) - y * a.moon[i]) / l;
        a.sunSeen = 1;
        a.moonLight = 0;
        a.moonRadius = Astronomy.MOON_RADIUS * Astronomy.MOON_DISC * MOON_LARGER;
        return a;
    }

    private static PlanetPicture.View wanted() {
        double[] s = new double[3];
        towards(s, SUN[0], SUN[1]);
        return new PlanetPicture.View(GROUND, AWAY, GROUND_HALF, s[0], s[1], s[2]);
    }

    private static PlanetPicture source() {
        if (!searched) {
            searched = true;
            for (var c : FabricLoader.getInstance().getEntrypointContainers("halcyon:planet", PlanetPicture.class)) {
                try { source = c.getEntrypoint(); }
                catch (Throwable t) { Initializer.LOGGER.error("Halcyon: the planet of {} cannot be used", c.getProvider().getMetadata().getId(), t); }
            }
        }
        return source;
    }

    /** Every frame, in every world: outside the End it only sees to it that the picture is made in time. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack stack, ClientLevel level, boolean space) {
        if (failed) return;
        try {
            if (!space) {
                if (of != null) drop();
                long now = System.nanoTime();
                if (now - asked < 2_000_000_000L) return;
                asked = now;
                PAINT.ahead(); TRANS.ahead(); SCATTER.ahead();
                if (source() != null) source.prepare(wanted());
                return;
            }
            if (of != level) {
                if (of != null) drop();
                of = level;
                coming = source() == null ? null : source.ground(wanted());
            }
            if (made < 0) {
                if (coming != null && !coming.isDone()) return;
                begin(cb, slot, stack, coming == null || coming.isCompletedExceptionally() ? null : coming.join());
                coming = null;
                made = 0;
            } else if (made < SIZE) {
                var push = stack.calloc(48);
                double[] s = new double[3];
                towards(s, SUN[0], SUN[1]);
                push.putFloat(0, (float) s[0]).putFloat(4, (float) s[1]).putFloat(8, (float) s[2]).putFloat(12, (float) latitude);
                push.putFloat(16, (float) AWAY).putFloat(20, (float) GROUND_HALF).putFloat(24, (float) HALF);
                push.putInt(32, made).putInt(36, ground != null ? 1 : 0).putInt(40, seed(level)).putInt(44, SIZE);
                PAINT.get().record(cb, slot, 0, stack, new long[]{ground != null ? ground[2] : trans[2], trans[2], scatter[2]}, new long[]{picture[3]}, 0, 0, SIZE, ROWS, push);
                made += ROWS;
            } else if (made == SIZE) {
                sizes(cb, stack);
                made++;
                since = System.nanoTime();
                free = 0;
            } else if (free >= 0 && ++free > 8) {       // no frame reads these any more
                give();
                free = -1;
            }
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: no planet below the End", t);
        }
    }

    /** Only for a planet nobody knows. */
    private static int seed(ClientLevel level) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server != null ? Long.hashCode(server.getWorldData().worldGenOptions().seed()) : level.getSharedSpawnPos().hashCode() * 31 + 7;
    }

    private static void begin(VkCommandBuffer cb, int slot, MemoryStack stack, PlanetPicture.Ground g) {
        if (sampler == 0) {
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateSampler(Vulkan.getVkDevice(), VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR).mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR)
                    .maxLod(SIZES).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), "planet sampler");
            sampler = p.get(0);
        }
        picture = image(SIZE, SIZES, FORMAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT);
        trans = FarPass.table(SkyPass.TRANS_W, SkyPass.TRANS_H, VK_FORMAT_R16G16B16A16_SFLOAT);
        scatter = FarPass.table(SkyPass.MS, SkyPass.MS, VK_FORMAT_R16G16B16A16_SFLOAT);
        latitude = g == null ? Math.toRadians(30) : g.latitude();
        if (g != null) {
            ground = image(g.size(), 1, VK_FORMAT_R8G8B8A8_SRGB, VK_IMAGE_USAGE_TRANSFER_DST_BIT);
            staging = createBuffer(Vulkan.getAllocator(), g.rgba().length, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, true);
            MemoryUtil.memByteBuffer(staging[2], g.rgba().length).put(g.rgba());
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), staging[1], 0, VK_WHOLE_SIZE);
        }
        long[][] all = g == null ? new long[][]{picture, trans, scatter} : new long[][]{picture, trans, scatter, ground};
        var b = VkImageMemoryBarrier.calloc(all.length, stack);
        for (int i = 0; i < all.length; i++) {
            b.get(i).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(all[i][0]);
            b.get(i).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(i == 0 ? SIZES : 1).layerCount(1);
        }
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, null, b);
        if (g != null) {
            var c = VkBufferImageCopy.calloc(1, stack);
            c.imageSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            c.imageExtent().set(g.size(), g.size(), 1);
            vkCmdCopyBufferToImage(cb, staging[0], ground[0], VK_IMAGE_LAYOUT_GENERAL, c);
        }
        TRANS.get().record(cb, slot, 0, stack, new long[]{scatter[2]}, new long[]{trans[2]}, 0, 0, SkyPass.TRANS_W, SkyPass.TRANS_H, null);
        step(cb, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        SCATTER.get().record(cb, slot, 0, stack, new long[]{trans[2], trans[2]}, new long[]{scatter[2]}, 0, 0, SkyPass.MS * 8, SkyPass.MS * 8, null);     // one group a place
        step(cb, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
    }

    private static void sizes(VkCommandBuffer cb, MemoryStack outer) {
        try (MemoryStack stack = outer.push()) {
            int both = VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;
            step(cb, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, both);
            for (int m = 1; m < SIZES; m++) {
                var b = VkImageBlit.calloc(1, stack);
                b.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(m - 1).layerCount(1);
                b.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(m).layerCount(1);
                b.srcOffsets(1).set(SIZE >> m - 1, SIZE >> m - 1, 1);
                b.dstOffsets(1).set(SIZE >> m, SIZE >> m, 1);
                vkCmdBlitImage(cb, picture[0], VK_IMAGE_LAYOUT_GENERAL, picture[0], VK_IMAGE_LAYOUT_GENERAL, b, VK_FILTER_LINEAR);
                step(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, both);
            }
            step(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        }
    }

    private static void step(VkCommandBuffer cb, MemoryStack outer, int from, int wrote, int to, int reads) {
        try (MemoryStack stack = outer.push()) {
            vkCmdPipelineBarrier(cb, from, to, 0, VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(wrote).dstAccessMask(reads), null, null);
        }
    }

    private static long[] image(int size, int sizes, int format, int usage) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var ii = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(format).extent(e -> e.width(size).height(size).depth(1)).mipLevels(sizes).arrayLayers(1)
                    .samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL).usage(usage | VK_IMAGE_USAGE_SAMPLED_BIT).sharingMode(VK_SHARING_MODE_EXCLUSIVE).initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            LongBuffer p = stack.mallocLong(1);
            PointerBuffer pa = stack.mallocPointer(1);
            check(Vma.vmaCreateImage(Vulkan.getAllocator(), ii, VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE), p, pa, null), "planet");
            long[] out = {p.get(0), pa.get(0), 0, 0};
            for (int i = 0; i < (sizes > 1 ? 2 : 1); i++) {
                var vi = VkImageViewCreateInfo.calloc(stack).sType$Default().image(out[0]).viewType(VK_IMAGE_VIEW_TYPE_2D).format(format);
                vi.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(i == 0 ? sizes : 1).layerCount(1);
                check(vkCreateImageView(Vulkan.getVkDevice(), vi, null, p), "planet view");
                out[2 + i] = p.get(0);
            }
            return out;
        }
    }

    private static void drop(long[] t) {
        if (t == null) return;
        for (int i = 2; i < t.length; i++) if (t[i] != 0) vkDestroyImageView(Vulkan.getVkDevice(), t[i], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
    }

    /** What only the painting needed. */
    private static void give() {
        drop(ground); drop(trans); drop(scatter);
        if (staging != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), staging[0], staging[1]);
        ground = trans = scatter = staging = null;
    }

    /** Out of the End: its 50 MB go. Between two worlds a still moment is fine. */
    private static void drop() {
        if (picture != null) {
            Vulkan.waitIdle();
            give();
            drop(picture);
            picture = null;
        }
        of = null;
        coming = null;
        made = -1;
    }

    static void close() {
        drop();
        PAINT.close(); TRANS.close(); SCATTER.close();
        if (sampler != 0) vkDestroySampler(Vulkan.getVkDevice(), sampler, null);
        sampler = 0;
        failed = false;
    }
}
