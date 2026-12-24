package net.vulkanmod.halcyon.rt;

import net.minecraft.tags.BlockTags;
import net.vulkanmod.halcyon.material.LampColour;
import net.vulkanmod.halcyon.material.PbrAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntUnaryOperator;

/**
 * The colours of far land: the mean of the texture on a block's top, with the biome's tint, as sRGB in 24 bits; the highest byte says what it is.
 * Asked by the threads that make the tiles; the render thread uploads what is new.
 */
final class FarColours implements FarLayout.Look {
    /** The low four bits of what a block is; the high four how bright it glows (0 to 15, squared like a lamp's level). */
    static final int WATER = 1, ICE = 2, LEAVES = 4, GRASS = 8;
    static final int MOST = 1 << 16;

    /** tint: 0 none, 1 grass, 2 foliage, 3 water; the mean colour in linear light; plant: FarWorld.plant, for what has a tint. */
    private record Block_(float r, float g, float b, int tint, int kind, int lamp, int plant) {}

    private final ConcurrentHashMap<Integer, Block_> blocks = new ConcurrentHashMap<>();
    /** By colour and plant: a pine and an oak of the same green part in autumn. */
    private final ConcurrentHashMap<Long, Integer> numbers = new ConcurrentHashMap<>();
    private final int[] table = new int[MOST], lamps = new int[MOST], plants = new int[MOST];
    private volatile int count = 1;           // 0 is air; raised after the entry is written, so the render thread needs no lock

    @Override public boolean clear(int colour) { return (table[colour] >>> 24 & WATER) != 0; }
    volatile boolean roofed;
    @Override public boolean roofed() { return roofed; }
    @Override public int lamp(int colour) { return lamps[colour]; }
    /** How a block takes the season's colour (FarWorld.plant). */
    volatile IntUnaryOperator plant = s -> 0;
    int count() { return count; }
    int[] plants(int from, int to) { return Arrays.copyOfRange(plants, from, to); }
    int[] range(int from, int to) { return Arrays.copyOfRange(table, from, to); }

    @Override public int colour(int state, int[] tints) {
        Block_ b = blocks.computeIfAbsent(state, this::look);
        int t = b.tint == 0 ? 0xFFFFFF : tints[b.tint - 1];
        int c = code(b.r * linear(t >> 16 & 255)) << 16 | code(b.g * linear(t >> 8 & 255)) << 8 | code(b.b * linear(t & 255)) | b.kind << 24;
        return number(c, b.plant, b.lamp);
    }

    int number(int c, int plant, int lamp) {
        Integer n = numbers.get(key(c, plant));
        return n != null ? n : add(c, plant, lamp);
    }
    private static long key(int c, int plant) { return (long) plant << 32 | c & 0xFFFFFFFFL; }

    private synchronized int add(int c, int plant, int lamp) {
        Integer known = numbers.get(key(c, plant));
        if (known != null) return known;
        if (count == MOST) return MOST - 1;    // never seen: a view has some thousand
        int n = count;
        table[n] = c;
        lamps[n] = lamp;
        plants[n] = plant;
        count = n + 1;
        numbers.put(key(c, plant), n);
        return n;
    }

    private static final int ASK_GRASS = 0x010203, ASK_FOLIAGE = 0x010204, ASK_WATER = 0x010205;
    /** A world of air that answers with which of the biome's colours was asked for: spruces, birches and other mods' trees have their own. */
    private static final BlockAndTintGetter ASK = new BlockAndTintGetter() {
        @Override public int getBlockTint(BlockPos pos, ColorResolver r) {
            return r == BiomeColors.GRASS_COLOR_RESOLVER ? ASK_GRASS : r == BiomeColors.WATER_COLOR_RESOLVER ? ASK_WATER : ASK_FOLIAGE;
        }
        @Override public float getShade(Direction d, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException(); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos pos) { return Fluids.EMPTY.defaultFluidState(); }
        @Override public int getHeight() { return EmptyBlockGetter.INSTANCE.getHeight(); }
        @Override public int getMinBuildHeight() { return EmptyBlockGetter.INSTANCE.getMinBuildHeight(); }
    };

