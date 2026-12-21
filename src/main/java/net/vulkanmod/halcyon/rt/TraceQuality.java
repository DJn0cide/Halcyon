package net.vulkanmod.halcyon.rt;

/** Settings that trade picture quality for trace time (Performance page; off is the full picture). */
public final class TraceQuality {
    /** The bounce ray stops at 48 blocks; what lies beyond counts as sky. */
    public static volatile boolean shortBounce = Boolean.getBoolean("halcyon.rt.shortBounce");
    /** The bounce ray treats leaves and other cutouts beyond 10 blocks as solid. */
    public static volatile boolean solidFarLeaves = Boolean.getBoolean("halcyon.rt.solidFarLeaves");

    /** How many times wider the sun's disc is for a sun ray that passes through a plant or leaves: light scattered on the way. 1 is off. */
    public static volatile float sunScatter = Float.parseFloat(System.getProperty("halcyon.rt.sunScatter", "2"));

    private TraceQuality() {}
}
