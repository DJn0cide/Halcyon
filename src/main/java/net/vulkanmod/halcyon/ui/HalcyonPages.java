package net.vulkanmod.halcyon.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.vulkanmod.config.gui.OptionBlock;
import net.vulkanmod.config.option.CyclingOption;
import net.vulkanmod.config.option.Option;
import net.vulkanmod.config.option.OptionPage;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.halcyon.rt.PrimaryPass;
import net.vulkanmod.halcyon.rt.RtSupport;

import java.util.ArrayList;
import java.util.List;

/**
 * The pages of Halcyon's settings screen, one per category. A category with no option is not listed, and with no
 * category the Halcyon button in the video settings is not shown (CLAUDE.md, "Settings screen"). At the end of M2
 * only Debug exists, and only while the ray tracing frame work runs (-PhalcyonAccel).
 *
 * <p>Every option can be greyed out with a reason taken from what the driver reports (never from a GPU name list),
 * and every tooltip carries a measured cost level (see {@link Cost}). Docs: docs/plans/M2/settings.md.
 */
public final class HalcyonPages {
    /** Measured 2026-12-19, forest, 2560x1440: primary pass GPU +0.12 ms (albedo) / +0.09 ms (depthdiff) against view "off". */
    static final double VIEW_COST_MS = 0.12;

    private HalcyonPages() {}

    /** Why the ray tracing options cannot be used, or null when they can. */
    static String unavailable() {
        return RtSupport.enabled() ? null : "Needs ray queries: " + RtSupport.problem();
    }

    public static List<OptionPage> pages() {
        List<OptionPage> pages = new ArrayList<>();
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Debug", debug()));
        return pages;
    }

    public static boolean available() {
        return !pages().isEmpty();
    }

    private static OptionBlock[] debug() {
        CyclingOption<String> view = new CyclingOption<>(Component.literal("Debug view"), PrimaryPass.VIEWS.clone(),
                v -> PrimaryPass.debugView = PrimaryPass.parseView(v), () -> PrimaryPass.VIEWS[PrimaryPass.debugView]);
        view.setTranslator(Component::literal);
        view.setTooltip(tooltip("Replaces the picture with one of the ray tracing pass's own images: albedo, normal, depth, "
                + "material, kind, motion, depthdiff (how the rays and the raster agree), solid, instance or rasterz. "
                + "For checking the renderer, not for playing. Shown once this screen is closed.", VIEW_COST_MS, "measured, forest, 1440p"));
        grey(view, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{view})};
    }

    private static void grey(Option<?> option, String reason) {
        if (reason != null) option.setDisabled(reason);
    }

    /** Description, then a coloured, written-out cost line, then the reason when the option is greyed. */
    static Component tooltip(String text, double ms, String how) {
        MutableComponent c = Component.literal(text);
        c.append(Component.literal("\n" + Cost.describe(ms, how)).withStyle(Cost.colour(ms)));
        return c;
    }
}
