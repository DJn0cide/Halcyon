package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.render.texture.ImageUploadHelper;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

import static org.lwjgl.vulkan.VK10.*;

/**
 * What the night sky is drawn from (docs/plans/M3/astronomy.md, celestial.glsl): the 9,096 stars the eye can see, sorted into the cells of a cube map, the Milky Way with everything
 * too faint to be a point of its own, and the moon. Made by tools/sky/bake.py; loaded once, on first use.
 */
final class StarSky {
    private static final String DIR = "/assets/vulkanmod/halcyon/sky/";
    static final int SIDE = 32, CELLS = 6 * SIDE * SIDE, HEAD = (CELLS + 1 + 3) * 4;
    /** Radians: as STAR_MARGIN in celestial.glsl. */
    static final double MARGIN = 5.2e-3;
    private static long[] buffer;
    private static long bytes, sampler;
    private static VulkanImage milkyWay, moon;

    private StarSky() {}

    static void write(VkWriteDescriptorSet.Buffer writes, int first, long set, int binding, MemoryStack stack) {
        ensure();
        PrimaryPass.buffer(writes.get(first), set, binding, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, buffer[0], bytes, stack);
        PrimaryPass.sampled(writes.get(first + 1), set, binding + 1, milkyWay.getImageView(), sampler, stack);
        PrimaryPass.sampled(writes.get(first + 2), set, binding + 2, moon.getImageView(), sampler, stack);
    }

