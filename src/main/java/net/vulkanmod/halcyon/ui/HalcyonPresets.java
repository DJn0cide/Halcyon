package net.vulkanmod.halcyon.ui;

import java.util.EnumMap;
import java.util.Map;

/**
 * Presets of the Halcyon settings (Low, Medium, High, Ultra). A preset is a table of option values; the screen shows
 * "Custom" as soon as the current values match none of them. Pure data and one function, so it is unit tested.
 *
 * <p>At the end of M2 no graphics option exists (only the Debug page), so no preset table has entries and the screen
 * hides the selector. Each milestone that adds an option adds its value to all four tables here.
 */
public final class HalcyonPresets {
    public enum Preset { LOW, MEDIUM, HIGH, ULTRA, CUSTOM }

    private static final Map<Preset, Map<String, Object>> TABLES = new EnumMap<>(Preset.class);

    static {
        for (Preset p : Preset.values()) if (p != Preset.CUSTOM) TABLES.put(p, new java.util.HashMap<>());
    }

    private HalcyonPresets() {}

    /** True when at least one option is driven by presets; the selector is hidden otherwise. */
    public static boolean any() {
        return !TABLES.get(Preset.HIGH).isEmpty();
    }

    /** The preset whose table equals the given values for every option the tables list; CUSTOM when none does. */
    public static Preset match(Map<String, Object> values) {
        return match(TABLES, values);
    }

    static Preset match(Map<Preset, Map<String, Object>> tables, Map<String, Object> values) {
        for (Preset p : Preset.values()) {
            if (p == Preset.CUSTOM) continue;
            Map<String, Object> t = tables.get(p);
            if (t == null || t.isEmpty()) continue;
            boolean same = true;
            for (var e : t.entrySet()) if (!e.getValue().equals(values.get(e.getKey()))) { same = false; break; }
            if (same) return p;
        }
        return Preset.CUSTOM;
    }

    /** The values a preset sets; empty for CUSTOM. */
    public static Map<String, Object> table(Preset p) {
        Map<String, Object> t = TABLES.get(p);
        return t == null ? Map.of() : Map.copyOf(t);
    }
}
