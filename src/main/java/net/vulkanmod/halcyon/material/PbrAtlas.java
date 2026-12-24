package net.vulkanmod.halcyon.material;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.render.texture.ImageUploadHelper;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM;

/**
 * Material and normal maps of the resource packs (LabPBR 1.3: {@code <texture>_s.png}, {@code <texture>_n.png}) in two images laid out like the
 * block atlas, so one uv reads all three (docs/plans/M5/pbr.md). Filled when the block atlas is (AtlasM); without such maps both are one texel of 0.
 *
 * <p>MATERIAL: r roughness (alpha = r squared), g metal, b 0 no emission in this texture, else (1 + 254 e) / 255, a 0 no data, else (1 + 254 sqrt F0) / 255.
 * NORMAL: rg the normal along +u and +v (v runs down the texture), b ambient occlusion (5 bits) and, below it, the size of the texture for parallax
 * (0: no relief to walk through, else 8 << code; relief.glsl), a height, 0 = no data.
 */
public final class PbrAtlas {
    private static final int MOST = 8192;   // an atlas larger than this gets no maps (one level would not fit one upload)
    private static final float DEFAULT_F0 = 0.04f;

    private static VulkanImage material, normal;
    private static boolean any;

    /** What a texture sends out, from its emission map: the sum over its texels of the colour (linear, times the emission), of the emission and of its square, per texel of the texture. */
    public record Glow(float r, float g, float b, float sum, float squares) {}
    private static final Map<ResourceLocation, Glow> GLOW = new java.util.concurrent.ConcurrentHashMap<>();

    /** The atlas last filled, for turning the maps on again without a reload of every resource. */
    private static ResourceManager lastPacks;
    private static Collection<TextureAtlasSprite> lastSprites;
    private static int lastWidth, lastHeight, lastLevels;

    private PbrAtlas() {}

    /** Some texture of the block atlas has a material or a normal map. */
    public static boolean active() { return any; }

    /** What the texture's emission map says, null without one. */
    public static Glow glow(ResourceLocation sprite) { return GLOW.get(sprite); }

    /** The setting "PBR resource packs" was switched (render thread): the maps are read again or given back. */
    public static void switched() {
        if (lastSprites != null) rebuild(lastPacks, lastSprites, lastWidth, lastHeight, lastLevels);
    }

    public static VulkanImage material() { ensure(); return material; }
    public static VulkanImage normal() { ensure(); return normal; }

    static VulkanImage materialOrNull() { return material; }
    static VulkanImage normalOrNull() { return normal; }

    private static void ensure() { if (material == null) replace(1, 1, 1, null, null); }

    /** One texture's maps, level 0 at the size of the sprite; averaged down level by level before anything is rounded. */
    static final class Maps {
        int w, h;
        /** Per texel: alpha squared, metal, emission, sqrt F0 | normal x, y, z, occlusion, height. */
        float[] s, n;
        boolean glows;
        int size;

        Maps half() {
            Maps m = new Maps();
            m.w = Math.max(1, w / 2);
            m.h = Math.max(1, h / 2);
            m.glows = glows;
            m.size = size;
            m.s = s == null ? null : half(s, 4, m.w, m.h);
            m.n = n == null ? null : half(n, 5, m.w, m.h);
            return m;
        }

        private float[] half(float[] from, int parts, int tw, int th) {
            float[] to = new float[tw * th * parts];
            int fx = w / tw, fy = h / th;
            for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) for (int p = 0; p < parts; p++) {
                float sum = 0;
                for (int j = 0; j < fy; j++) for (int i = 0; i < fx; i++) sum += from[((y * fy + j) * w + x * fx + i) * parts + p];
                to[(y * tw + x) * parts + p] = sum / (fx * fy);
            }
            return to;
        }

