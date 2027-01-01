package net.vulkanmod.halcyon.bench;

import net.vulkanmod.halcyon.rt.SwayClock;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.halcyon.rt.DenoisePass;
import net.vulkanmod.halcyon.rt.FarQuality;
import net.vulkanmod.halcyon.rt.SkyQuality;
import net.vulkanmod.halcyon.rt.OffViewMobs;
import net.vulkanmod.halcyon.rt.UpscalePass;
import net.vulkanmod.halcyon.rt.UpscaleQuality;
import net.vulkanmod.halcyon.rt.WaterQuality;

import java.util.Map;

/**
 * Settings a scene changes for its own run ("settings" in the scene file), so variants compare inside one game instance. Every
 * scene starts from the values the game was launched with. Anything read once at startup still needs a launch of its own.
 */
final class SceneSettings {
    private static boolean shortBounce, solidFarLeaves;
    private static float lightReach;
    private static boolean radianceCache;
    private static int sway;
    private static boolean pbr;
    private static int parallax;
    private static float leafLight, leafScatter, relief;
    private static UpscalePass.Kind upscaler;
    private static net.vulkanmod.halcyon.rt.FrameGen.Kind frameGen;
    private static int multiplier;
    private static UpscaleQuality quality;
    private static DenoisePass.Kind denoiser;
    /** Photograph moving-camera scenes at their last pose without the movement: the picture the moving one is judged against. */
    static boolean still;
    /** The camera of a moving scene goes on while a burst is taken (else it stops at the first photograph). */
    static boolean moving;
    /** Frames between Scene.shotCommands and the photograph; 0 = they run before the shot settles. */
    static int late;
    /** Photographs on consecutive frames per view (<view>, <view>~1, ...): how much a still picture flickers. */
    static int burst;
    /** Frames between those photographs. */
    static int gap;
    /** The world lives on while the photographs are taken (blocks grow, water flows): else ticks stand still. */
    static boolean alive;
    /** Plants wave on a clock that counts frames and stands at -Dhalcyon.swayTime in the photograph: the pose the reference is taken in. */
    static boolean wind;
    private static OffViewMobs.Range offView;
    private static boolean saved, farCaves;
    private static int farDistance;
    private static FarQuality.Detail farDetail;
    private static int farTextures, farHalved;

    private SceneSettings() {}

