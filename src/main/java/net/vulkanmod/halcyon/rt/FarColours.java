package net.vulkanmod.halcyon.rt;

import net.minecraft.tags.BlockTags;
import net.vulkanmod.halcyon.material.LampColour;
import net.vulkanmod.halcyon.material.PbrAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntUnaryOperator;

/**
 * The colours of far land: the mean of the textures on a block's top and sides, with the biome's tint, as sRGB in 24 bits; the highest byte says what it is.
 * Asked by the threads that make the tiles; the render thread uploads what is new.
 */
final class FarColours implements FarLayout.Look {
    /** The low four bits of what a block is; the high four how bright it glows (0 to 15, squared like a lamp's level). */
    static final int WATER = 1, ICE = 2, LEAVES = 4, GRASS = 8, PLANT = LEAVES | GRASS;
    static final int MOST = 1 << 16;

    /** tint: 0 none, 1 grass, 2 foliage, 3 water; plant: FarWorld.plant, for what has a tint. */
    private record Block_(Face top, Face side, int tint, int kind, int lamp, int plant) {}

    /** A side of a block in linear light: what keeps its colour, what the biome's tint is multiplied with, and its picture (null: none). */
    private record Face(float[] own, float[] dyed, Skin skin, boolean tinted) {
        static final Face WHITE = new Face(new float[3], new float[]{1, 1, 1}, null, true);
        /** A tint that is the same everywhere. */
        Face fixed(int t) {
            return new Face(new float[]{own[0] + dyed[0] * linear(t >> 16 & 255), own[1] + dyed[1] * linear(t >> 8 & 255), own[2] + dyed[2] * linear(t & 255)}, new float[3], skin, tinted);
        }
        int colour(int t) {
            return code(own[0] + dyed[0] * linear(t >> 16 & 255)) << 16 | code(own[1] + dyed[1] * linear(t >> 8 & 255)) << 8 | code(own[2] + dyed[2] * linear(t & 255));
        }
    }

    /** A picture in the atlas: corner and size in texels (x, y << 16), mean colour of what is not a hole, how much that is. */
    private record Skin(int at, int size, float[] mean, float filled) {
        int word() { return code(mean[0]) << 16 | code(mean[1]) << 8 | code(mean[2]) | Math.round(filled * 255) << 24; }
    }
    private final ConcurrentHashMap<ResourceLocation, Skin> skins = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Integer, Block_> blocks = new ConcurrentHashMap<>();
    /** By plant, too: a pine and an oak of the same green part in autumn. */
    private record Key(int colour, int plant, int side, int bare, Skin top, Skin round) {}
    private final ConcurrentHashMap<Key, Integer> numbers = new ConcurrentHashMap<>();
    /**
     * Of every colour what farlight.glsl's farFace reads: colour of the sides (highest byte 1: they turn with the seasons); corner, size, mean of the top's
     * picture ({@link Skin}; size 0: none); the same of the sides' picture;
     * the top without the plant that stands on it (highest byte: how much of the plant's picture is no hole; 0: there is none).
     */
    static final int FACE = 8;
    private final int[] table = new int[MOST], lamps = new int[MOST], plants = new int[MOST], faces = new int[MOST * FACE];
    private volatile int count = 1;           // 0 is air; raised after the entry is written, so the render thread needs no lock

    @Override public int bare(int state, int[] tints) {
        Block_ g = blocks.computeIfAbsent(state, this::look);
        if ((g.kind & PLANT) != GRASS) return colour(state, tints);
        int t = g.tint == 0 ? 0xFFFFFF : tints[g.tint - 1];
        return number(new Key(g.top.colour(t) | (g.kind & ~GRASS) << 24, g.plant, g.side.colour(t) | (g.side.tinted ? 1 << 24 : 0), 0, g.top.skin, g.side.skin), g.lamp);
    }

