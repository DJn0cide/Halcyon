package net.vulkanmod.halcyon.material;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.SporeBlossomBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.vulkanmod.halcyon.rt.RtSupport;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The material table and the block state to row lookup (docs/plans/M2/design.md). Rows are deduplicated, so the
 * table stays a few dozen entries however many block states a modpack adds. A vertex stores the row number in
 * the low 16 bits of its material word; the high 16 bits are spare. Row 0 is {@link Material#DEFAULT}.
 *
 * <p>Properties are guessed from block class, registry name and light emission until resource-pack material data
 * (LabPBR) is read, so modded blocks get sensible defaults. Called from the chunk builder threads.
 */
public final class Materials {
    public static final int MAX_ROWS = 1 << 16;

    /** Debug (-Dhalcyon.rt.bakedShading=true): keep baked AO, face shade and flipped water faces with rays on, to compare. */
    private static final boolean FORCE_BAKED = Boolean.getBoolean("halcyon.rt.bakedShading");

    private static final ConcurrentHashMap<Material, Integer> ROW_OF = new ConcurrentHashMap<>();
    private static final List<Material> ROWS = new ArrayList<>();
    private static final ConcurrentHashMap<BlockState, Integer> BLOCKS = new ConcurrentHashMap<>();

    /** Water: absorbs red fastest. Placeholder numbers (per block, 0..255 for 0..1); tuned in M3 with the reference. */
    public static final Material WATER = new Material(5, 0, 0, Material.Medium.WATER, pack(100, 20, 8), 0, 0, 0, 0);
    public static final Material GLASS = new Material(5, 0, 0, Material.Medium.GLASS, pack(6, 6, 6), 0, 0, 0, 0);

    /** The shell of a slime block: clear jelly that bends light; its green comes from the texture on the way in and a little from the depth. */
    private static final Material SLIME = new Material(10, 0, 0, Material.Medium.SLIME, pack(45, 12, 50), 0, 0, 0, 0);
    /** The cube inside it: solid, a little shiny. */
    private static final Material SLIME_CORE = new Material(110, 0, 0, Material.Medium.NONE, 0, 0, 0, 0, 0);

    static {
        row(Material.DEFAULT);
        for (int level = 1; level < 16; level++) row(Material.DEFAULT.withEmission(level));   // row = level: how a mob or an item glows (EntityCapture)
    }

    private Materials() {}

    private static int pack(int r, int g, int b) {
        return r << 16 | g << 8 | b;
    }

    /** The table row for a material, adding it when new. */
    public static int row(Material m) {
        Integer known = ROW_OF.get(m);
        if (known != null) return known;
        synchronized (ROWS) {
            known = ROW_OF.get(m);
            if (known != null) return known;
            if (ROWS.size() >= MAX_ROWS) return 0;
            int row = ROWS.size();
            ROWS.add(m);
            if (m.medium() == Material.Medium.GLASS) {
                var more = (java.util.BitSet) glass.clone();
                more.set(row);
                glass = more;
            }
            ROW_OF.put(m, row);
            return row;
        }
    }

    /** The rows of glass; never changed, only replaced. */
    private static volatile java.util.BitSet glass = new java.util.BitSet();
    /** Is a vertex with this word one of plain or stained glass? */
    public static boolean isGlass(int word) { return glass.get(word & 0xFFFF); }

    public static Material material(int row) {
        synchronized (ROWS) {
            return row >= 0 && row < ROWS.size() ? ROWS.get(row) : Material.DEFAULT;
        }
    }

    public static int rowCount() {
        synchronized (ROWS) {
            return ROWS.size();
        }
    }

    /** Vertex word bits above the row: this vertex sways; the block's foot (its lowest vertices) stays still; it bends as a plant does, not as leaves do. */
    public static final int SWAY = 1 << 16, FOOT = 1 << 17, STEM = 1 << 18;

    private static int swayBits(BlockState state) {
        var block = state.getBlock();
        if (block instanceof LeavesBlock || state.is(BlockTags.LEAVES) || block instanceof VineBlock) return SWAY;
        if (!(block instanceof BushBlock) || BuiltInRegistries.BLOCK.getKey(block).getPath().contains("lily_pad")) return 0;
        // the upper half of a two-block plant moves as a whole, so it stays joined to the top of the lower half
        boolean upper = block instanceof net.minecraft.world.level.block.DoublePlantBlock
                && state.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        return STEM | (upper ? SWAY : SWAY | FOOT);
    }

    /** The material word written into a vertex for a block (table row in bits 0..15, sway bits above). */
    public static int wordForBlock(BlockState state) {
        Integer cached = BLOCKS.get(state);
        if (cached != null) return cached;
        int word = row(classify(state)) | swayBits(state);
        BLOCKS.put(state, word);
        return word;
    }

    /** The word for the solid cube inside a block with a clear shell (slime): the quads no neighbour can hide. -1: this block has none. */
    public static int wordForCore(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.SlimeBlock ? row(SLIME_CORE.withEmission(light(state))) : -1;
    }

    /** The word for the fluid part of a block (water gets its own medium; lava is a plain emitter). */
    public static int wordForFluid(BlockState state, FluidState fluid) {
        if (fluid.is(FluidTags.WATER)) return row(WATER);
        return row(Material.DEFAULT.withEmission(light(state)));
    }

    /**
     * True when chunk meshes carry baked ambient occlusion and face shade: only without ray tracing. With rays the
     * lighting is computed per pixel, and baked darkening would count twice.
     */
    public static boolean bakedShading() {
        return FORCE_BAKED || !RtSupport.enabled();
    }

    /**
     * The colour of the light a glowing block casts, packed 0xRRGGBB (docs/plans/M3/lights.md). Chosen by name; blocks the
     * list does not know give a warm white. What a camera sees on the block itself is its texture, not this.
     */
    public static int emissionColour(BlockState state) {
        String p = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (p.contains("soul")) return 0x4DB3FF;
        if (p.contains("redstone") || p.contains("powered_rail")) return 0xFF2619;
        if (p.contains("sea_lantern") || p.contains("conduit")) return 0xB3F2FF;
        if (p.contains("amethyst") || p.contains("crying_obsidian") || p.contains("portal") || p.contains("end_gateway")) return 0xB366FF;
        if (p.contains("verdant")) return 0x80FF80;
        if (p.contains("pearlescent")) return 0xFF99E6;
        if (p.contains("glowstone") || p.contains("ochre") || p.contains("end_rod") || p.contains("beacon")) return 0xFFD173;
        if (p.contains("candle") || p.contains("torch") || p.contains("lantern") || p.contains("campfire") || p.contains("fire")
                || p.contains("lava") || p.contains("magma") || p.contains("shroomlight")) return 0xFF8C33;
        return 0xFFD99A;
    }

    /** Plants thin enough for sunlight to come through from behind (FLAG_FOLIAGE; leaves have their own branch). */
    private static boolean isPlant(BlockState state) {
        var block = state.getBlock();
        if (block instanceof BushBlock || block instanceof VineBlock) return true;
        // kelp and the hanging and climbing vines; sugar cane, bamboo, glow lichen, dripleaf, hanging roots, spore blossom
        return block instanceof GrowingPlantBlock || block instanceof SugarCaneBlock || block instanceof BambooStalkBlock
                || block instanceof BambooSaplingBlock || block instanceof GlowLichenBlock || block instanceof BigDripleafBlock
                || block instanceof BigDripleafStemBlock || block instanceof HangingRootsBlock || block instanceof SporeBlossomBlock;
    }

    /** Packed and blue ice: solid blocks to the game, frosted glass to the rays. The faces beside them must be there, and light goes through as through leaves. */
    public static boolean packedIce(BlockState state) {
        return state.is(net.minecraft.world.level.block.Blocks.PACKED_ICE) || state.is(net.minecraft.world.level.block.Blocks.BLUE_ICE);
    }

    private static Material classify(BlockState state) {
        var block = state.getBlock();
        int emission = light(state);
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();

        if (block instanceof LeavesBlock || state.is(BlockTags.LEAVES))
            return new Material(255, 0, emission, Material.Medium.NONE, 0,
                    Material.FLAG_FOLIAGE | Material.FLAG_LEAVES, 0, 0, 0);
        if (isPlant(state))
            return new Material(255, 0, emission, Material.Medium.NONE, 0, Material.FLAG_FOLIAGE, 0, 0, 0);
        if (block instanceof net.minecraft.world.level.block.SlimeBlock)
            return SLIME.withEmission(emission);
        if (path.contains("glass"))
            return GLASS.withEmission(emission);
        if (path.equals("ice") || path.equals("frosted_ice") || packedIce(state))   // what is seen through it is blurred, the denser the ice the more; its surface stays smooth
            return new Material(path.equals("packed_ice") ? 38 : 10, 0, emission, Material.Medium.ICE, pack(10, 4, 2),
                    (path.equals("packed_ice") ? 3 : path.equals("blue_ice") ? 4 : 1) << Material.FROST_SHIFT, 0, 0, 0);
        if (path.equals("iron_block") || path.equals("gold_block") || path.equals("netherite_block")
                || (path.contains("copper") && !path.contains("ore") && !path.contains("raw_"))
                || path.equals("iron_door") || path.equals("iron_trapdoor") || path.equals("anvil") || path.equals("chain"))
            return new Material(path.contains("oxidized") || path.contains("weathered") ? 140 : 64, 1, emission,
                    Material.Medium.NONE, 0, 0, 0, 0, 0);
        if (path.contains("polished") || path.startsWith("smooth_") || path.contains("quartz") || path.contains("glazed_terracotta")
                || path.equals("obsidian") || path.equals("crying_obsidian") || path.contains("prismarine_bricks") || path.equals("dark_prismarine"))
            return new Material(path.contains("obsidian") ? 30 : 77, 0, emission, Material.Medium.NONE, 0, 0, 0, 0, 0);
        return emission == 0 ? Material.DEFAULT : Material.DEFAULT.withEmission(emission);
    }

    /** The light level of an item: that of the block it places, 0 for anything else. */
    public static int light(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem b ? light(b.getBlock().defaultBlockState()) : 0;
    }

    private static final java.util.concurrent.ConcurrentHashMap<net.minecraft.world.level.block.Block, Boolean> DARK = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The light level a block glows and shines with. The game's own, except for mushrooms: it gives brown ones level 1, only so they show up in the dark,
     * which the rays turned into glowing caps. Mushrooms made to glow (the name says so) and shroomlights keep their light.
     */
    public static int light(BlockState state) {
        int level = state.getLightEmission();
        return level > 0 && DARK.computeIfAbsent(state.getBlock(), b -> {
            String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
            return path.contains("mushroom") && !path.contains("glow");
        }) ? 0 : level;
    }
}
