package net.vulkanmod.halcyon.rt;

/** The player's choices for clouds and haze (docs/plans/V2/clouds.md, "Settings"). HIGH is what both were made and measured with. */
public final class SkyQuality {
    public enum Clouds {
        OFF(0, false, false), LOW(0.5f, false, false), MEDIUM(0.7f, false, true), HIGH(1, false, true),
        /** A ray for every pixel of the half-size picture. */
        ULTRA(1, true, true);

        /** Steps along a ray, of HIGH's. */
        final float steps;
        /** A ray a pixel instead of one for every four. */
        final boolean every;
        /** The way to a low sun is followed over two heights of the volume of light: without it tall clouds show faint stripes at sunset. */
        final boolean smooth;

        Clouds(float steps, boolean every, boolean smooth) { this.steps = steps; this.every = every; this.smooth = smooth; }

        /** The name in any case; anything else gives the default. */
        public static Clouds parse(String s) {
            for (Clouds c : values()) if (c.name().equalsIgnoreCase(s)) return c;
            return HIGH;
        }
    }

    public enum Haze {
        LOW(96, 54, 1), MEDIUM(128, 72, 2), HIGH(160, 90, 3), ULTRA(240, 135, 5);

        /** Directions of the picture the haze is worked out for, and places on each piece of the way where the sun is looked for. */
        final int wide, high, looks;

        Haze(int wide, int high, int looks) { this.wide = wide; this.high = high; this.looks = looks; }

        public static Haze parse(String s) {
            for (Haze h : values()) if (h.name().equalsIgnoreCase(s)) return h;
            return HIGH;
        }
    }

    public static volatile Clouds clouds = Clouds.parse(System.getProperty("halcyon.cloudQuality"));
    public static volatile Haze haze = Haze.parse(System.getProperty("halcyon.hazeQuality"));

    private SkyQuality() {}
}
