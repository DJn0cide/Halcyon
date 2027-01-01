package net.vulkanmod.halcyon.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.vulkanmod.config.gui.OptionBlock;
import net.vulkanmod.config.option.CyclingOption;
import net.vulkanmod.config.option.Option;
import net.vulkanmod.config.option.OptionPage;
import net.vulkanmod.config.option.RangeOption;
import net.vulkanmod.config.option.SwitchOption;
import net.vulkanmod.halcyon.material.PbrAtlas;
import net.vulkanmod.halcyon.prof.Prof;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.halcyon.rt.ExposurePass;
import net.vulkanmod.halcyon.rt.FarQuality;
import net.vulkanmod.halcyon.rt.SkyQuality;
import net.vulkanmod.halcyon.rt.WaterQuality;
import net.vulkanmod.halcyon.rt.OffViewMobs;
import net.vulkanmod.halcyon.rt.SwayClock;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.halcyon.rt.PrimaryPass;
import net.vulkanmod.halcyon.rt.RtSupport;
import net.vulkanmod.halcyon.rt.DenoisePass;
import net.vulkanmod.halcyon.rt.FrameGen;
import net.vulkanmod.halcyon.rt.UpscalePass;
import net.vulkanmod.halcyon.rt.UpscaleQuality;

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
    /** Measured 2026-12-19, forest, 2560x1440, against view "off": image views +0.12 ms (albedo) / +0.09 ms (depthdiff), sunvis
     *  +0.4 ms, shaded +2.1 ms, reference +2.4 ms (the shading pass's own GPU span). The tooltip states the dearest one. */
    static final double VIEW_COST_MS = 2.4;
    /** Bilinear upscale + tonemap pass, GPU time per frame at 1440p output (filled from the 4.5a measurement). */
    static final double UPSCALE_COST_MS = 0.14;
    /** What a generated frame adds to the real one before it, coast, 1440p (debug/frame-generation/profile.md). */
    static final double FRAME_GEN_COST_MS = 1.4;
    /** A boat and a swimmer on a marsh, 1440p: the waves themselves 0.01, looking at them 0.03 (docs/plans/V2/water.md, step 5). */
    static final double RIPPLE_COST_MS = 0.05, WATER_RELIEF_COST_MS = 0.5, WATER_LIGHT_COST_MS = 0.1, WATER_SHAFTS_COST_MS = 0.1;

    /** The denoiser and the per-lobe light it needs from the shading pass (docs/plans/M5/denoiser.md). */
    static final double DENOISE_COST_MS = 1.1;

    /** Frame time added by 96 blocks of sway against off (docs/plans/M4/foliage.md). */
    static final double SWAY_COST_MS = 1.6;

    /** What the full setting costs over the cheaper one (docs/plans/M4/optimise.md). */
    static final double BOUNCE_COST_MS = 0.6, LEAVES_COST_MS = 0.5, LEAF_LIGHT_COST_MS = 0.3;

    /** Lamps that reach 34 blocks over 16 (docs/plans/M5/lights.md, debug/light-reach/profile.md). */
    static final double REACH_COST_MS = 0.1;

    /** The radiance cache on against off (docs/plans/M5/radiance-cache.md): a gain. */
    static final double CACHE_COST_MS = -0.1;

    /** Mobs out of view, full against off, with 135 of them behind the camera (docs/plans/M5/offview-mobs.md). */
    static final double MOBS_COST_MS = 0.1;

    /** Material maps of a resource pack, on against off (debug/pbr-packs/profile.md). */
    static final double PACKS_COST_MS = 0.04;

    /** Parallax with silhouettes against off (debug/parallax/profile.md). */
    static final double PARALLAX_COST_MS = 0.24;

    /** Far land to 4096 chunks against none, and big caverns below ground against none (docs/plans/M7/far-land.md, far-caves.md), far textures (debug/far-textures/profile.md). */
    static final double FAR_COST_MS = 1.22, FAR_CAVES_COST_MS = 0.42, FAR_TEXTURES_COST_MS = 0.32;

    /** Clouds, High against off, and haze, Ultra against High (debug/clouds/profile.md). */
    static final double CLOUDS_COST_MS = 0.87, HAZE_COST_MS = 0.06, FOG_COST_MS = 0.28, SMOKE_COST_MS = 0.9;

    /** Waves, High against none (debug/water-body/profile.md). */
    static final double WAVES_COST_MS = 0.6;

    private HalcyonPages() {}

    /** Why the ray tracing options cannot be used, or null when they can. */
    static String unavailable() {
        return RtSupport.enabled() ? null : "Needs ray queries: " + RtSupport.problem();
    }

    public static List<OptionPage> pages() {
        List<OptionPage> pages = new ArrayList<>();
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Picture", upscaling()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Post", post()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("World", world()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Far land", farLand()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Sky", sky()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Water", water()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Performance", performance()));
        if (AccelFrame.ENABLED) pages.add(new OptionPage("Debug", debug()));
        return pages;
    }

    public static boolean available() {
        return !pages().isEmpty();
    }

    private static OptionBlock[] upscaling() {
        // only what can run is offered; the tooltip says what the others need (FSR: AMD's runtime, supplied by the player)
        java.util.List<String> avail = new ArrayList<>();
        for (UpscalePass.Kind k : UpscalePass.Kind.values()) if (k.problem() == null) avail.add(k.label);
        String[] kinds = avail.toArray(new String[0]);
        String fsrNote = UpscalePass.Kind.FSR3.problem() == null ? "FSR is loaded from AMD's runtime (" + net.vulkanmod.halcyon.rt.UpscalePass.runtimeHint() + ")."
                : "FSR is unavailable: " + UpscalePass.Kind.FSR3.problem();
        if (UpscalePass.Kind.FSR3.problem() == null && UpscalePass.Kind.FSR4.problem() != null)
            fsrNote += " FSR 4.1 ML is unavailable here: " + UpscalePass.Kind.FSR4.problem();
        String dlss = UpscalePass.Kind.DLSS.problem();
        String dlssNote = " DLSS 4.5 is NVIDIA's (RTX cards), loaded from their files, which you supply" + (dlss == null ? " (" + UpscalePass.dlssHint() + ")." : ". It is unavailable: " + dlss + ".");
        CyclingOption<String> upscaler = new CyclingOption<>(Component.literal("Upscaler"), kinds,
                v -> { UpscalePass.kind = UpscalePass.Kind.parse(v); HalcyonSettings.save(); }, () -> UpscalePass.kind.label);
        upscaler.setTranslator(Component::literal);
        upscaler.setTooltip(tooltip("Renders the ray traced picture at a smaller size and scales it up to the window. Off draws at the "
                + "window size. Bilinear is a plain spatial scale-up that needs nothing else and is the floor the better upscalers "
                + "have to beat. FSR 3.1 is AMD's temporal upscaler (any ray tracing GPU); FSR 4.1 ML is its machine-learning upscaler (needs a card that runs the model, better quality, dearer). Both use jitter and motion vectors; Halcyon does not ship them, "
                + "you supply AMD's runtime. " + fsrNote + dlssNote + " Only the shaded debug view is scaled; the others are stretched as they are. "
                + "Cost: the scale-up and the tonemap pass are Negligible; the saving is the rays, about the pixel count ratio.",
                UPSCALE_COST_MS, "bilinear upscale + tonemap, measured, 1440p"));
        grey(upscaler, unavailable());
        String[] qs = new String[UpscaleQuality.values().length];
        for (int i = 0; i < qs.length; i++) qs[i] = UpscaleQuality.values()[i].label;
        CyclingOption<String> quality = new CyclingOption<>(Component.literal("Quality"), qs,
                v -> { UpscalePass.quality = UpscaleQuality.parse(v); HalcyonSettings.save(); }, () -> UpscalePass.quality.label);
        quality.setTranslator(Component::literal);
        quality.setTooltip(tooltip("How much smaller the picture is rendered: Native 1.0x, Quality 1.5x, Balanced 1.7x, Performance 2.0x, "
                + "Ultra Performance 3.0x per axis (at 1440p: 2560x1440, 1707x960, 1506x847, 1280x720, 853x480). "
                + "Cost: lower quality renders fewer pixels, so the ray tracing passes cost less; the upscale itself does not change.",
                UPSCALE_COST_MS, "bilinear upscale + tonemap, measured, 1440p"));
        grey(quality, unavailable());
        java.util.List<String> usable = new ArrayList<>();
        StringBuilder rest = new StringBuilder();
        for (DenoisePass.Kind k : DenoisePass.Kind.values()) {
            if (k.problem() == null) usable.add(k.label);
            else rest.append(' ').append(k.label).append(" is unavailable: ").append(k.problem()).append('.');
        }
        CyclingOption<String> denoiser = new CyclingOption<>(Component.literal("Denoiser"), usable.toArray(new String[0]),
                v -> { DenoisePass.kind = DenoisePass.Kind.parse(v); HalcyonSettings.save(); }, () -> DenoisePass.kind.label);
        denoiser.setTranslator(Component::literal);
        denoiser.setTooltip(tooltip("Turns the grainy ray traced light into a clean picture, by averaging over the last frames and over neighbouring "
                + "pixels of the same surface. Halcyon is the built-in one and runs on every ray tracing card. Off shows the raw light, one sample per "
                + "pixel: very noisy." + (DenoisePass.Kind.RAY_RECONSTRUCTION.problem() == null ? " DLSS Ray Reconstruction denoises and scales up in one go; it needs DLSS as the upscaler, otherwise Halcyon does the work." : "") + rest, DENOISE_COST_MS, "Halcyon against off, forest, FSR Quality, 1440p"));
        grey(denoiser, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{denoiser}), new OptionBlock("", new Option<?>[]{upscaler, quality}), new OptionBlock("", multiplier(frameGeneration()))};
    }

    /** Only where DLSS frame generation runs: no other kind makes more than one picture between two. */
    private static Option<?>[] multiplier(Option<?> frameGeneration) {
        if (FrameGen.Kind.DLSS.problem() != null) return new Option<?>[]{frameGeneration};
        String[] steps = new String[net.vulkanmod.halcyon.rt.DlssFrameGen.highestMultiplier() - 1];
        for (int i = 0; i < steps.length; i++) steps[i] = (i + 2) + "x";
        CyclingOption<String> o = new CyclingOption<>(Component.literal("Multiplier"), steps,
                v -> { FrameGen.multiplier = v.charAt(0) - '0'; HalcyonSettings.save(); }, () -> steps[Math.max(0, Math.min(steps.length, FrameGen.multiplier - 1) - 1)]);
        o.setTranslator(Component::literal);
        o.setTooltip(tooltip("How many pictures DLSS frame generation shows for each real one: 2x adds one, 4x adds three. Cards from the RTX 50 series offer more than 2x. "
                + "Go no higher than your screen can show: 60 real frames per second at 4x are 240. The other frame generators always make one.", 0.0, "not measured yet"));
        grey(o, unavailable());
        return new Option<?>[]{frameGeneration, o};
    }

    private static Option<?> frameGeneration() {
        List<String> usable = new ArrayList<>();
        StringBuilder rest = new StringBuilder();
        String last = null;
        for (FrameGen.Kind k : FrameGen.Kind.values()) {
            String why = k.problem();
            if (why == null) usable.add(k.label);
            else if (!why.equals(last)) rest.append(' ').append(k.label).append(" is unavailable: ").append(why).append('.');
            last = why;
        }
        CyclingOption<String> o = new CyclingOption<>(Component.literal("Frame generation"), usable.toArray(new String[0]),
                v -> { FrameGen.kind = FrameGen.Kind.parse(v); HalcyonSettings.save(); }, () -> usable.contains(FrameGen.kind.label) ? FrameGen.kind.label : FrameGen.Kind.OFF.label);
        o.setTranslator(Component::literal);
        o.setTooltip(tooltip("Shows one made-up picture between every two real ones, so movement looks about twice as smooth. The game itself does not get faster, and the mouse answers "
                + "a little later than without it: best from 60 real frames per second up, on a fast screen, with VSync off. FSR 3.1 runs on any ray tracing card; FSR 4 ML is the machine-learning one, "
                + "with cleaner edges (Radeon RX 9000); DLSS needs a GeForce RTX 40 or newer, turns NVIDIA Reflex on and VSync off while it runs, and has not been tested on a card yet. Works with any upscaler or none, and rests in menus. "
                + "F3 shows real and shown frames. AMD's files are yours to supply: " + FrameGen.hint() + "." + rest,
                FRAME_GEN_COST_MS, "per real frame, measured, 1440p"));
        grey(o, unavailable());
        return o;
    }

    private static OptionBlock[] post() {
        CyclingOption<String> mode = new CyclingOption<>(Component.literal("Exposure"), new String[]{"Automatic", "Manual"},
                v -> { ExposurePass.manual = "Manual".equals(v); HalcyonSettings.save(); }, () -> ExposurePass.manual ? "Manual" : "Automatic");
        mode.setTranslator(Component::literal);
        mode.setTooltip(tooltip("How bright the picture is developed. Automatic follows the scene like an eye: it brightens in caves and at "
                + "night (night still stays darker than day) and darkens in sunlight. Manual keeps one fixed brightness, set by the slider below. "
                + "Applies to the shaded view. Cost: the same in both modes.", 0.0, "exposure runs either way, measured 0.31 ms with the tone curve"));
        grey(mode, unavailable());
        RangeOption compensation = new RangeOption(Component.literal("Exposure compensation"), -12, 12, 1,
                i -> Component.literal(i == 0 ? "0 EV" : String.format(java.util.Locale.ROOT, "%+.2f EV", i / 4.0)),
                i -> { ExposurePass.compensation = i / 4f; HalcyonSettings.save(); }, () -> Math.max(-12, Math.min(12, Math.round(ExposurePass.compensation * 4))));
        compensation.setTooltip(tooltip("Makes the picture brighter (+) or darker (-). Each whole EV doubles or halves the light. In Automatic it is "
                + "added to what the scene asks for; in Manual it is the brightness itself. Cost: none.", 0.0, "one multiplication"));
        grey(compensation, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{mode, compensation})};
    }

    private static OptionBlock[] world() {
        CyclingOption<String> sway = new CyclingOption<>(Component.literal("Foliage sway"), new String[]{"Off", "32 blocks", "48 blocks", "96 blocks"},
                v -> { SwayClock.distance = "Off".equals(v) ? 0 : Integer.parseInt(v.substring(0, v.indexOf(' '))); HalcyonSettings.save(); },
                () -> SwayClock.distance == 0 ? "Off" : SwayClock.distance + " blocks");
        sway.setTranslator(Component::literal);
        sway.setTooltip(tooltip("Leaves, grass and plants move in the wind out to this distance from you, fading out towards the edge; their shadows "
                + "move with them. Farther foliage stands still. Cost grows with the distance.", SWAY_COST_MS, "forest, 1440p without upscaling, 96 blocks against off; 48 blocks 0.9"));
        grey(sway, unavailable());
        CyclingOption<String> packs = new CyclingOption<>(Component.literal("PBR resource packs"), new String[]{"On", "Off"},
                v -> {
                    boolean on = "On".equals(v);
                    if (on != TraceQuality.pbrPacks) { TraceQuality.pbrPacks = on; PbrAtlas.switched(); }
                    HalcyonSettings.save();
                }, () -> TraceQuality.pbrPacks ? "On" : "Off");
        packs.setTranslator(Component::literal);
        packs.setTooltip(tooltip("Uses the material maps of resource packs made for them (LabPBR): smoothness, metal, relief, and glow, which also sets the colour and "
                + "strength of the light a lamp casts. Off gives about 130 MB of video memory back and keeps the pack's ordinary textures. "
                + "Does nothing without such a pack.", PACKS_COST_MS, "on against off, forest, FSR Quality"));
        grey(packs, unavailable());
        CyclingOption<String> parallax = new CyclingOption<>(Component.literal("Parallax"), new String[]{"Off", "On", "On with silhouettes"},
                v -> { TraceQuality.parallax = "Off".equals(v) ? 0 : "On".equals(v) ? 1 : 2; HalcyonSettings.save(); },
                () -> switch (TraceQuality.parallax) { case 0 -> "Off"; case 1 -> "On"; default -> "On with silhouettes"; });
        parallax.setTranslator(Component::literal);
        parallax.setTooltip(tooltip("Gives blocks real depth from a PBR resource pack: stones stand out, joints lie deeper and are shaded by what is around them. With "
                + "silhouettes the edges of blocks follow the relief too. Relief strength sets the depth. Needs a pack with height maps, textures up to 64 pixels.",
                PARALLAX_COST_MS, "with silhouettes against off, forest, FSR Quality"));
        grey(parallax, unavailable());
        RangeOption relief = new RangeOption(Component.literal("Relief strength"), 0, 8, 1,
                i -> Component.literal(i == 0 ? "Off" : i * 25 + " %"),
                i -> { TraceQuality.relief = i / 4f; HalcyonSettings.save(); }, () -> Math.max(0, Math.min(8, Math.round(TraceQuality.relief * 4))));
        relief.setTooltip(tooltip("How deep the bumps of a PBR resource pack look, with Parallax how deep they are, and how much ice and glass bend what is seen through them. 100 % is what the pack's "
                + "maker set. Needs a pack with normal maps. Cost: none.", 0.0, "one multiplication"));
        grey(relief, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{sway}), new OptionBlock("", new Option<?>[]{packs, parallax, relief})};
    }

    private static OptionBlock[] farLand() {
        String[] ways = new String[FarQuality.DISTANCES.length];
        for (int i = 0; i < ways.length; i++) ways[i] = FarQuality.DISTANCES[i] == 0 ? "Off" : FarQuality.DISTANCES[i] + " chunks";
        CyclingOption<String> distance = new CyclingOption<>(Component.literal("Far land"), ways,
                v -> { FarQuality.chunks = "Off".equals(v) ? 0 : Integer.parseInt(v.substring(0, v.indexOf(' '))); HalcyonSettings.save(); },
                () -> FarQuality.chunks == 0 ? "Off" : FarQuality.chunks + " chunks");
        distance.setTranslator(Component::literal);
        distance.setTooltip(tooltip("How far the land behind the loaded chunks is drawn. At 8192 chunks you see more only from very high up: from lower, the planet's curve hides that land. Sun shadows on far land go to a quarter of the distance. Off gives its video memory back. "
                + "Changing it loads the far land again.", FAR_COST_MS, "4096 chunks against off, open view, FSR Quality"));
        CyclingOption<String> detail = new CyclingOption<>(Component.literal("Far detail"), new String[]{"Automatic", "Low", "High", "Ultra"},
                v -> { FarQuality.detail = "Automatic".equals(v) ? FarQuality.Detail.AUTO : FarQuality.Detail.parse(v); HalcyonSettings.save(); },
                () -> switch (FarQuality.detail) { case AUTO -> "Automatic"; case LOW -> "Low"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        detail.setTranslator(Component::literal);
        detail.setTooltip(Component.literal("How far every block of far land is drawn; beyond that the detail halves each time the distance doubles. Low 256 blocks, High 512, Ultra 1024. "
                + "Low loads a quarter as much land as High, needs about 60 MB of video memory instead of 150. Ultra loads about four times as much as High and needs about 450 MB, below ground up to 800. "
                + "Automatic takes Low on cards with 6 GB or less, else High. Changing it loads the far land again.\nCost: loading time and memory; a frame takes 0.14 ms more with Ultra than with High and 0.14 ms less with Low (open view, 1440p FSR Quality, RX 9070 XT)"));
        CyclingOption<String> caves = new CyclingOption<>(Component.literal("Far caverns"), new String[]{"On", "Off"},
                v -> { FarQuality.caves = "On".equals(v); HalcyonSettings.save(); }, () -> FarQuality.caves ? "On" : "Off");
        caves.setTranslator(Component::literal);
        caves.setTooltip(tooltip("Below ground, big caverns go on behind the loaded chunks. Off, they end there. Uses about 100 MB more video memory once you have been below ground.",
                FAR_CAVES_COST_MS, "on against off, lush cavern, FSR Quality; nothing above ground"));
        CyclingOption<String> textures = new CyclingOption<>(Component.literal("Far textures"), new String[]{"Off", "2x render distance", "4x render distance"},
                v -> { FarQuality.textures = "Off".equals(v) ? 0 : v.charAt(0) - '0'; HalcyonSettings.save(); },
                () -> FarQuality.textures == 0 ? "Off" : FarQuality.textures + "x render distance");
        textures.setTranslator(Component::literal);
        textures.setTooltip(tooltip("How far the land behind the loaded chunks shows the blocks' real textures, without holes in leaves, and flowers and grass where the real land is known. Beyond that, and with Off, every block has the mean colour of its texture and of the plant on it.",
                FAR_TEXTURES_COST_MS, "2x against off, open view, 1440p without upscaler; 4x costs hardly more"));
        CyclingOption<String> sharpness = new CyclingOption<>(Component.literal("Far texture resolution"), new String[]{"Full", "1/2", "1/4"},
                v -> { FarQuality.textureHalved = switch (v) { case "Full" -> 0; case "1/2" -> 1; default -> 2; }; HalcyonSettings.save(); },
                () -> FarQuality.textureHalved == 0 ? "Full" : FarQuality.textureHalved == 1 ? "1/2" : "1/4");
        sharpness.setTranslator(Component::literal);
        sharpness.setTooltip(Component.literal("The sharpest version of the textures that far land uses. Lower is softer and calmer; with a high resolution pack 1/2 and 1/4 still look sharp.\nCost: none worth measuring"));
        List<String> counts = new ArrayList<>(List.of("Automatic"));
        for (int n : new int[]{1, 2, 3, 4, 6, 8}) if (n < Runtime.getRuntime().availableProcessors() || n == FarQuality.threads) counts.add(Integer.toString(n));
        CyclingOption<String> threads = new CyclingOption<>(Component.literal("Far land threads"), counts.toArray(new String[0]),
                v -> { FarQuality.threads = "Automatic".equals(v) ? 0 : Integer.parseInt(v); HalcyonSettings.save(); },
                () -> FarQuality.threads == 0 ? "Automatic" : Integer.toString(FarQuality.threads));
        threads.setTranslator(Component::literal);
        threads.setTooltip(Component.literal("How many processor threads make far land. They have the lowest priority, the game goes first. More load it sooner; fewer keep a slow processor free and cool. "
                + "Automatic takes three of every eight threads the processor has, at most 6.\nCost: processor time while land loads, none once it is there"));
        CyclingOption<String> ahead = new CyclingOption<>(Component.literal("Real far land"), new String[]{"Off", "When idle", "Always"},
                v -> { FarQuality.ahead = switch (v) { case "Off" -> 0; case "When idle" -> 1; default -> 2; }; HalcyonSettings.save(); },
                () -> FarQuality.ahead == 0 ? "Off" : FarQuality.ahead == 1 ? "When idle" : "Always");
        ahead.setTooltip(Component.literal("Farfield makes the real chunks up to 128 chunks around you and shows them as far land, instead of its quick guess. No chunk is saved. When idle: only after you have stood still "
                + "for 15 seconds, on up to 4 processor threads. Always: also while you move, on one thread, whenever the game has time to spare.\nCost: processor time, and 10 to 15 MB of disk for each area that is made whole"));
        for (Option<?> o : new Option<?>[]{distance, detail, textures, sharpness, caves, ahead, threads}) grey(o, unavailable() != null ? unavailable() : FarQuality.problem());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{distance, detail, textures, sharpness, caves, ahead, threads})};
    }

    private static OptionBlock[] sky() {
        CyclingOption<String> clouds = new CyclingOption<>(Component.literal("Clouds"), new String[]{"Off", "Low", "Medium", "High", "Ultra"},
                v -> { SkyQuality.clouds = SkyQuality.Clouds.parse(v); HalcyonSettings.save(); },
                () -> switch (SkyQuality.clouds) { case OFF -> "Off"; case LOW -> "Low"; case MEDIUM -> "Medium"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        clouds.setTranslator(Component::literal);
        clouds.setTooltip(tooltip("The clouds of the weather, their shadows and their light. Medium and Low take fewer, longer steps through them: softer detail, and with Low faint stripes on tall clouds at sunset. Ultra works out four times as many rays, for finer edges while you move, and costs about 0.3 ms more than High. Low saves about 0.4 ms at sunset, 0.15 by day.", CLOUDS_COST_MS, "High against off, storm at sunset, FSR Quality; by day about 0.5"));
        CyclingOption<String> sharp = new CyclingOption<>(Component.literal("Cloud resolution"), new String[]{"Half", "Three quarters", "Full"},
                v -> { SkyQuality.cloudRes = SkyQuality.CloudRes.parse(v.replace(' ', '_')); HalcyonSettings.save(); },
                () -> switch (SkyQuality.cloudRes) { case HALF -> "Half"; case THREE_QUARTERS -> "Three quarters"; case FULL -> "Full"; });
        sharp.setTranslator(Component::literal);
        sharp.setTooltip(tooltip("How sharp the clouds, the rain's curtains and the far fog are drawn: the size of their picture next to the screen's (next to the upscaler's input, with an upscaler). Half is soft and the cheapest. Three quarters costs up to 0.5 ms more than Half under a sky full of clouds, Full up to 1.1 ms; under a light sky a fraction of that.", 1.1, "Full against Half, under a sky full of clouds at 1440p"));
        CyclingOption<String> haze = new CyclingOption<>(Component.literal("Haze"), new String[]{"Low", "Medium", "High", "Ultra"},
                v -> { SkyQuality.haze = SkyQuality.Haze.parse(v); HalcyonSettings.save(); },
                () -> switch (SkyQuality.haze) { case LOW -> "Low"; case MEDIUM -> "Medium"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        haze.setTranslator(Component::literal);
        haze.setTooltip(tooltip("How fine the haze and the shadows of mountains and clouds in it are worked out. How much haze there is does not change. Low and Medium blur the edges of sunbeams; Ultra sharpens them. Low saves about 0.05 ms against High.", HAZE_COST_MS, "Ultra against High, FSR Quality"));
        CyclingOption<String> fog = new CyclingOption<>(Component.literal("Fog and light shafts"), new String[]{"Off", "Low", "High", "Ultra"},
                v -> { SkyQuality.fog = SkyQuality.Fog.parse(v); HalcyonSettings.save(); },
                () -> switch (SkyQuality.fog) { case OFF -> "Off"; case LOW -> "Low"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        fog.setTranslator(Component::literal);
        fog.setTooltip(tooltip("Fog in valleys and over water when the weather makes it, the shadows of trees and houses in it and in the haze, and the glow of lamps. Low has the fog without shadows and glow; Ultra follows moving light sooner. In and near clouds the air close by is always worked out as with High.", FOG_COST_MS, "High against off, foggy forest, FSR Quality"));
        CyclingOption<String> falling = new CyclingOption<>(Component.literal("Rain and snow"), new String[]{"Low", "High"},
                v -> { SkyQuality.precipitation = SkyQuality.Precipitation.parse(v); HalcyonSettings.save(); },
                () -> SkyQuality.precipitation == SkyQuality.Precipitation.LOW ? "Low" : "High");
        falling.setTranslator(Component::literal);
        falling.setTooltip(tooltip("The rain and snow falling around you. Low draws half as many layers of drops (thinner rain) and no mist splashing off the ground. Dry weather costs nothing.", 0.2, "estimated in heavy rain"));
        SwitchOption wet = new SwitchOption(Component.literal("Wet ground"), v -> { SkyQuality.wetGround = v; HalcyonSettings.save(); }, () -> SkyQuality.wetGround);
        wet.setTooltip(tooltip("Rain leaves the ground under open sky wet: darker and smoother, with puddles that mirror and drops that ring in them. It dries within minutes after the rain. Dry weather costs nothing.", 0.02, "measured in heavy rain"));
        CyclingOption<String> smoke = new CyclingOption<>(Component.literal("Nether smoke"), new String[]{"Off", "Light", "Normal", "Thick"},
                v -> { SkyQuality.smoke = SkyQuality.NetherSmoke.parse(v); HalcyonSettings.save(); },
                () -> switch (SkyQuality.smoke) { case OFF -> "Off"; case LIGHT -> "Light"; case NORMAL -> "Normal"; case THICK -> "Thick"; });
        smoke.setTranslator(Component::literal);
        smoke.setTooltip(tooltip("How much smoke hangs in the Nether: thick over the lava, thin under the roof. It takes the light of the lava with it. Off shows everything clear to the far end. Other worlds cost nothing.", SMOKE_COST_MS, "Normal against off, over a sea of lava at 1440p"));
        for (Option<?> o : new Option<?>[]{clouds, sharp, haze, fog, smoke}) grey(o, unavailable() != null ? unavailable() : FarQuality.problem());
        grey(falling, unavailable());
        grey(wet, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{clouds, sharp, haze, fog, smoke, falling, wet})};
    }

    private static OptionBlock[] water() {
        CyclingOption<String> waves = new CyclingOption<>(Component.literal("Waves"), new String[]{"Flat", "Low", "High", "Ultra"},
                v -> { WaterQuality.waves = WaterQuality.Waves.parse(v); HalcyonSettings.save(); },
                () -> switch (WaterQuality.waves) { case FLAT -> "Flat"; case LOW -> "Low"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        waves.setTranslator(Component::literal);
        waves.setTooltip(tooltip("The waves of the sea. They follow the wind and how deep the water is. Flat keeps the surface level and only shades it with ripples. Low draws them coarser; Ultra keeps them fine farther out. Without the sea in view they cost next to nothing.", WAVES_COST_MS, "measured in a storm at sea"));
        CyclingOption<String> relief = new CyclingOption<>(Component.literal("3D waves"), new String[]{"Off", "Parallax", "Displacement"},
                v -> { WaterQuality.relief = WaterQuality.Relief.parse(v); HalcyonSettings.save(); },
                () -> switch (WaterQuality.relief) { case OFF -> "Off"; case PARALLAX -> "Parallax"; case DISPLACEMENT -> "Displacement"; });
        relief.setTranslator(Component::literal);
        relief.setTooltip(tooltip("Do short waves, up to 12 blocks long, have height? Off only shades them. Parallax lets them hide one another, but the surface itself stays smooth. Displacement gives them real height on deep sea, and Parallax elsewhere.", WATER_RELIEF_COST_MS, "Displacement at sea, 1440p without upscaling"));
        CyclingOption<String> ripples = new CyclingOption<>(Component.literal("Ripples"), new String[]{"Off", "Low", "High", "Ultra"},
                v -> { WaterQuality.ripples = WaterQuality.Ripples.parse(v); HalcyonSettings.save(); },
                () -> switch (WaterQuality.ripples) { case OFF -> "Off"; case LOW -> "Low"; case HIGH -> "High"; case ULTRA -> "Ultra"; });
        ripples.setTranslator(Component::literal);
        ripples.setTooltip(tooltip("Rings and wakes around everything that moves through water, and around raindrops. Shores and blocks throw them back. Higher shows finer ones. Without water close by they cost nothing.", RIPPLE_COST_MS, "High, 32 blocks"));
        CyclingOption<String> reach = new CyclingOption<>(Component.literal("Ripple distance"), new String[]{"16 blocks", "32 blocks", "64 blocks"},
                v -> { WaterQuality.rippleDistance = WaterQuality.rippleDistance(Integer.parseInt(v.split(" ")[0])); HalcyonSettings.save(); }, () -> WaterQuality.rippleDistance + " blocks");
        reach.setTranslator(Component::literal);
        reach.setTooltip(tooltip("How far around you water ripples. The same number of points covers all of it: farther makes the ripples coarser, closer makes them finer.", 0, "the same cost at any distance"));
        SwitchOption light = new SwitchOption(Component.literal("Light through waves"), v -> { WaterQuality.light = v; HalcyonSettings.save(); }, () -> WaterQuality.light);
        light.setTooltip(tooltip("Waves and ripples gather the sun's light in the water: bright bands wander over everything in it.", WATER_LIGHT_COST_MS, "in shallow water"));
        SwitchOption shafts = new SwitchOption(Component.literal("Underwater light shafts"), v -> { WaterQuality.shafts = v; HalcyonSettings.save(); }, () -> WaterQuality.shafts);
        shafts.setTooltip(tooltip("Under water the sun's light falls in shafts, and lamps light the water around them. Faint in clear sea, strong in green or muddy water. Above water it costs nothing.", WATER_SHAFTS_COST_MS, "measured under water"));
        for (Option<?> o : new Option<?>[]{waves, relief, ripples, reach, light, shafts}) grey(o, unavailable() != null ? unavailable() : FarQuality.problem());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{waves, relief, ripples, reach, light, shafts})};
    }

    private static OptionBlock[] performance() {
        CyclingOption<String> distance = new CyclingOption<>(Component.literal("Bounced light distance"), new String[]{"Full", "48 blocks"},
                v -> { TraceQuality.shortBounce = !"Full".equals(v); HalcyonSettings.save(); }, () -> TraceQuality.shortBounce ? "48 blocks" : "Full");
        distance.setTranslator(Component::literal);
        distance.setTooltip(tooltip("How far a bounced ray looks for a surface. At 48 blocks light from walls and ceilings farther away is lost, "
                + "so the middle of very large caves turns black. The saving is the frame time named below; in such caves it can be 2 ms.", BOUNCE_COST_MS, "full against 48, forest, 1440p without upscaling"));
        grey(distance, unavailable());
        CyclingOption<String> leaves = new CyclingOption<>(Component.literal("Leaves in bounced light"), new String[]{"Full detail", "Simple"},
                v -> { TraceQuality.solidFarLeaves = "Simple".equals(v); HalcyonSettings.save(); }, () -> TraceQuality.solidFarLeaves ? "Simple" : "Full detail");
        leaves.setTranslator(Component::literal);
        leaves.setTooltip(tooltip("Simple treats leaves and grass more than 10 blocks along a bounced ray as solid, without their holes. "
                + "Shade under distant foliage gets a little darker. The saving is the frame time named below.", LEAVES_COST_MS, "full against simple, forest, 1440p without upscaling"));
        grey(leaves, unavailable());
        CyclingOption<String> through = new CyclingOption<>(Component.literal("Light through leaves"), new String[]{"On", "Off"},
                v -> { TraceQuality.leafLight = "On".equals(v) ? TraceQuality.LEAF_SHARE : 0f; HalcyonSettings.save(); }, () -> TraceQuality.leafLight > 0 ? "On" : "Off");
        through.setTranslator(Component::literal);
        through.setTooltip(tooltip("A quarter of the sunlight passes through each layer of leaves and plants, lightly tinted by them and softened, up to "
                + "three layers, within 48 blocks of you. Off casts solid shadows. The saving from Off is the frame time named below.", LEAF_LIGHT_COST_MS, "on against off, forest, FSR Quality"));
        grey(through, unavailable());
        CyclingOption<String> cache = new CyclingOption<>(Component.literal("Radiance cache"), new String[]{"On", "Off"},
                v -> { TraceQuality.radianceCache = "On".equals(v); HalcyonSettings.save(); }, () -> TraceQuality.radianceCache ? "On" : "Off");
        cache.setTranslator(Component::literal);
        cache.setTooltip(tooltip("Keeps the light of block faces in the world and reuses it where bounced light lands. On is faster, less noisy and lights caves "
                + "better: light bounces on without end, and lamps have no limit to how far they shine.", CACHE_COST_MS, "on against off, forest, FSR Quality"));
        grey(cache, unavailable());
        CyclingOption<String> reach = new CyclingOption<>(Component.literal("Lamp reach"), new String[]{"34 blocks", "16 blocks"},
                v -> { TraceQuality.lightReach = "16 blocks".equals(v) ? TraceQuality.REACH_NEAR : TraceQuality.REACH_FAR; HalcyonSettings.save(); },
                () -> TraceQuality.lightReach == TraceQuality.REACH_NEAR ? "16 blocks" : "34 blocks");
        reach.setTranslator(Component::literal);
        reach.setTooltip(tooltip("How far the light of a torch travels with sharp shadows; brighter blocks reach a little farther, dimmer ones less. Beyond it the radiance "
                + "cache carries the light, softer. With the cache off it ends there, at 16 blocks in a visible edge. The saving is the frame time named below; in caves full of glow berries it is about 1.2 ms.",
                REACH_COST_MS, "34 blocks against 16, forest, FSR Quality"));
        grey(reach, unavailable());
        CyclingOption<String> mobs = new CyclingOption<>(Component.literal("Mobs out of view"), new String[]{"Off", "Half distance", "Full"},
                v -> { OffViewMobs.range = "Off".equals(v) ? OffViewMobs.Range.OFF : "Full".equals(v) ? OffViewMobs.Range.FULL : OffViewMobs.Range.HALF; HalcyonSettings.save(); },
                () -> switch (OffViewMobs.range) { case OFF -> "Off"; case HALF -> "Half distance"; case FULL -> "Full"; });
        mobs.setTranslator(Component::literal);
        mobs.setTooltip(tooltip("Mobs behind you or off screen still cast shadows and show in mirrors, water and bounced light. Full: every mob the game would draw if "
                + "you turned round. Half distance: only those within half the simulation distance. The work is on the processor, about 0.5 ms for every 100 such mobs; "
                + "where the graphics card is the slower one, frames get less long than that.", MOBS_COST_MS, "full against off, 135 mobs behind the camera, FSR Quality"));
        grey(mobs, unavailable());
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{cache, through, reach, distance, leaves, mobs})};
    }

    private static OptionBlock[] debug() {
        CyclingOption<String> view = new CyclingOption<>(Component.literal("Debug view"), PrimaryPass.VIEWS.clone(),
                v -> PrimaryPass.debugView = PrimaryPass.parseView(v), () -> PrimaryPass.VIEWS[PrimaryPass.debugView]);
        view.setTranslator(Component::literal);
        view.setTooltip(tooltip("shaded is the normal picture. off shows the game's own drawing without ray tracing; the others are the ray tracing pass's images: albedo, normal, depth, "
                + "material, kind, motion, depthdiff (how the rays and the raster agree), solid, instance or rasterz; "
                + "sunvis (a shadow ray towards the sun) or reference (the picture averaged over frames while the camera stands still). "
                + "For checking the renderer. Cost: image views +0.1 ms, shadow ray +0.4, shaded +2.1, reference +2.4.",
                VIEW_COST_MS, "reference view, measured, forest, 1440p"));
        grey(view, unavailable());
        SwitchOption profiler = new SwitchOption(Component.literal("Profiler overlay"),
                v -> { Prof.on = v; HalcyonSettings.save(); }, () -> Prof.on);
        profiler.setTooltip(tooltip("Shows frame, pass, processor, scene and memory figures at the top right, against their budgets where "
                + "one exists. Page Up and Page Down switch pages (Controls, category Halcyon). Cost: timestamps and a little text.",
                0.0, "measured, forest: within run-to-run noise"));
        return new OptionBlock[]{new OptionBlock("", new Option<?>[]{view, profiler})};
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
