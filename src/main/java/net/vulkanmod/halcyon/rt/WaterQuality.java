package net.vulkanmod.halcyon.rt;

/** The player's choices for water (page Water; docs/plans/V2/water.md). */
public final class WaterQuality {
    public enum Waves {
        /** Only the small waves that shade it: the surface itself stays flat. */
        FLAT(256, 2, 24), LOW(256, 2, 40), HIGH(512, 1, 64), ULTRA(1024, 1, 96);

        /** Side of each of the four maps of the sea in points, how much wider than HIGH's they lie, and the most looks of a ray. */
        final int points, spacing, steps;

        Waves(int points, int spacing, int steps) { this.points = points; this.spacing = spacing; this.steps = steps; }

        /** The name in any case; anything else gives the default. */
        public static Waves parse(String s) {
            for (Waves w : values()) if (w.name().equalsIgnoreCase(s)) return w;
            return HIGH;
        }
    }

    public static volatile Waves waves = Waves.parse(System.getProperty("halcyon.waves", "high"));

    /** Do waves of 0.75 to 12 blocks stand out of the water? The long ones do in any case ({@link Waves}). */
    public enum Relief {
        /** They only shade it. */
        OFF,
        /** They hide one another as they should, but the surface stays where it is: at its edges and where things stand in it one sees that. */
        PARALLAX,
        /** Rays meet them. Only where the sea is deep enough for waves; elsewhere as PARALLAX. */
        DISPLACEMENT;

        /** The name in any case; anything else gives the default. */
        public static Relief parse(String s) {
            for (Relief r : values()) if (r.name().equalsIgnoreCase(s)) return r;
            return DISPLACEMENT;
        }
    }

    public static volatile Relief relief = Relief.parse(System.getProperty("halcyon.waterRelief"));

    /** What swims, wades and falls in pushes the water around the eye; how finely that is worked out, in points a side. */
    public enum Ripples {
        OFF(0), LOW(256), HIGH(512), ULTRA(1024);

        final int points;

        Ripples(int points) { this.points = points; }

        /** The name in any case; anything else gives the default. */
        public static Ripples parse(String s) {
            for (Ripples r : values()) if (r.name().equalsIgnoreCase(s)) return r;
            return HIGH;
        }
    }

    public static volatile Ripples ripples = Ripples.parse(System.getProperty("halcyon.ripples", "high"));
    /** Blocks from the eye they reach. */
    public static volatile int rippleDistance = rippleDistance(Integer.getInteger("halcyon.rippleDistance", 32));

    public static int rippleDistance(int blocks) { return blocks <= 16 ? 16 : blocks <= 32 ? 32 : 64; }

    /** The waves gather and spread the sun's light in the water. */
    public static volatile boolean light = !"false".equals(System.getProperty("halcyon.waterLight"));
    /** An eye in water sees the sun's light fall through it in shafts, and lamps' around them. */
    public static volatile boolean shafts = !"false".equals(System.getProperty("halcyon.waterShafts"));

    private WaterQuality() {}
}
