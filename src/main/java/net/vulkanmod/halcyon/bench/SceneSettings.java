package net.vulkanmod.halcyon.bench;

import net.vulkanmod.halcyon.rt.SwayClock;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.halcyon.rt.UpscalePass;
import net.vulkanmod.halcyon.rt.UpscaleQuality;

import java.util.Map;

/**
 * Settings a scene changes for its own run ("settings" in the scene file), so variants compare inside one game instance. Every
 * scene starts from the values the game was launched with. Anything read once at startup still needs a launch of its own.
 */
final class SceneSettings {
    private static boolean shortBounce, solidFarLeaves;
    private static int sway;
    private static float leafLight, leafScatter;
    private static UpscalePass.Kind upscaler;
    private static UpscaleQuality quality;
    private static boolean saved;

    private SceneSettings() {}

    static void apply(Map<String, String> settings) {
        if (!saved) {
            saved = true;
            shortBounce = TraceQuality.shortBounce;
            solidFarLeaves = TraceQuality.solidFarLeaves;
            leafLight = TraceQuality.leafLight;
            leafScatter = TraceQuality.leafScatter;
            sway = SwayClock.distance;
            upscaler = UpscalePass.kind;
            quality = UpscalePass.quality;
        }
        TraceQuality.shortBounce = shortBounce;
        TraceQuality.solidFarLeaves = solidFarLeaves;
        TraceQuality.leafLight = leafLight;
        TraceQuality.leafScatter = leafScatter;
        SwayClock.distance = sway;
        UpscalePass.kind = upscaler;
        UpscalePass.quality = quality;
        settings.forEach((key, value) -> {
            switch (key) {
                case "shortBounce" -> TraceQuality.shortBounce = Boolean.parseBoolean(value);
                case "solidFarLeaves" -> TraceQuality.solidFarLeaves = Boolean.parseBoolean(value);
                case "leafScatter" -> TraceQuality.leafScatter = Float.parseFloat(value);
                case "leafLight" -> TraceQuality.leafLight = Float.parseFloat(value);
                case "sway" -> SwayClock.distance = SwayClock.clamp(Integer.parseInt(value));
                case "upscaler" -> UpscalePass.kind = UpscalePass.Kind.parse(value);
                case "quality" -> UpscalePass.quality = UpscaleQuality.parse(value);
                case "rep" -> {}   // a second run of the same scene under its own name (tools/tests.py)
                default -> throw new IllegalArgumentException("unknown scene setting " + key);
            }
        });
    }
}
