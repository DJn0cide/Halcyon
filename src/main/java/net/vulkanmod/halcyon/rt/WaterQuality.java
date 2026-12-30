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

    private WaterQuality() {}
}
