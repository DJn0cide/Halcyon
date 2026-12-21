package net.vulkanmod.halcyon.rt;

/** The quality presets of an upscaler: the render size is the display size divided by the factor per axis (FSR's ratios; docs/plans/M4/upscaler.md). */
public enum UpscaleQuality {
    NATIVE("Native", 1.0f), QUALITY("Quality", 1.5f), BALANCED("Balanced", 1.7f), PERFORMANCE("Performance", 2.0f),
    ULTRA_PERFORMANCE("Ultra Performance", 3.0f);

    public final String label;
    public final float factor;

    UpscaleQuality(String label, float factor) {
        this.label = label;
        this.factor = factor;
    }

    /** One axis of the render size for a display size (1440p at Quality: 1707x960). */
    public int size(int display) {
        return Math.max(1, Math.round(display / factor));
    }

    /** By label, enum name or a prefix of it, ignoring case and spaces; Quality when unknown. */
    public static UpscaleQuality parse(String s) {
        String t = s == null ? "" : s.replace(" ", "").replace("_", "").toLowerCase();
        for (UpscaleQuality q : values()) if (q.name().replace("_", "").toLowerCase().startsWith(t) && !t.isEmpty()) return q;
        return QUALITY;
    }
}
