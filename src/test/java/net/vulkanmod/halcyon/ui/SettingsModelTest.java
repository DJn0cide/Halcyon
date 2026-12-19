package net.vulkanmod.halcyon.ui;

import net.minecraft.ChatFormatting;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import static net.vulkanmod.halcyon.ui.HalcyonPresets.Preset.*;
import static org.junit.jupiter.api.Assertions.*;

class SettingsModelTest {
    @Test
    void levelsFollowTheMeasuredBands() {
        assertEquals(Cost.NEGLIGIBLE, Cost.of(0.19));
        assertEquals(Cost.LOW, Cost.of(0.2));
        assertEquals(Cost.LOW, Cost.of(0.49));
        assertEquals(Cost.MEDIUM, Cost.of(0.5));
        assertEquals(Cost.MEDIUM, Cost.of(1.49));
        assertEquals(Cost.HIGH, Cost.of(1.5));
        assertEquals(Cost.HIGH, Cost.of(2.99));
        assertEquals(Cost.EXTREME, Cost.of(3.0));
        assertEquals(Cost.MEDIUM, Cost.of(-0.8));   // a gain is levelled by its size
    }

    @Test
    void colourAndWordsAgree() {
        assertEquals(ChatFormatting.RED, Cost.colour(0.7));
        assertEquals(ChatFormatting.GREEN, Cost.colour(-0.7));
        assertEquals(ChatFormatting.GRAY, Cost.colour(0.05));
        assertEquals("Cost: Medium (+0.70 ms, measured)", Cost.describe(0.7, "measured"));
        assertEquals("Gain: Medium (-0.70 ms, measured)", Cost.describe(-0.7, "measured"));
        assertEquals("Cost: Negligible (+0.05 ms, measured)", Cost.describe(0.05, "measured"));
    }

    @Test
    void noPresetOptionsMeansNoSelector() {
        assertFalse(HalcyonPresets.any());
        assertEquals(CUSTOM, HalcyonPresets.match(Map.of()));
    }

    @Test
    void presetMatchesOnlyWhenEveryListedOptionAgrees() {
        Map<HalcyonPresets.Preset, Map<String, Object>> t = new EnumMap<>(HalcyonPresets.Preset.class);
        t.put(LOW, Map.of("bounces", 1, "shadows", false));
        t.put(HIGH, Map.of("bounces", 2, "shadows", true));
        Map<String, Object> v = new HashMap<>(Map.of("bounces", 2, "shadows", true));
        assertEquals(HIGH, HalcyonPresets.match(t, v));
        v.put("shadows", false);   // any change makes it Custom
        assertEquals(CUSTOM, HalcyonPresets.match(t, v));
        v.put("bounces", 1);
        assertEquals(LOW, HalcyonPresets.match(t, v));
    }
}