    private static void ensure() {
        if (buffer != null) return;
        int[] words = sort(ByteBuffer.wrap(read("stars.bin")));
        milkyWay = image("milkyway.jpg", false);
        moon = image("moon.png", true);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var p = stack.mallocLong(1);
            AccelUtil.check(vkCreateSampler(Vulkan.getVkDevice(), VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR)
                    .mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR).maxLod(16).addressModeU(VK_SAMPLER_ADDRESS_MODE_REPEAT).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), "star sampler");
            sampler = p.get(0);
        }
        bytes = words.length * 4L;
        long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, true);
        MemoryUtil.memIntBuffer(b[2], words.length).put(words);
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), b[1], 0, bytes);
        buffer = b;
    }

    /** Which cell a direction lies in: as starSky() finds it. */
    static int cell(double x, double y, double z) {
        double ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z), u, v, m;
        int face;
        if (ax >= ay && ax >= az) { face = x > 0 ? 0 : 1; u = y; v = z; m = ax; }
        else if (ay >= az) { face = y > 0 ? 2 : 3; u = x; v = z; m = ay; }
        else { face = z > 0 ? 4 : 5; u = x; v = y; m = az; }
        return face * SIDE * SIDE + Math.min((int) ((v / m * 0.5 + 0.5) * SIDE), SIDE - 1) * SIDE + Math.min((int) ((u / m * 0.5 + 0.5) * SIDE), SIDE - 1);
    }

    /** The buffer celestial.glsl reads: where each cell's stars begin, then the stars (direction, colour with a quarter of its value, magnitude in steps of 0.04 from -2). */
    static int[] sort(ByteBuffer raw) {
        int n = raw.remaining() / 16, used = 0;
        int[][] star = new int[n][];
        int[] pairs = new int[n * 9 * 2], count = new int[CELLS + 1];
        for (int i = 0; i < n; i++) {
            double ra = Math.toRadians(raw.getFloat(i * 16)), dec = Math.toRadians(raw.getFloat(i * 16 + 4)), x = Math.cos(dec) * Math.cos(ra), y = Math.cos(dec) * Math.sin(ra), z = Math.sin(dec);
            int light = Math.clamp(Math.round((raw.getFloat(i * 16 + 8) + 2) / 0.04), 0, 255);
            star[i] = new int[]{Float.floatToRawIntBits((float) x), Float.floatToRawIntBits((float) y), Float.floatToRawIntBits((float) z), colour(raw.getFloat(i * 16 + 12)) | light << 24};
            int from = used;
            for (int k = 0; k < 9; k++) {      // the star itself and eight points around it: no cell is smaller than that ring
                double r = k == 8 ? 0 : MARGIN * 1.05, w = k * Math.PI / 4, e = r * Math.cos(w), o = r * Math.sin(w);
                int c = cell(x - e * Math.sin(ra) - o * Math.sin(dec) * Math.cos(ra), y + e * Math.cos(ra) - o * Math.sin(dec) * Math.sin(ra), z + o * Math.cos(dec));
                boolean known = false;
                for (int j = from; j < used; j++) known |= pairs[j * 2] == c;
                if (!known) { pairs[used * 2] = c; pairs[used++ * 2 + 1] = i; count[c + 1]++; }
            }
        }
        for (int c = 0; c < CELLS; c++) count[c + 1] += count[c];
        int[] out = Arrays.copyOf(count, HEAD / 4 + used * 4), next = count.clone();
        for (int j = 0; j < used; j++) System.arraycopy(star[pairs[j * 2 + 1]], 0, out, HEAD / 4 + 4 * next[pairs[j * 2]]++, 4);
        return out;
    }

    /** A star's colour from its B-V: that of a black body (Ballesteros' temperature), at a luminance of one, divided by four to fit a byte each. */
    private static int colour(double bv) {
        double t = 4600 * (1 / (0.92 * bv + 1.7) + 1 / (0.92 * bv + 0.62)), sum = 0;
        double[] c = {black(t, 610), black(t, 550), black(t, 465)}, sun = {black(6000, 610), black(6000, 550), black(6000, 465)}, weight = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < 3; i++) sum += weight[i] * (c[i] /= sun[i]);
        int out = 0;
        for (int i = 0; i < 3; i++) out |= Math.clamp(Math.round(c[i] / sum * 255 / 4), 0, 255) << 8 * i;
        return out;
    }

    private static double black(double t, double nm) { return 1 / (Math.exp(1.4388e7 / (nm * t)) - 1); }

    private static byte[] read(String name) {
        try (var in = StarSky.class.getResourceAsStream(DIR + name)) {
            return in.readAllBytes();
        } catch (IOException e) { throw new RuntimeException(name, e); }
    }

    static void shutdown() {
        if (buffer == null) return;
        vkDeviceWaitIdle(Vulkan.getVkDevice());
        vkDestroySampler(Vulkan.getVkDevice(), sampler, null);
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer[0], buffer[1]);
        milkyWay.doFree();
        moon.doFree();
        buffer = null;
    }

    private static VulkanImage image(String name, boolean mips) {
        byte[] file = read(name);
        ByteBuffer raw = MemoryUtil.memAlloc(file.length).put(file).flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var w = stack.mallocInt(1); var h = stack.mallocInt(1); var c = stack.mallocInt(1);
            ByteBuffer img = STBImage.stbi_load_from_memory(raw, w, h, c, 4);
            if (img == null) throw new IllegalStateException(name + ": " + STBImage.stbi_failure_reason());
            int levels = mips ? 7 : 1, lw = w.get(0), lh = h.get(0);
            VulkanImage image = VulkanImage.builder(lw, lh).setName("Halcyon " + name).setFormat(VK_FORMAT_R8G8B8A8_UNORM).setMipLevels(levels).createVulkanImage();
            long at = MemoryUtil.memAddress(img), own = 0;
            for (int l = 0; l < levels; l++) {
                image.uploadSubTextureAsync(l, lw, lh, 0, 0, 0, 0, lw, at);
                if (l + 1 == levels) break;
                long half = MemoryUtil.nmemAlloc((long) lw / 2 * (lh / 2) * 4);
                for (int y = 0; y < lh / 2; y++) for (int x = 0; x < lw / 2 * 4; x++) {
                    long s = at + ((long) y * 2 * lw + x / 4 * 2) * 4 + x % 4;
                    int sum = (MemoryUtil.memGetByte(s) & 255) + (MemoryUtil.memGetByte(s + 4) & 255) + (MemoryUtil.memGetByte(s + lw * 4L) & 255) + (MemoryUtil.memGetByte(s + lw * 4L + 4) & 255);
                    MemoryUtil.memPutByte(half + (long) y * (lw / 2) * 4 + x, (byte) (sum + 2 >> 2));
                }
                if (own != 0) MemoryUtil.nmemFree(own);
                at = own = half;
                lw /= 2; lh /= 2;
            }
            if (own != 0) MemoryUtil.nmemFree(own);
            image.readOnlyLayout(stack, ImageUploadHelper.INSTANCE.getOrStartCommandBuffer().getHandle());
            STBImage.stbi_image_free(img);
            return image;
        } finally { MemoryUtil.memFree(raw); }
    }
}