    private Block_ look(int id) {
        BlockState s = Block.stateById(id);
        if (s.is(Blocks.WATER) || s.is(Blocks.ICE)) return new Block_(1, 1, 1, 3, WATER, 0, 0);     // loaded ice is as clear and as dark over deep water
        float[] c = {0, 0, 0};
        int tint = 0, kind = s.getBlock() instanceof LeavesBlock ? LEAVES : s.is(Blocks.GRASS_BLOCK) ? GRASS : s.is(BlockTags.ICE) ? ICE : 0, level = net.vulkanmod.halcyon.material.Materials.light(s);
        float glow = 1;
        int turns = 0;
        try {
            var model = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(s);
            TextureAtlasSprite sprite = model.getParticleIcon();
            boolean tinted = false;
            for (Direction side : new Direction[]{Direction.UP, null}) {
                var quads = model.getQuads(s, side, RandomSource.create(42));
                if (quads.isEmpty()) continue;
                sprite = quads.getFirst().getSprite();
                tinted = quads.getFirst().isTinted();
                break;
            }
            float filled = mean(sprite, c);
            PbrAtlas.Glow g = level == 0 ? null : PbrAtlas.glow(sprite.contents().name());
            if (g != null) glow = (float) Math.sqrt(g.squares() / (sprite.contents().width() * (float) sprite.contents().height()));
            if (kind == LEAVES) for (int i = 0; i < 3; i++) c[i] *= filled * filled;       // light that falls through a hole is lost inside the crown
            if (tinted) {
                turns = through(plant.applyAsInt(id), c);
                int own = Minecraft.getInstance().getBlockColors().getColor(s, ASK, BlockPos.ZERO, 0) & 0xFFFFFF;
                if (own == ASK_GRASS) tint = 1;
                else if (own == ASK_FOLIAGE) tint = 2;
                else if (own == ASK_WATER) tint = 3;
                else { c[0] *= linear(own >> 16 & 255); c[1] *= linear(own >> 8 & 255); c[2] *= linear(own & 255); }
            }
        } catch (RuntimeException e) {         // a model that wants a real world: the map's colour will do
            int m = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
            c[0] = linear(m >> 16 & 255); c[1] = linear(m >> 8 & 255); c[2] = linear(m & 255);
        }
        if (level > 0) kind |= Math.clamp(Math.round(level * glow), 1, 15) << 4;
        return new Block_(c[0], c[1], c[2], tint, kind, level == 0 ? 0 : LampColour.of(s) | level << 24, turns);
    }

    /** Mean colour in linear light; returns how much of the picture is not a hole. */
    private static float mean(TextureAtlasSprite sprite, float[] out) {
        var image = sprite.contents().originalImage;
        int w = sprite.contents().width(), h = Math.min(sprite.contents().height(), image.getHeight());
        double r = 0, g = 0, b = 0, a = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int p = image.getPixelRGBA(x, y), alpha = p >>> 24;
            r += alpha * linear(p & 255); g += alpha * linear(p >> 8 & 255); b += alpha * linear(p >> 16 & 255); a += alpha;
        }
        if (a == 0) return 0;
        out[0] = (float) (r / a); out[1] = (float) (g / a); out[2] = (float) (b / a);
        return (float) (a / (255.0 * w * h));
    }

    /** An autumn colour as it looks on a texture that is not grey (c: its mean in linear light): loaded leaves are texture times tint, the shader has only their product. */
    static int through(int plant, float[] c) {
        if ((plant & 255) != 1) return plant;
        float[] own = new float[3];
        float most = 0;
        for (int i = 0; i < 3; i++) most = Math.max(most, own[i] = (plant >>> 24 - 8 * i & 255) * (float) Math.pow(c[i], 1 / 2.4));
        if (most == 0) return plant;
        return Math.round(own[0] / most * 255) << 24 | Math.round(own[1] / most * 255) << 16 | Math.round(own[2] / most * 255) << 8 | 1;
    }

    static float linear(int code) {
        float v = code / 255f;
        return v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4);
    }

    static int code(float v) {
        v = v <= 0.0031308f ? v * 12.92f : 1.055f * (float) Math.pow(v, 1 / 2.4) - 0.055f;
        return Math.clamp(Math.round(v * 255), 0, 255);
    }
}