    private final ConcurrentHashMap<Integer, Integer> thin = new ConcurrentHashMap<>();
    @Override public int plant(int state) { return thin.computeIfAbsent(state, FarColours::plantOf); }
    private static int plantOf(int id) {
        BlockState s = Block.stateById(id);
        if (s.isAir() || !s.getFluidState().isEmpty() || s.getLightEmission() >= 10) return 0;
        try {
            var shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (!shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.2) return 0;
            return s.getBlock() instanceof CarpetBlock || s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y) <= 0.2 ? 2 : 1;
        } catch (RuntimeException e) { return 0; }
    }

    @Override public int under(int state, int plant, int[] tints) {
        Block_ g = blocks.computeIfAbsent(state, this::look), p = blocks.computeIfAbsent(plant, this::look);
        int t = g.tint == 0 ? 0xFFFFFF : tints[g.tint - 1], u = p.tint == 0 ? 0xFFFFFF : tints[p.tint - 1], bare = g.top.colour(t), over = p.top.colour(u), c = 0;
        float share = p.top.skin == null ? 0.5f : Math.clamp(p.top.skin.filled, 0.1f, 1);         // how much of its picture is no hole
        for (int i = 0; i < 24; i += 8) c |= code(linear(bare >> i & 255) * (1 - share) + linear(over >> i & 255) * share) << i;
        return number(new Key(c | (g.kind & ~GRASS) << 24, g.plant != 0 ? g.plant : p.plant, g.side.colour(t) | (g.side.tinted ? 1 << 24 : 0), bare | Math.round(share * 255) << 24, g.top.skin, g.side.skin), g.lamp);
    }

    @Override public boolean clear(int colour) { return (table[colour] >>> 24 & WATER) != 0; }
    volatile boolean roofed;
    @Override public boolean roofed() { return roofed; }
    @Override public int lamp(int colour) { return lamps[colour]; }
    /** How a block takes the season's colour (FarWorld.plant). */
    volatile IntUnaryOperator plant = s -> 0;
    int count() { return count; }
    int[] plants(int from, int to) { return Arrays.copyOfRange(plants, from, to); }
    int[] range(int from, int to) { return Arrays.copyOfRange(table, from, to); }
    int[] faces(int from, int to) { return Arrays.copyOfRange(faces, from * FACE, to * FACE); }

    @Override public int colour(int state, int[] tints) {
        Block_ b = blocks.computeIfAbsent(state, this::look);
        int t = b.tint == 0 ? 0xFFFFFF : tints[b.tint - 1];
        return number(new Key(b.top.colour(t) | b.kind << 24, b.plant, b.side.colour(t) | (b.side.tinted ? 1 << 24 : 0), 0, b.top.skin, b.side.skin), b.lamp);
    }

    /** The same colour on all sides, no picture. */
    int number(int c, int plant, int lamp) { return number(new Key(c, plant, c & 0xFFFFFF | 1 << 24, 0, null, null), lamp); }

    private int number(Key k, int lamp) {
        Integer n = numbers.get(k);
        return n != null ? n : add(k, lamp);
    }

    private synchronized int add(Key k, int lamp) {
        Integer known = numbers.get(k);
        if (known != null) return known;
        if (count == MOST) return MOST - 1;    // never seen: a view has some thousand
        int n = count;
        table[n] = k.colour;
        lamps[n] = lamp;
        plants[n] = k.plant;
        int f = n * FACE;
        faces[f] = k.side;
        if (k.top != null) { faces[f + 1] = k.top.at; faces[f + 2] = k.top.size; faces[f + 3] = k.top.word(); }
        if (k.round != null) { faces[f + 4] = k.round.at; faces[f + 5] = k.round.size; faces[f + 6] = k.round.word(); }
        faces[f + 7] = k.bare;
        count = n + 1;
        numbers.put(k, n);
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
        if (s.is(Blocks.WATER) || s.is(Blocks.ICE)) return new Block_(Face.WHITE, Face.WHITE, 3, WATER, 0, 0);     // loaded ice is as clear and as dark over deep water
        int tint = 0, kind = s.getBlock() instanceof LeavesBlock ? LEAVES : s.is(Blocks.GRASS_BLOCK) ? GRASS : s.is(BlockTags.ICE) ? ICE : plant(id) != 0 ? PLANT : 0, level = net.vulkanmod.halcyon.material.Materials.light(s);
        float glow = 1;
        int turns = 0;
        Face top, side;
        try {
            var model = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(s);
            List<BakedQuad> up = quads(model, s, Direction.UP), round = quads(model, s, Direction.NORTH);
            top = face(up, model.getParticleIcon(), kind == LEAVES);
            side = round.isEmpty() ? top : face(round, model.getParticleIcon(), kind == LEAVES);
            TextureAtlasSprite sprite = up.isEmpty() ? model.getParticleIcon() : up.getFirst().getSprite();
            PbrAtlas.Glow g = level == 0 ? null : PbrAtlas.glow(sprite.contents().name());
            if (g != null) glow = (float) Math.sqrt(g.squares() / (sprite.contents().width() * (float) sprite.contents().height()));
            if (top.dyed[0] + top.dyed[1] + top.dyed[2] + side.dyed[0] + side.dyed[1] + side.dyed[2] > 0) {
                if (top.tinted()) turns = through(plant.applyAsInt(id), top.dyed.clone());
                int own = Minecraft.getInstance().getBlockColors().getColor(s, ASK, BlockPos.ZERO, 0) & 0xFFFFFF;
                if (own == ASK_GRASS) tint = 1;
                else if (own == ASK_FOLIAGE) tint = 2;
                else if (own == ASK_WATER) tint = 3;
                else { top = top.fixed(own); side = side.fixed(own); }
            }
        } catch (RuntimeException e) {         // a model that wants a real world: the map's colour will do
            int m = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
            top = side = new Face(new float[]{linear(m >> 16 & 255), linear(m >> 8 & 255), linear(m & 255)}, new float[3], null, false);
        }
        if (level > 0) kind |= Math.clamp(Math.round(level * glow), 1, 15) << 4;
        return new Block_(top, side, tint, kind, level == 0 ? 0 : LampColour.of(s) | level << 24, turns);
    }

    private static List<BakedQuad> quads(BakedModel model, BlockState s, Direction d) {
        var q = model.getQuads(s, d, RandomSource.create(42));
        return q.isEmpty() ? model.getQuads(s, null, RandomSource.create(42)) : q;
    }

    /** The colour of the first picture on a side of a block; a tinted one over it (grass hanging over the edge) counts as far as it covers. */
    private Face face(List<BakedQuad> quads, TextureAtlasSprite otherwise, boolean leaves) {
        Skin k = skin(quads.isEmpty() ? otherwise : quads.getFirst().getSprite());
        boolean tinted = !quads.isEmpty() && quads.getFirst().isTinted();
        float[] own = new float[3], dyed = new float[3];
        for (int i = 0; i < 3; i++) (tinted ? dyed : own)[i] = k.mean[i] * (leaves ? k.filled * k.filled : 1);       // light that falls through a hole is lost inside the crown
        if (!tinted && quads.size() > 1 && quads.get(1).isTinted() && quads.get(1).getDirection() == quads.getFirst().getDirection()) {
            Skin over = skin(quads.get(1).getSprite());
            for (int i = 0; i < 3; i++) { own[i] *= 1 - over.filled; dyed[i] = over.mean[i] * over.filled; }
        }
        return new Face(own, dyed, k, tinted);
    }

    private Skin skin(TextureAtlasSprite sprite) { return skins.computeIfAbsent(sprite.contents().name(), n -> skinOf(sprite)); }

    /** Mean colour in linear light of what is not a hole, and how much that is. */
    private static Skin skinOf(TextureAtlasSprite sprite) {
        var image = sprite.contents().originalImage;
        int w = sprite.contents().width(), h = Math.min(sprite.contents().height(), image.getHeight());
        double r = 0, g = 0, b = 0, a = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int p = image.getPixelRGBA(x, y), alpha = p >>> 24;
            r += alpha * linear(p & 255); g += alpha * linear(p >> 8 & 255); b += alpha * linear(p >> 16 & 255); a += alpha;
        }
        float[] mean = a == 0 ? new float[3] : new float[]{(float) (r / a), (float) (g / a), (float) (b / a)};
        return new Skin(sprite.getX() | sprite.getY() << 16, w | h << 16, mean, (float) (a / (255.0 * w * h)));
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