        /** Relief too fine for this level makes the surface rougher instead (the averaged normal is shorter than 1). */
        int material(int i) {
            if (s == null) return 0;
            float a2 = s[i * 4];
            if (n != null) {
                float len = length(i);
                a2 += Math.min(2f * (1f - len) / Math.max(len, 0.1f), 0.18f);
            }
            float rough = (float) Math.sqrt(Math.sqrt(Math.min(a2, 1f)));
            return unorm(rough) | unorm(s[i * 4 + 1]) << 8 | (glows ? 1 + Math.round(254f * clamp(s[i * 4 + 2])) : 0) << 16 | (1 + Math.round(254f * clamp(s[i * 4 + 3]))) << 24;
        }

        int normal(int i) {
            if (n == null) return 0;
            float len = Math.max(length(i), 1e-3f);
            return unorm(n[i * 5] / len * 0.5f + 0.5f) | unorm(n[i * 5 + 1] / len * 0.5f + 0.5f) << 8 | (Math.round(31f * clamp(n[i * 5 + 3])) << 3 | size) << 16 | Math.max(1, unorm(n[i * 5 + 4])) << 24;
        }

        private float length(int i) {
            float x = n[i * 5], y = n[i * 5 + 1], z = n[i * 5 + 2];
            return Math.min(1f, (float) Math.sqrt(x * x + y * y + z * z));
        }
    }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
    private static int unorm(float v) { return Math.round(255f * clamp(v)); }

    /** The size of a texture whose relief a ray can walk through (relief.glsl): square, 16 to 64 texels (finer ones would take hundreds of steps a ray), at a multiple of its size in the atlas; as a power of two over 8, else 0. */
    static int sizeCode(int w, int h, int x, int y) {
        if (w != h || w < 16 || w > 64 || Integer.bitCount(w) != 1 || (x | y) % w != 0) return 0;
        return Integer.numberOfTrailingZeros(w) - 3;
    }

    /** Lifts the heights so the highest texel is at the face, as packs that never reach it would sink whole blocks. False when they are all the same. */
    static boolean level(float[] n) {
        float low = 1f, high = 0f;
        for (int i = 4; i < n.length; i += 5) {
            low = Math.min(low, n[i]);
            high = Math.max(high, n[i]);
        }
        if (high - low < 2.5f / 255f) return false;
        for (int i = 4; i < n.length; i += 5) n[i] += 1f - high;
        return true;
    }

    private static boolean holes(NativeImage colour) {
        for (int y = 0; y < colour.getHeight(); y++) for (int x = 0; x < colour.getWidth(); x++) if ((colour.getPixelRGBA(x, y) >>> 24) < 250) return true;
        return false;
    }

    /** One texel of a _s map (r g b a, 0..255) into the four numbers kept. */
    static void readMaterial(int r, int g, int a, float[] to, int at) {
        float rough = 1f - r / 255f;
        boolean metal = g >= 230;
        to[at] = rough * rough * rough * rough;
        to[at + 1] = metal ? 1f : 0f;
        to[at + 2] = a == 255 ? 0f : a / 254f;
        to[at + 3] = (float) Math.sqrt(metal || g == 0 ? DEFAULT_F0 : g / 255f);   // 0: most packs mean "not said"
    }

    /** One texel of a _n map into normal, occlusion, height. */
    static void readNormal(int r, int g, int b, int a, float[] to, int at) {
        float x = r / 127.5f - 1f, y = g / 127.5f - 1f, l = x * x + y * y;
        if (Math.abs(r - 127.5f) < 1f) x = 0f;   // 127 and 128 both mean flat
        if (Math.abs(g - 127.5f) < 1f) y = 0f;
        if (l > 0.98f) { float k = (float) Math.sqrt(0.98f / l); x *= k; y *= k; }
        to[at] = x;
        to[at + 1] = y;
        to[at + 2] = (float) Math.sqrt(Math.max(0f, 1f - x * x - y * y));
        to[at + 3] = b / 255f;
        to[at + 4] = a / 255f;
    }

    /** The first frame of a map at the sprite's size: texels of a larger map are averaged, those of a smaller one repeated. Null when the shape does not fit. */
    private static float[] fit(NativeImage img, int w, int h, boolean material) {
        int sw = img.getWidth(), sh = (int) ((long) sw * h / w), parts = material ? 4 : 5;
        if (sh < 1 || sh > img.getHeight()) return null;
        float[] to = new float[w * h * parts], one = new float[parts];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int x0 = x * sw / w, x1 = Math.max(x0 + 1, (x + 1) * sw / w), y0 = y * sh / h, y1 = Math.max(y0 + 1, (y + 1) * sh / h);
            float k = 1f / ((x1 - x0) * (y1 - y0));
            for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) {
                int c = img.getPixelRGBA(i, j);
                if (material) readMaterial(c & 255, c >> 8 & 255, c >>> 24, one, 0);
                else readNormal(c & 255, c >> 8 & 255, c >> 16 & 255, c >>> 24, one, 0);
                for (int p = 0; p < parts; p++) to[(y * w + x) * parts + p] += one[p] * k;
            }
        }
        return to;
    }

    private static NativeImage open(ResourceManager packs, ResourceLocation sprite, String suffix) {
        ResourceLocation at = sprite.withPath(p -> "textures/" + p + suffix + ".png");
        var found = packs.getResource(at);
        if (found.isEmpty()) return null;
        // foo_n beside foo_e or foo_w is the north face of a block, not a normal map
        if (packs.getResource(sprite.withPath(p -> "textures/" + p + "_e.png")).isPresent() || packs.getResource(sprite.withPath(p -> "textures/" + p + "_w.png")).isPresent()) return null;
        try (InputStream in = found.get().open()) {
            return NativeImage.read(in);
        } catch (Exception e) {
            Initializer.LOGGER.warn("Halcyon: cannot read {}: {}", at, e.toString());
            return null;
        }
    }

    /** The maps of one picture at the size w x h, null when no pack has any. */
    private static Maps read(ResourceManager packs, ResourceLocation name, int w, int h) {
        Maps m = new Maps();
        m.w = w;
        m.h = h;
        try (NativeImage s = open(packs, name, "_s"); NativeImage n = open(packs, name, "_n")) {
            if (s != null) m.s = fit(s, w, h, true);
            if (n != null) m.n = fit(n, w, h, false);
        }
        if (m.s == null && m.n == null) return null;
        if (m.s != null) for (int i = 2; i < m.s.length; i += 4) m.glows |= m.s[i] > 0f;
        return m;
    }

    /** Material and normal texels of a texture that is not in the block atlas (EntityMaps), w x h words each in native memory; 0 when there are none. */
    record Pixels(int width, int height, long material, long normal) implements AutoCloseable {
        @Override public void close() {
            MemoryUtil.nmemFree(material);
            MemoryUtil.nmemFree(normal);
        }

        private static Pixels empty(int w, int h, boolean s, boolean n) {
            return new Pixels(w, h, s ? MemoryUtil.nmemCallocChecked(1, 4L * w * h) : 0, n ? MemoryUtil.nmemCallocChecked(1, 4L * w * h) : 0);
        }

        private void put(Maps m, int x0, int y0) {
            for (int y = 0; y < m.h; y++) for (int x = 0; x < m.w; x++) {
                long at = 4L * ((long) (y0 + y) * width + x0 + x);
                if (m.s != null || m.n != null && material != 0) MemoryUtil.memPutInt(material + at, m.material(y * m.w + x));
                if (m.n != null) MemoryUtil.memPutInt(normal + at, m.normal(y * m.w + x));
            }
        }
    }

    /** For one picture. Null without maps. Any thread. */
    static Pixels pixels(ResourceManager packs, ResourceLocation name, int w, int h) {
        Maps m = read(packs, name, w, h);
        if (m == null) return null;
        Pixels p = Pixels.empty(w, h, m.s != null, m.n != null);
        p.put(m, 0, 0);
        return p;
    }

    /** For an atlas (chests, beds, armour trims ...). Null without maps. Any thread. */
    static Pixels pixels(ResourceManager packs, Collection<TextureAtlasSprite> sprites, int w, int h) {
        record Found(TextureAtlasSprite sprite, Maps maps) {}
        var found = new java.util.ArrayList<Found>();
        boolean s = false, n = false;
        for (TextureAtlasSprite sprite : sprites) {
            var c = sprite.contents();
            Maps m = read(packs, c.name(), c.width(), c.height());
            if (m == null) continue;
            found.add(new Found(sprite, m));
            s |= m.s != null;
            n |= m.n != null;
        }
        if (found.isEmpty()) return null;
        Pixels p = Pixels.empty(w, h, s, n);
        for (Found f : found) p.put(f.maps, f.sprite.getX(), f.sprite.getY());
        return p;
    }

    static VulkanImage image(String name, int w, int h, long texels) { return create(name, w, h, 1, new long[]{texels}); }

    private static Maps read(ResourceManager packs, TextureAtlasSprite sprite) {
        var c = sprite.contents();
        String path = c.name().getPath();
        if (path.endsWith("_s") || path.endsWith("_n")) return null;
        Maps m = read(packs, c.name(), c.width(), c.height());
        if (m == null) return null;
        m.size = sizeCode(m.w, m.h, sprite.getX(), sprite.getY());
        if (m.n == null || c.originalImage.getWidth() != m.w || c.originalImage.getHeight() != m.h || !level(m.n) || holes(c.originalImage)) m.size = 0;   // moving pictures: their relief would stand still
        if (m.glows) {
            Glow g = glowOf(c.originalImage, m.w, m.h, m.s);
            if (g.sum > 0f) GLOW.put(c.name(), g);
        }
        return m;
    }

    /**
     * The game puts every picture of the textures folders into its atlases, a pack's maps too: thousands, which doubled the block atlas and with it our
     * two. Takes out foo_s and foo_n that only the player's own packs bring, beside a foo or for a
     * mod that is not there. What a mod or the game brings stays.
     */
    public static Map<ResourceLocation, Resource> withoutMaps(Map<ResourceLocation, Resource> files, ResourceManager packs) {
        if (!AccelFrame.ENABLED) return files;
        Map<ResourceLocation, Resource> kept = new LinkedHashMap<>(files);
        kept.entrySet().removeIf(e -> {
            String p = e.getKey().getPath();
            return (p.endsWith("_s.png") || p.endsWith("_n.png")) && e.getValue().sourcePackId().startsWith("file/")
                    && (files.containsKey(e.getKey().withPath(p.substring(0, p.length() - 6) + ".png")) || !FabricLoader.getInstance().isModLoaded(e.getKey().getNamespace()))
                    && packs.getResourceStack(e.getKey()).stream().allMatch(r -> r.sourcePackId().startsWith("file/"));
        });
        return kept;
    }

    /** Over the first frame of a texture; clear texels send nothing. {@code s}: four numbers a texel, the third its emission. */
    private static Glow glowOf(NativeImage colour, int w, int h, float[] s) {
        float r = 0, g = 0, b = 0, sum = 0, squares = 0, k = 1f / (w * h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = colour.getPixelRGBA(x, y);
            float e = s[(y * w + x) * 4 + 2];
            if (e <= 0f || (c >>> 24) < 26) continue;
            r += e * linear(c & 255); g += e * linear(c >> 8 & 255); b += e * linear(c >> 16 & 255);
            sum += e; squares += e * e;
        }
        return new Glow(r * k, g * k, b * k, sum * k, squares * k);
    }

    static float linear(int v) { return v <= 10 ? v / 255f / 12.92f : (float) Math.pow((v / 255.0 + 0.055) / 1.055, 2.4); }

    /** The block atlas was (re)filled: do the same with the maps. Render thread. */
    public static void rebuild(ResourceManager packs, Collection<TextureAtlasSprite> sprites, int width, int height, int levels) {
        if (!AccelFrame.ENABLED) return;
        long t0 = System.nanoTime();
        any = false;
        EntityMaps.clear();
        GLOW.clear();
        lastPacks = packs; lastSprites = sprites; lastWidth = width; lastHeight = height; lastLevels = levels;
        net.vulkanmod.halcyon.rt.LightList.recolour();
        if (!net.vulkanmod.halcyon.rt.TraceQuality.pbrPacks) {
            replace(1, 1, 1, null, null);
            return;
        }
        if (width > MOST || height > MOST) {
            Initializer.LOGGER.warn("Halcyon: the block atlas is {} x {}, too large for material maps", width, height);
            replace(1, 1, 1, null, null);
            return;
        }
        record Found(TextureAtlasSprite sprite, Maps maps) {}
        var found = sprites.parallelStream().map(s -> new Found(s, read(packs, s))).filter(f -> f.maps != null).toList();
        if (found.isEmpty()) {
            replace(1, 1, 1, null, null);
            return;
        }
        long[] mat = new long[levels], nrm = new long[levels];
        try {
            for (int l = 0; l < levels; l++) {
                long bytes = 4L * Math.max(1, width >> l) * Math.max(1, height >> l);
                mat[l] = MemoryUtil.nmemCallocChecked(1, bytes);
                nrm[l] = MemoryUtil.nmemCallocChecked(1, bytes);
            }
            AtomicInteger materials = new AtomicInteger(), normals = new AtomicInteger(), deep = new AtomicInteger();
            found.parallelStream().forEach(f -> {
                Maps m = f.maps;
                if (m.s != null) materials.incrementAndGet();
                if (m.n != null) normals.incrementAndGet();
                if (m.size != 0) deep.incrementAndGet();
                for (int l = 0; l < levels; l++) {
                    int row = Math.max(1, width >> l), x0 = f.sprite.getX() >> l, y0 = f.sprite.getY() >> l;
                    for (int y = 0; y < m.h; y++) for (int x = 0; x < m.w; x++) {
                        long at = 4L * ((long) (y0 + y) * row + x0 + x);
                        MemoryUtil.memPutInt(mat[l] + at, m.material(y * m.w + x));
                        MemoryUtil.memPutInt(nrm[l] + at, m.normal(y * m.w + x));
                    }
                    if (l + 1 < levels) m = m.half();
                }
            });
            replace(width, height, levels, mat, nrm);
            any = true;
            Initializer.LOGGER.info("Halcyon: resource packs bring {} material and {} normal maps ({} with relief to look into) for {} block textures ({} ms)",
                    materials.get(), normals.get(), deep.get(), sprites.size(), (System.nanoTime() - t0) / 1_000_000);
        } finally {
            for (int l = 0; l < levels; l++) {
                MemoryUtil.nmemFree(mat[l]);
                MemoryUtil.nmemFree(nrm[l]);
            }
        }
    }

    private static void replace(int w, int h, int levels, long[] mat, long[] nrm) {
        if (material != null) {
            material.free();
            normal.free();
        }
        material = create("Halcyon material maps", w, h, levels, mat);
        normal = create("Halcyon normal maps", w, h, levels, nrm);
    }

    private static VulkanImage create(String name, int w, int h, int levels, long[] data) {
        VulkanImage image = VulkanImage.builder(w, h).setName(name).setFormat(VK_FORMAT_R8G8B8A8_UNORM).setMipLevels(levels).createVulkanImage();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int l = 0; l < levels; l++) {
                int lw = Math.max(1, w >> l), lh = Math.max(1, h >> l);
                image.uploadSubTextureAsync(l, lw, lh, 0, 0, 0, 0, lw, data == null ? stack.ncalloc(4, 1, 4) : data[l]);
            }
            image.readOnlyLayout(stack, ImageUploadHelper.INSTANCE.getOrStartCommandBuffer().getHandle());
        }
        return image;
    }
}
