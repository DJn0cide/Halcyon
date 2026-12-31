package net.vulkanmod.halcyon.rt;

/** The player's choices for clouds and haze (docs/plans/V2/clouds.md, "Settings"). HIGH is what both were made and measured with. */
public final class SkyQuality {
    /** Rain leaves the ground wet: darker, smoother, puddles (RainPass.soak). */
    public static boolean wetGround = true;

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

    /**
     * How large the clouds' picture is, per side, of the picture they are laid over (the rain's curtains and far fog are in it too). One ray for four of its pixels a
     * frame, on Ultra one each: so at half size a ray stands for 4 x 4 pixels of the screen, at full size for 2 x 2.
     */
    public enum CloudRes {
        HALF(1, 2), THREE_QUARTERS(3, 4), FULL(1, 1);

        private final int times, of;

        CloudRes(int times, int of) { this.times = times; this.of = of; }

        /** The clouds' picture's pixels along a side of the other picture's {@code side}. */
        int of(int side) { return (side * times + of - 1) / of; }

        /** Pixels of the other picture for one of the clouds'. */
        float per() { return (float) of / times; }

        /** The name in any case; anything else gives the default. */
        public static CloudRes parse(String s) {
            for (CloudRes r : values()) if (r.name().equalsIgnoreCase(s)) return r;
            return THREE_QUARTERS;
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

    /** Fog, and the shadows and the light of lamps in the air close by (docs/plans/V2/fog.md). */
    public enum Fog {
        OFF(0, false, false),
        /** Fog without shadows of trees and houses in it. */
        LOW(8, false, false),
        HIGH(14, true, false),
        /** All cells of the near grid cast their rays every frame, not a quarter of them. */
        ULTRA(24, true, true);

        /** Places on the way through distant fog. */
        final int steps;
        final boolean near, every;

        Fog(int steps, boolean near, boolean every) { this.steps = steps; this.near = near; this.every = every; }

        public static Fog parse(String s) {
            for (Fog f : values()) if (f.name().equalsIgnoreCase(s)) return f;
            return HIGH;
        }
    }

    /** The rain and snow falling around the camera (precip.comp). */
    public enum Precipitation {
        LOW(2, false), HIGH(4, true);

        /** Layers of falling drops at rising distances. */
        final int layers;

        /** Mist splashing off what the rain hits, and drifting snow in a strong wind. */
        public final boolean splash;

        Precipitation(int layers, boolean splash) { this.layers = layers; this.splash = splash; }

        public static Precipitation parse(String s) {
            for (Precipitation p : values()) if (p.name().equalsIgnoreCase(s)) return p;
            return HIGH;
        }
    }

    /** How much smoke hangs in the Nether (docs/plans/V2/nether.md). */
    public enum NetherSmoke {
        OFF(0), LIGHT(0.45f), NORMAL(1), THICK(1.8f);

        final float amount;

        NetherSmoke(float amount) { this.amount = amount; }

        public static NetherSmoke parse(String s) {
            for (NetherSmoke n : values()) if (n.name().equalsIgnoreCase(s)) return n;
            return NORMAL;
        }
    }

    public static volatile NetherSmoke smoke = NetherSmoke.parse(System.getProperty("halcyon.netherSmoke"));
    public static volatile Precipitation precipitation = Precipitation.parse(System.getProperty("halcyon.precipitation"));
    public static volatile Clouds clouds = Clouds.parse(System.getProperty("halcyon.cloudQuality"));
    public static volatile CloudRes cloudRes = CloudRes.parse(System.getProperty("halcyon.cloudResolution"));
    public static volatile Haze haze = Haze.parse(System.getProperty("halcyon.hazeQuality"));
    public static volatile Fog fog = Fog.parse(System.getProperty("halcyon.fog"));

    private SkyQuality() {}
}
