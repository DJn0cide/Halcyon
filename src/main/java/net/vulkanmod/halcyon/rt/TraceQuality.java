package net.vulkanmod.halcyon.rt;

/** Settings that trade picture quality for trace time (Performance page; off is the full picture). */
public final class TraceQuality {
    /** The bounce ray stops at 48 blocks; what lies beyond counts as sky. */
    public static volatile boolean shortBounce = Boolean.getBoolean("halcyon.rt.shortBounce");
    /** The bounce ray treats leaves and other cutouts beyond 10 blocks as solid. */
    public static volatile boolean solidFarLeaves = Boolean.getBoolean("halcyon.rt.solidFarLeaves");

    /** The share of sunlight that gets through a layer of leaves or a plant when the setting is on. */
    public static final float LEAF_SHARE = 1f / 3f;
    /** The share in use, in the leaf's hue. 0 (the setting off): leaves and plants cast solid shadows. */
    public static volatile float leafLight = Float.parseFloat(System.getProperty("halcyon.rt.leafLight", Float.toString(LEAF_SHARE)));

    /** How many times wider the sun's disc is for light that has come through a leaf or plant (the second sun ray). */
    public static volatile float leafScatter = Float.parseFloat(System.getProperty("halcyon.rt.leafScatter", "8"));

    private TraceQuality() {}
}
