package net.vulkanmod.halcyon.rt;

/** Settings that trade picture quality for trace time (Performance page; off is the full picture). */
public final class TraceQuality {
    /** The bounce ray stops at 48 blocks; what lies beyond is sky above ground and nothing below it (GroundMap). */
    public static volatile boolean shortBounce = Boolean.getBoolean("halcyon.rt.shortBounce");
    /** The bounce ray treats leaves and other cutouts beyond 10 blocks as solid. */
    public static volatile boolean solidFarLeaves = Boolean.getBoolean("halcyon.rt.solidFarLeaves");

    /** Blocks per light level at which a lamp's light ends, so all end at the same brightness: a torch 34 blocks away, or 16 (setting "Lamp reach"). */
    public static final float REACH_FAR = 2.4f, REACH_NEAR = 1.14f;
    /** The reach in use; -Dhalcyon.rt.lightReach: any other, 0 = never ends. */
    public static volatile float lightReach = Float.parseFloat(System.getProperty("halcyon.rt.lightReach", Float.toString(REACH_FAR)));

    /** The share of sunlight that gets through a layer of leaves or a plant when the setting is on. */
    public static final float LEAF_SHARE = 1f / 4f;
    /** The share in use, in the leaf's hue. 0 (the setting off): leaves and plants cast solid shadows. */
    public static volatile float leafLight = Float.parseFloat(System.getProperty("halcyon.rt.leafLight", Float.toString(LEAF_SHARE)));

    /** How many times wider the sun's disc is for light that has come through a leaf or plant (the second sun ray). */
    public static volatile float leafScatter = Float.parseFloat(System.getProperty("halcyon.rt.leafScatter", "8"));

    /** Light where bounced rays land is kept in the world between frames (RadianceCache). */
    public static volatile boolean radianceCache = !"false".equals(System.getProperty("halcyon.rt.radianceCache"));

    /** Whether faces are drawn with depth now: the setting asks for it and the relief is not flattened to nothing. */
    public static boolean deepFaces() { return parallax > 0 && relief > 0; }

    /** Material, glow and normal maps of resource packs are used (PbrAtlas; after a change call PbrAtlas.switched). */
    public static volatile boolean pbrPacks = !"false".equals(System.getProperty("halcyon.rt.pbrPacks"));
    /** Their height maps give block faces real depth (relief.glsl): 0 off, 1 on, 2 with silhouettes (block edges follow the relief). */
    public static volatile int parallax = Integer.getInteger("halcyon.rt.parallax", 2);
    /** How strongly their normal maps bend the light and how deep their heights go: 1 as the pack made them, 0 flat. */
    public static volatile float relief = Float.parseFloat(System.getProperty("halcyon.rt.relief", "1"));

    /** The reach the rays use now. With the cache lamps have no limit (it carries what lies beyond), so the reference, which does without the cache, gets none. */
    static float reach() { return radianceCache && PrimaryPass.referenceView() ? 0 : lightReach; }

    private TraceQuality() {}
}