    static void apply(Map<String, String> settings) {
        if (!saved) {
            saved = true;
            shortBounce = TraceQuality.shortBounce;
            lightReach = TraceQuality.lightReach;
            radianceCache = TraceQuality.radianceCache;
            offView = OffViewMobs.range;
            solidFarLeaves = TraceQuality.solidFarLeaves;
            leafLight = TraceQuality.leafLight;
            leafScatter = TraceQuality.leafScatter;
            sway = SwayClock.distance;
            pbr = TraceQuality.pbrPacks;
            relief = TraceQuality.relief;
            parallax = TraceQuality.parallax;
            upscaler = UpscalePass.kind;
            frameGen = net.vulkanmod.halcyon.rt.FrameGen.kind;
            multiplier = net.vulkanmod.halcyon.rt.FrameGen.multiplier;
            quality = UpscalePass.quality;
            denoiser = DenoisePass.kind;
            farDistance = FarQuality.chunks;
            farDetail = FarQuality.detail;
            farCaves = FarQuality.caves;
            farTextures = FarQuality.textures;
            farHalved = FarQuality.textureHalved;
        }
        FarQuality.chunks = farDistance;
        FarQuality.detail = farDetail;
        FarQuality.caves = farCaves;
        FarQuality.textures = farTextures;
        FarQuality.textureHalved = farHalved;
        SkyQuality.clouds = SkyQuality.Clouds.parse(System.getProperty("halcyon.cloudQuality"));
        SkyQuality.cloudRes = SkyQuality.CloudRes.parse(System.getProperty("halcyon.cloudResolution"));
        SkyQuality.haze = SkyQuality.Haze.parse(System.getProperty("halcyon.hazeQuality"));
        SkyQuality.fog = SkyQuality.Fog.parse(System.getProperty("halcyon.fog"));
        SkyQuality.wetGround = Boolean.parseBoolean(System.getProperty("halcyon.wetGround", "true"));
        SkyQuality.precipitation = SkyQuality.Precipitation.parse(System.getProperty("halcyon.precipitation"));
        SkyQuality.smoke = SkyQuality.NetherSmoke.parse(System.getProperty("halcyon.netherSmoke"));
        WaterQuality.waves = WaterQuality.Waves.parse(System.getProperty("halcyon.waves"));
        WaterQuality.ripples = WaterQuality.Ripples.parse(System.getProperty("halcyon.ripples"));
        WaterQuality.relief = WaterQuality.Relief.parse(System.getProperty("halcyon.waterRelief"));
        WaterQuality.light = !"false".equals(System.getProperty("halcyon.waterLight"));
        WaterQuality.shafts = !"false".equals(System.getProperty("halcyon.waterShafts"));
        boolean packs = TraceQuality.pbrPacks;
        TraceQuality.pbrPacks = pbr;
        TraceQuality.relief = relief;
        TraceQuality.parallax = parallax;
        DenoisePass.kind = denoiser;
        net.vulkanmod.halcyon.rt.PrimaryPass.farMode(1);
        net.vulkanmod.halcyon.rt.PrimaryPass.fixWeather(System.getProperty("halcyon.weather", ""));
        net.vulkanmod.halcyon.rt.PrimaryPass.clouds(Integer.getInteger("halcyon.clouds", 1));
        still = moving = false;
        late = 0;
        burst = gap = 1;
        alive = false;
        wind = false;
        SwayClock.windFrame = Float.NaN;
        TraceQuality.shortBounce = shortBounce;
        TraceQuality.lightReach = lightReach;
        TraceQuality.radianceCache = radianceCache;
        OffViewMobs.range = offView;
        TraceQuality.solidFarLeaves = solidFarLeaves;
        TraceQuality.leafLight = leafLight;
        TraceQuality.leafScatter = leafScatter;
        SwayClock.distance = sway;
        UpscalePass.kind = upscaler;
        net.vulkanmod.halcyon.rt.FrameGen.kind = frameGen;
        net.vulkanmod.halcyon.rt.FrameGen.multiplier = multiplier;
        UpscalePass.quality = quality;
        settings.forEach((key, value) -> {
            switch (key) {
                case "shortBounce" -> TraceQuality.shortBounce = Boolean.parseBoolean(value);
                case "cache" -> TraceQuality.radianceCache = Boolean.parseBoolean(value);
                case "mobs" -> OffViewMobs.range = OffViewMobs.Range.parse(value);
                case "pbr" -> TraceQuality.pbrPacks = Boolean.parseBoolean(value);
                case "relief" -> TraceQuality.relief = Float.parseFloat(value);
                case "parallax" -> TraceQuality.parallax = Integer.parseInt(value);
                case "reach" -> TraceQuality.lightReach = Float.parseFloat(value);
                case "solidFarLeaves" -> TraceQuality.solidFarLeaves = Boolean.parseBoolean(value);
                case "leafScatter" -> TraceQuality.leafScatter = Float.parseFloat(value);
                case "leafLight" -> TraceQuality.leafLight = Float.parseFloat(value);
                case "sway" -> SwayClock.distance = SwayClock.clamp(Integer.parseInt(value));
                case "upscaler" -> UpscalePass.kind = UpscalePass.Kind.parse(value);
                case "f3" -> {
                    var f3 = net.minecraft.client.Minecraft.getInstance().getDebugOverlay();
                    if (f3.showDebugScreen() != value.equals("1")) f3.toggleOverlay();
                }
                case "window" -> {   // WxH: the picture is made again at another size while the game runs
                    String[] wh = value.split("x");
                    org.lwjgl.glfw.GLFW.glfwSetWindowSize(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(), Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
                }
                case "frameGen" -> net.vulkanmod.halcyon.rt.FrameGen.kind = net.vulkanmod.halcyon.rt.FrameGen.Kind.parse(value);
                case "multiplier" -> net.vulkanmod.halcyon.rt.FrameGen.multiplier = Integer.parseInt(value);
                case "quality" -> UpscalePass.quality = UpscaleQuality.parse(value);
                case "denoiser" -> DenoisePass.kind = DenoisePass.Kind.parse(value);
                case "view" -> net.vulkanmod.halcyon.rt.PrimaryPass.debugView = net.vulkanmod.halcyon.rt.PrimaryPass.parseView(value);
                case "far" -> net.vulkanmod.halcyon.rt.PrimaryPass.farMode(Integer.parseInt(value));
                case "farDistance" -> FarQuality.chunks = FarQuality.distance(Integer.parseInt(value));
                case "farAhead" -> FarQuality.ahead = FarQuality.ahead(Integer.parseInt(value));
                case "farDetail" -> FarQuality.detail = FarQuality.Detail.parse(value);
                case "farCaves" -> FarQuality.caves = Boolean.parseBoolean(value);
                case "farTextures" -> FarQuality.textures = FarQuality.textures(Integer.parseInt(value));
                case "farHalved" -> FarQuality.textureHalved = FarQuality.halved(Integer.parseInt(value));
                case "weather" -> net.vulkanmod.halcyon.rt.PrimaryPass.fixWeather(value);
                case "cloudQuality" -> SkyQuality.clouds = SkyQuality.Clouds.parse(value);
                case "cloudResolution" -> SkyQuality.cloudRes = SkyQuality.CloudRes.parse(value);
                case "hazeQuality" -> SkyQuality.haze = SkyQuality.Haze.parse(value);
                case "fog" -> SkyQuality.fog = SkyQuality.Fog.parse(value);
                case "wetGround" -> SkyQuality.wetGround = Boolean.parseBoolean(value);
                case "netherSmoke" -> SkyQuality.smoke = SkyQuality.NetherSmoke.parse(value);
                case "precipitation" -> SkyQuality.precipitation = SkyQuality.Precipitation.parse(value);
                case "clouds" -> net.vulkanmod.halcyon.rt.PrimaryPass.clouds(Integer.parseInt(value));
                case "waves" -> WaterQuality.waves = WaterQuality.Waves.parse(value);
                case "waterRelief" -> WaterQuality.relief = WaterQuality.Relief.parse(value);
                case "ripples" -> WaterQuality.ripples = WaterQuality.Ripples.parse(value);
                case "waterLight" -> WaterQuality.light = Boolean.parseBoolean(value);
                case "waterShafts" -> WaterQuality.shafts = Boolean.parseBoolean(value);
                case "still" -> still = Boolean.parseBoolean(value);
                case "moving" -> moving = Boolean.parseBoolean(value);
                case "late" -> late = Integer.parseInt(value);
                case "burst" -> burst = Integer.parseInt(value);
                case "gap" -> gap = Integer.parseInt(value);
                case "alive" -> alive = value.equals("1");
                case "wind" -> wind = value.equals("1");
                case "rep" -> {}   // a second run of the same scene under its own name (tools/tests.py)
                default -> throw new IllegalArgumentException("unknown scene setting " + key);
            }
        });
        if (packs != TraceQuality.pbrPacks) net.vulkanmod.halcyon.material.PbrAtlas.switched();
    }
}
