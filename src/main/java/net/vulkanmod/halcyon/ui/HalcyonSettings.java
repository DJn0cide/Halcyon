package net.vulkanmod.halcyon.ui;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.prof.Prof;
import net.vulkanmod.halcyon.rt.ExposurePass;
import net.vulkanmod.halcyon.rt.FarQuality;
import net.vulkanmod.halcyon.rt.SkyQuality;
import net.vulkanmod.halcyon.rt.WaterQuality;
import net.vulkanmod.halcyon.rt.OffViewMobs;
import net.vulkanmod.halcyon.rt.SwayClock;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.halcyon.rt.DenoisePass;
import net.vulkanmod.halcyon.rt.UpscalePass;
import net.vulkanmod.halcyon.rt.UpscaleQuality;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Keeps the player's Halcyon settings between sessions in {@code config/halcyon.json} (docs/plans/M2/settings.md). A dev property
 * (-Dhalcyon.upscaler, ...) wins over the file and is never written back into it; bench runs neither read nor write the file, so
 * captures do not depend on what was last clicked. The Debug page is not saved.
 */
public final class HalcyonSettings {
    private static final String UPSCALER = "upscaler", FRAME_GEN = "frameGeneration", FRAME_GEN_MULTIPLIER = "frameGenerationMultiplier", QUALITY = "quality", MANUAL = "exposureManual", COMPENSATION = "exposureCompensation", SWAY = "swayDistance", PROFILER = "profiler", SHORT_BOUNCE = "shortBounce", FAR_LEAVES = "solidFarLeaves", LEAF_LIGHT = "leafLight", LAMP_REACH = "lampReach", CACHE = "radianceCache", MOBS = "offViewMobs", DENOISER = "denoiser", PBR = "pbrPacks", RELIEF = "relief", PARALLAX = "parallax",
            FAR_DISTANCE = "farDistance", FAR_DETAIL = "farDetail", FAR_CAVES = "farCaves", FAR_THREADS = "farThreads", FAR_AHEAD = "farAhead", FAR_TEXTURES = "farTextures", FAR_HALVED = "farTextureHalved", CLOUDS = "cloudQuality", CLOUD_RES = "cloudResolution", HAZE = "hazeQuality", FOG = "fogQuality", WET = "wetGround",
            PRECIPITATION = "precipitationQuality", NETHER_SMOKE = "netherSmoke", WAVES = "waves", RIPPLES = "ripples", WATER_RELIEF = "waterRelief", RIPPLE_DISTANCE = "rippleDistance", WATER_LIGHT = "waterLight", WATER_SHAFTS = "waterShafts";
    private static final List<String> PARALLAX_NAMES = List.of("off", "on", "silhouettes");

    private static boolean upscalerChosen = overridden(UPSCALER);

    private HalcyonSettings() {}

