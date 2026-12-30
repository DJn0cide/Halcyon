package net.vulkanmod.halcyon.ui;

import net.minecraft.network.chat.Component;
import net.vulkanmod.config.option.CyclingOption;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OptionTextTest {
    /** "Real far land" came without a translator: the settings screen crashed as soon as its page was drawn (2026-12-30). */
    @Test void anOptionWithoutATranslatorShowsItsValue() {
        String[] value = {"When idle"};
        var o = new CyclingOption<>(Component.literal("Real far land"), new String[]{"Off", "When idle"}, v -> value[0] = v, () -> value[0]);
        assertEquals("When idle", o.getDisplayedValue().getString());
        o.setTranslator(v -> Component.literal(v + "!"));
        assertEquals("When idle!", o.getDisplayedValue().getString());
    }
}
