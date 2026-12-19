package net.vulkanmod.halcyon.ui;

import net.minecraft.ChatFormatting;

/**
 * How much a setting costs on the GPU, as the settings screen's tooltips say it (CLAUDE.md, "Settings screen").
 * Levels come from measured milliseconds per frame at 1440p, never from a guess. Colour is never the only signal:
 * the level and the direction are always written out too (green gains, red costs, grey negligible).
 */
public enum Cost {
    NEGLIGIBLE("Negligible", 0.2),
    LOW("Low", 0.5),
    MEDIUM("Medium", 1.5),
    HIGH("High", 3.0),
    EXTREME("Extreme", Double.POSITIVE_INFINITY);

    public final String label;
    /** Upper bound of the level in ms per frame (exclusive). */
    public final double below;

    Cost(String label, double below) {
        this.label = label;
        this.below = below;
    }

    /** The level of a measured change in frame time, in ms; the sign is the direction (negative = faster). */
    public static Cost of(double ms) {
        double a = Math.abs(ms);
        for (Cost c : values()) if (a < c.below) return c;
        return EXTREME;
    }

    /** Green when the setting gains time, red when it costs, grey when negligible. */
    public static ChatFormatting colour(double ms) {
        if (of(ms) == NEGLIGIBLE) return ChatFormatting.GRAY;
        return ms < 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
    }

    /** "Cost: Low (+0.31 ms, measured)" / "Gain: Medium (-0.80 ms, measured)" / "Cost: Negligible (+0.05 ms, measured)". */
    public static String describe(double ms, String how) {
        Cost c = of(ms);
        String word = c == NEGLIGIBLE ? "Cost" : ms < 0 ? "Gain" : "Cost";
        return String.format(java.util.Locale.ROOT, "%s: %s (%+.2f ms, %s)", word, c.label, ms, how);
    }
}