    private static boolean bench() { return System.getProperty("halcyon.bench.scene") != null; }
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("halcyon.json"); }
    private static boolean overridden(String key) {
        return switch (key) {
            case UPSCALER -> System.getProperty("halcyon.upscaler") != null;
            case FRAME_GEN -> System.getProperty("halcyon.frameGen") != null;
            case FRAME_GEN_MULTIPLIER -> System.getProperty("halcyon.frameGen.multiplier") != null;
            case QUALITY -> System.getProperty("halcyon.quality") != null;
            case DENOISER -> System.getProperty("halcyon.denoiser") != null;
            case SWAY -> System.getProperty("halcyon.sway") != null;
            case PROFILER -> System.getProperty("halcyon.profiler") != null;
            case SHORT_BOUNCE -> System.getProperty("halcyon.rt.shortBounce") != null;
            case FAR_LEAVES -> System.getProperty("halcyon.rt.solidFarLeaves") != null;
            case LEAF_LIGHT -> System.getProperty("halcyon.rt.leafLight") != null;
            case CACHE -> System.getProperty("halcyon.rt.radianceCache") != null;
            case PBR -> System.getProperty("halcyon.rt.pbrPacks") != null;
            case PARALLAX -> System.getProperty("halcyon.rt.parallax") != null;
            case RELIEF -> System.getProperty("halcyon.rt.relief") != null;
            case MOBS -> System.getProperty("halcyon.rt.offViewMobs") != null;
            case LAMP_REACH -> System.getProperty("halcyon.rt.lightReach") != null;
            case FAR_DISTANCE -> System.getProperty("halcyon.farDistance") != null;
            case FAR_DETAIL -> System.getProperty("halcyon.farDetail") != null;
            case FAR_CAVES -> System.getProperty("halcyon.farCaves") != null;
            case CLOUDS -> System.getProperty("halcyon.cloudQuality") != null;
            case CLOUD_RES -> System.getProperty("halcyon.cloudResolution") != null;
            case HAZE -> System.getProperty("halcyon.hazeQuality") != null;
            case FOG -> System.getProperty("halcyon.fog") != null;
            case WET -> System.getProperty("halcyon.wetGround") != null;
            case WAVES -> System.getProperty("halcyon.waves") != null;
            case RIPPLES -> System.getProperty("halcyon.ripples") != null;
            case WATER_RELIEF -> System.getProperty("halcyon.waterRelief") != null;
            case RIPPLE_DISTANCE -> System.getProperty("halcyon.rippleDistance") != null;
            case WATER_LIGHT -> System.getProperty("halcyon.waterLight") != null;
            case WATER_SHAFTS -> System.getProperty("halcyon.waterShafts") != null;
            case NETHER_SMOKE -> System.getProperty("halcyon.netherSmoke") != null;
            case PRECIPITATION -> System.getProperty("halcyon.precipitation") != null;
            case FAR_THREADS -> System.getProperty("halcyon.farThreads") != null;
            case FAR_AHEAD -> System.getProperty("halcyon.farAhead") != null;
            case FAR_TEXTURES -> System.getProperty("halcyon.farTextures") != null;
            case FAR_HALVED -> System.getProperty("halcyon.farTextureHalved") != null;
            default -> System.getProperty("halcyon.exposure") != null || System.getProperty("halcyon.exposureBias") != null;
        };
    }

    /** At client start. A missing or broken file leaves the defaults. */
    public static void load() {
        if (bench() || !Files.exists(file())) return;
        try {
            apply(read(Files.readString(file())));
        } catch (Exception e) {
            Initializer.LOGGER.warn("Halcyon: cannot read {}: {}", file(), e.toString());
        }
    }

    /**
     * The upscaler of a player who never chose one: AMD's best that really runs here (its files are the player's own), else none. Nothing is written until a setting is changed.
     * DLSS is not picked by itself: it was never seen running (docs/plans/M4/dlss.md).
     */
    public static void chooseUpscaler() {
        if (upscalerChosen || bench() || !net.vulkanmod.halcyon.rt.RtSupport.enabled()) return;
        upscalerChosen = true;
        for (UpscalePass.Kind k : new UpscalePass.Kind[]{UpscalePass.Kind.FSR4, UpscalePass.Kind.FSR3})
            if (k.problem() == null) {
                UpscalePass.kind = k;
                break;
            }
        Initializer.LOGGER.info("Halcyon: no upscaler chosen yet, using {}", UpscalePass.kind.label);
    }

    /** After a setting changed. */
    public static void save() {
        if (bench()) return;
        upscalerChosen = true;
        try {
            JsonObject old = Files.exists(file()) ? read(Files.readString(file())) : new JsonObject();
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(merge(old, current())));
        } catch (Exception e) {
            Initializer.LOGGER.warn("Halcyon: cannot write {}: {}", file(), e.toString());
        }
    }

    /** The file's text as an object; an empty one when it is not a JSON object. */
    static JsonObject read(String text) {
        try {
            var e = JsonParser.parseString(text);
            return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException broken) {
            return new JsonObject();
        }
    }

    /** What to write: the current values, except where a dev property is in force (the file keeps what it had). */
    private static JsonObject merge(JsonObject old, JsonObject now) {
        for (String key : now.keySet().toArray(new String[0]))
            if (overridden(key)) {
                if (old.has(key)) now.add(key, old.get(key));
                else now.remove(key);
            }
        return now;
    }

    static JsonObject current() {
        JsonObject o = new JsonObject();
        o.addProperty(UPSCALER, UpscalePass.kind.name());
        o.addProperty(FRAME_GEN, net.vulkanmod.halcyon.rt.FrameGen.kind.name());
        o.addProperty(FRAME_GEN_MULTIPLIER, net.vulkanmod.halcyon.rt.FrameGen.multiplier);
        o.addProperty(QUALITY, UpscalePass.quality.name());
        o.addProperty(DENOISER, DenoisePass.kind.name());
        o.addProperty(MANUAL, ExposurePass.manual);
        o.addProperty(COMPENSATION, ExposurePass.compensation);
        o.addProperty(SWAY, SwayClock.distance);
        o.addProperty(PROFILER, Prof.on);
        o.addProperty(SHORT_BOUNCE, TraceQuality.shortBounce);
        o.addProperty(FAR_LEAVES, TraceQuality.solidFarLeaves);
        o.addProperty(LEAF_LIGHT, TraceQuality.leafLight > 0);
        o.addProperty(CACHE, TraceQuality.radianceCache);
        o.addProperty(PBR, TraceQuality.pbrPacks);
        o.addProperty(RELIEF, TraceQuality.relief);
        o.addProperty(PARALLAX, PARALLAX_NAMES.get(Math.max(0, Math.min(2, TraceQuality.parallax))));
        o.addProperty(MOBS, OffViewMobs.range.name());
        o.addProperty(LAMP_REACH, TraceQuality.lightReach == TraceQuality.REACH_NEAR ? "NEAR" : "FAR");
        o.addProperty(FAR_DISTANCE, FarQuality.chunks);
        o.addProperty(FAR_DETAIL, FarQuality.detail.name());
        o.addProperty(FAR_CAVES, FarQuality.caves);
        o.addProperty(FAR_THREADS, FarQuality.threads);
        o.addProperty(FAR_AHEAD, FarQuality.ahead);
        o.addProperty(FAR_TEXTURES, FarQuality.textures);
        o.addProperty(FAR_HALVED, FarQuality.textureHalved);
        o.addProperty(CLOUDS, SkyQuality.clouds.name());
        o.addProperty(CLOUD_RES, SkyQuality.cloudRes.name());
        o.addProperty(HAZE, SkyQuality.haze.name());
        o.addProperty(FOG, SkyQuality.fog.name());
        o.addProperty(WET, SkyQuality.wetGround);
        o.addProperty(WAVES, WaterQuality.waves.name());
        o.addProperty(RIPPLES, WaterQuality.ripples.name());
        o.addProperty(WATER_RELIEF, WaterQuality.relief.name());
        o.addProperty(WATER_LIGHT, WaterQuality.light);
        o.addProperty(WATER_SHAFTS, WaterQuality.shafts);
        o.addProperty(RIPPLE_DISTANCE, WaterQuality.rippleDistance);
        o.addProperty(NETHER_SMOKE, SkyQuality.smoke.name());
        o.addProperty(PRECIPITATION, SkyQuality.precipitation.name());
        return o;
    }

    /** Takes what the object holds; a wrong type or name keeps the current value. */
    static void apply(JsonObject o) {
        upscalerChosen |= isString(o, UPSCALER);
        if (!overridden(UPSCALER) && isString(o, UPSCALER)) UpscalePass.kind = UpscalePass.Kind.parse(o.get(UPSCALER).getAsString());
        if (!overridden(FRAME_GEN) && isString(o, FRAME_GEN)) net.vulkanmod.halcyon.rt.FrameGen.kind = net.vulkanmod.halcyon.rt.FrameGen.Kind.parse(o.get(FRAME_GEN).getAsString());
        if (!overridden(FRAME_GEN_MULTIPLIER) && o.has(FRAME_GEN_MULTIPLIER) && o.get(FRAME_GEN_MULTIPLIER).isJsonPrimitive() && o.getAsJsonPrimitive(FRAME_GEN_MULTIPLIER).isNumber())
            net.vulkanmod.halcyon.rt.FrameGen.multiplier = Math.max(2, Math.min(6, o.get(FRAME_GEN_MULTIPLIER).getAsInt()));
        if (!overridden(QUALITY) && isString(o, QUALITY)) UpscalePass.quality = UpscaleQuality.parse(o.get(QUALITY).getAsString());
        if (!overridden(DENOISER) && isString(o, DENOISER)) DenoisePass.kind = DenoisePass.Kind.parse(o.get(DENOISER).getAsString());
        if (!overridden(SWAY) && o.has(SWAY) && o.get(SWAY).isJsonPrimitive() && o.getAsJsonPrimitive(SWAY).isNumber())
            SwayClock.distance = SwayClock.clamp(o.get(SWAY).getAsInt());
        if (!overridden(PROFILER) && o.has(PROFILER) && o.get(PROFILER).isJsonPrimitive() && o.getAsJsonPrimitive(PROFILER).isBoolean())
            Prof.on = o.get(PROFILER).getAsBoolean();
        if (!overridden(SHORT_BOUNCE) && o.has(SHORT_BOUNCE) && o.get(SHORT_BOUNCE).isJsonPrimitive() && o.getAsJsonPrimitive(SHORT_BOUNCE).isBoolean())
            TraceQuality.shortBounce = o.get(SHORT_BOUNCE).getAsBoolean();
        if (!overridden(MOBS) && isString(o, MOBS)) OffViewMobs.range = OffViewMobs.Range.parse(o.get(MOBS).getAsString());
        if (!overridden(FAR_LEAVES) && o.has(FAR_LEAVES) && o.get(FAR_LEAVES).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_LEAVES).isBoolean())
            TraceQuality.solidFarLeaves = o.get(FAR_LEAVES).getAsBoolean();
        if (!overridden(LEAF_LIGHT) && o.has(LEAF_LIGHT) && o.get(LEAF_LIGHT).isJsonPrimitive() && o.getAsJsonPrimitive(LEAF_LIGHT).isBoolean())
            TraceQuality.leafLight = o.get(LEAF_LIGHT).getAsBoolean() ? TraceQuality.LEAF_SHARE : 0f;
        if (!overridden(CACHE) && o.has(CACHE) && o.get(CACHE).isJsonPrimitive() && o.getAsJsonPrimitive(CACHE).isBoolean())
            TraceQuality.radianceCache = o.get(CACHE).getAsBoolean();
        if (!overridden(PBR) && o.has(PBR) && o.get(PBR).isJsonPrimitive() && o.getAsJsonPrimitive(PBR).isBoolean())
            TraceQuality.pbrPacks = o.get(PBR).getAsBoolean();
        if (!overridden(PARALLAX) && isString(o, PARALLAX) && PARALLAX_NAMES.contains(o.get(PARALLAX).getAsString()))
            TraceQuality.parallax = PARALLAX_NAMES.indexOf(o.get(PARALLAX).getAsString());
        if (!overridden(RELIEF) && o.has(RELIEF) && o.get(RELIEF).isJsonPrimitive() && o.getAsJsonPrimitive(RELIEF).isNumber()) {
            float r = o.get(RELIEF).getAsFloat();
            if (Float.isFinite(r)) TraceQuality.relief = Math.max(0f, Math.min(2f, r));
        }
        if (!overridden(LAMP_REACH) && isString(o, LAMP_REACH)) switch (o.get(LAMP_REACH).getAsString()) {
            case "NEAR" -> TraceQuality.lightReach = TraceQuality.REACH_NEAR;
            case "FAR" -> TraceQuality.lightReach = TraceQuality.REACH_FAR;
            default -> {}
        }
        if (!overridden(FAR_DISTANCE) && o.has(FAR_DISTANCE) && o.get(FAR_DISTANCE).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_DISTANCE).isNumber()) FarQuality.chunks = FarQuality.distance(o.get(FAR_DISTANCE).getAsInt());
        if (!overridden(FAR_DETAIL) && isString(o, FAR_DETAIL)) FarQuality.detail = FarQuality.Detail.parse(o.get(FAR_DETAIL).getAsString());
        if (!overridden(FAR_CAVES) && o.has(FAR_CAVES) && o.get(FAR_CAVES).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_CAVES).isBoolean()) FarQuality.caves = o.get(FAR_CAVES).getAsBoolean();
        if (!overridden(FAR_TEXTURES) && o.has(FAR_TEXTURES) && o.get(FAR_TEXTURES).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_TEXTURES).isNumber()) FarQuality.textures = FarQuality.textures(o.get(FAR_TEXTURES).getAsInt());
        if (!overridden(FAR_HALVED) && o.has(FAR_HALVED) && o.get(FAR_HALVED).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_HALVED).isNumber()) FarQuality.textureHalved = FarQuality.halved(o.get(FAR_HALVED).getAsInt());
        if (!overridden(FAR_THREADS) && o.has(FAR_THREADS) && o.get(FAR_THREADS).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_THREADS).isNumber()) FarQuality.threads = FarQuality.threads(o.get(FAR_THREADS).getAsInt());
        if (!overridden(FAR_AHEAD) && o.has(FAR_AHEAD) && o.get(FAR_AHEAD).isJsonPrimitive() && o.getAsJsonPrimitive(FAR_AHEAD).isNumber()) FarQuality.ahead = FarQuality.ahead(o.get(FAR_AHEAD).getAsInt());
        if (!overridden(CLOUDS) && isString(o, CLOUDS)) SkyQuality.clouds = SkyQuality.Clouds.parse(o.get(CLOUDS).getAsString());
        if (!overridden(CLOUD_RES) && isString(o, CLOUD_RES)) SkyQuality.cloudRes = SkyQuality.CloudRes.parse(o.get(CLOUD_RES).getAsString());
        if (!overridden(HAZE) && isString(o, HAZE)) SkyQuality.haze = SkyQuality.Haze.parse(o.get(HAZE).getAsString());
        if (!overridden(FOG) && isString(o, FOG)) SkyQuality.fog = SkyQuality.Fog.parse(o.get(FOG).getAsString());
        if (!overridden(WAVES) && isString(o, WAVES)) WaterQuality.waves = WaterQuality.Waves.parse(o.get(WAVES).getAsString());
        if (!overridden(WATER_LIGHT) && o.has(WATER_LIGHT) && o.get(WATER_LIGHT).isJsonPrimitive() && o.getAsJsonPrimitive(WATER_LIGHT).isBoolean()) WaterQuality.light = o.get(WATER_LIGHT).getAsBoolean();
        if (!overridden(WATER_SHAFTS) && o.has(WATER_SHAFTS) && o.get(WATER_SHAFTS).isJsonPrimitive() && o.getAsJsonPrimitive(WATER_SHAFTS).isBoolean()) WaterQuality.shafts = o.get(WATER_SHAFTS).getAsBoolean();
        if (!overridden(WATER_RELIEF) && isString(o, WATER_RELIEF)) WaterQuality.relief = WaterQuality.Relief.parse(o.get(WATER_RELIEF).getAsString());
        if (!overridden(RIPPLES) && isString(o, RIPPLES)) WaterQuality.ripples = WaterQuality.Ripples.parse(o.get(RIPPLES).getAsString());
        if (!overridden(RIPPLE_DISTANCE) && o.has(RIPPLE_DISTANCE) && o.get(RIPPLE_DISTANCE).isJsonPrimitive() && o.getAsJsonPrimitive(RIPPLE_DISTANCE).isNumber())
            WaterQuality.rippleDistance = WaterQuality.rippleDistance(o.get(RIPPLE_DISTANCE).getAsInt());
        if (!overridden(WET) && o.has(WET) && o.get(WET).isJsonPrimitive() && o.getAsJsonPrimitive(WET).isBoolean()) SkyQuality.wetGround = o.get(WET).getAsBoolean();
        if (!overridden(NETHER_SMOKE) && isString(o, NETHER_SMOKE)) SkyQuality.smoke = SkyQuality.NetherSmoke.parse(o.get(NETHER_SMOKE).getAsString());
        if (!overridden(PRECIPITATION) && isString(o, PRECIPITATION)) SkyQuality.precipitation = SkyQuality.Precipitation.parse(o.get(PRECIPITATION).getAsString());
        if (overridden(MANUAL)) return;
        if (o.has(MANUAL) && o.get(MANUAL).isJsonPrimitive() && o.getAsJsonPrimitive(MANUAL).isBoolean()) ExposurePass.manual = o.get(MANUAL).getAsBoolean();
        if (o.has(COMPENSATION) && o.get(COMPENSATION).isJsonPrimitive() && o.getAsJsonPrimitive(COMPENSATION).isNumber()) {
            float c = o.get(COMPENSATION).getAsFloat();
            if (Float.isFinite(c)) ExposurePass.compensation = Math.max(-3f, Math.min(3f, c));
        }
    }

    private static boolean isString(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isString();
    }
}
