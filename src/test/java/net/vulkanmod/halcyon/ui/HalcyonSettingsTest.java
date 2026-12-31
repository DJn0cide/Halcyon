package net.vulkanmod.halcyon.ui;

import net.vulkanmod.halcyon.rt.ExposurePass;
import net.vulkanmod.halcyon.rt.FarQuality;
import net.vulkanmod.halcyon.rt.OffViewMobs;
import net.vulkanmod.halcyon.rt.SkyQuality;
import net.vulkanmod.halcyon.rt.WaterQuality;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.halcyon.rt.UpscalePass;
import net.vulkanmod.halcyon.rt.UpscaleQuality;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HalcyonSettingsTest {
    @Test
    void savedValuesComeBack() {
        UpscalePass.kind = UpscalePass.Kind.FSR4;
        UpscalePass.quality = UpscaleQuality.PERFORMANCE;
        ExposurePass.manual = true;
        ExposurePass.compensation = -1.25f;
        String json = HalcyonSettings.current().toString();
        UpscalePass.kind = UpscalePass.Kind.OFF;
        UpscalePass.quality = UpscaleQuality.NATIVE;
        ExposurePass.manual = false;
        ExposurePass.compensation = 0f;
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(UpscalePass.Kind.FSR4, UpscalePass.kind);
        assertEquals(UpscaleQuality.PERFORMANCE, UpscalePass.quality);
        assertTrue(ExposurePass.manual);
        assertEquals(-1.25f, ExposurePass.compensation);
    }

    @Test
    void mobsOutOfViewAreKeptByName() {
        OffViewMobs.range = OffViewMobs.Range.HALF;
        var kept = HalcyonSettings.current();
        OffViewMobs.range = OffViewMobs.Range.OFF;
        HalcyonSettings.apply(kept);
        assertEquals(OffViewMobs.Range.HALF, OffViewMobs.range);
        HalcyonSettings.apply(HalcyonSettings.read("{\"offViewMobs\": 3}"));   // a wrong type changes nothing
        assertEquals(OffViewMobs.Range.HALF, OffViewMobs.range);
        OffViewMobs.range = OffViewMobs.Range.FULL;
    }

    @Test
    void realFarLandIsKept() {
        assertEquals(2, FarQuality.ahead);
        FarQuality.ahead = 1;
        var kept = HalcyonSettings.current();
        FarQuality.ahead = 2;
        HalcyonSettings.apply(kept);
        assertEquals(1, FarQuality.ahead);
        HalcyonSettings.apply(HalcyonSettings.read("{\"farAhead\": 9}"));
        assertEquals(2, FarQuality.ahead);
        HalcyonSettings.apply(HalcyonSettings.read("{\"farAhead\": \"sometimes\"}"));
        assertEquals(2, FarQuality.ahead);
    }

    @Test
    void lampReachIsKeptByName() {
        TraceQuality.lightReach = TraceQuality.REACH_NEAR;
        String json = HalcyonSettings.current().toString();
        TraceQuality.lightReach = TraceQuality.REACH_FAR;
        HalcyonSettings.apply(HalcyonSettings.read("{\"lampReach\": \"endless\"}"));
        assertEquals(TraceQuality.REACH_FAR, TraceQuality.lightReach);
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(TraceQuality.REACH_NEAR, TraceQuality.lightReach);
        TraceQuality.lightReach = TraceQuality.REACH_FAR;
    }

    @Test
    void skyIsKeptByName() {
        assertEquals(SkyQuality.Clouds.HIGH, SkyQuality.clouds);
        assertEquals(SkyQuality.Haze.HIGH, SkyQuality.haze);
        SkyQuality.clouds = SkyQuality.Clouds.OFF;
        SkyQuality.haze = SkyQuality.Haze.ULTRA;
        SkyQuality.fog = SkyQuality.Fog.LOW;
        SkyQuality.cloudRes = SkyQuality.CloudRes.HALF;
        String json = HalcyonSettings.current().toString();
        SkyQuality.cloudRes = SkyQuality.CloudRes.THREE_QUARTERS;
        SkyQuality.clouds = SkyQuality.Clouds.HIGH;
        SkyQuality.haze = SkyQuality.Haze.HIGH;
        SkyQuality.fog = SkyQuality.Fog.HIGH;
        HalcyonSettings.apply(HalcyonSettings.read("{\"cloudQuality\": 3, \"hazeQuality\": \"thick\", \"fogQuality\": \"soup\"}"));
        assertEquals(SkyQuality.Fog.HIGH, SkyQuality.fog);
        assertEquals(SkyQuality.Clouds.HIGH, SkyQuality.clouds);
        assertEquals(SkyQuality.Haze.HIGH, SkyQuality.haze);
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(SkyQuality.Clouds.OFF, SkyQuality.clouds);
        assertEquals(SkyQuality.Haze.ULTRA, SkyQuality.haze);
        assertEquals(SkyQuality.Fog.LOW, SkyQuality.fog);
        assertEquals(SkyQuality.CloudRes.HALF, SkyQuality.cloudRes);
        SkyQuality.cloudRes = SkyQuality.CloudRes.THREE_QUARTERS;
        SkyQuality.fog = SkyQuality.Fog.HIGH;
        SkyQuality.clouds = SkyQuality.Clouds.HIGH;
        SkyQuality.haze = SkyQuality.Haze.HIGH;
    }

    @Test
    void lightInWaterIsKept() {
        WaterQuality.light = false;
        WaterQuality.shafts = false;
        String saved = HalcyonSettings.current().toString();
        WaterQuality.light = WaterQuality.shafts = true;
        try {
            HalcyonSettings.apply(HalcyonSettings.read(saved));
            assertFalse(WaterQuality.light);
            assertFalse(WaterQuality.shafts);
        } finally {
            WaterQuality.light = WaterQuality.shafts = true;
        }
    }

    @Test
    void ripplesAreKept() {
        assertEquals(WaterQuality.Ripples.HIGH, WaterQuality.ripples);
        assertEquals(32, WaterQuality.rippleDistance);
        WaterQuality.ripples = WaterQuality.Ripples.OFF;
        WaterQuality.rippleDistance = 64;
        String saved = HalcyonSettings.current().toString();
        WaterQuality.ripples = WaterQuality.Ripples.HIGH;
        WaterQuality.rippleDistance = 32;
        try {
            HalcyonSettings.apply(HalcyonSettings.read(saved));
            assertEquals(WaterQuality.Ripples.OFF, WaterQuality.ripples);
            assertEquals(64, WaterQuality.rippleDistance);
        } finally {
            WaterQuality.ripples = WaterQuality.Ripples.HIGH;
            WaterQuality.rippleDistance = 32;
        }
    }

    @Test
    void shortWavesAreKept() {
        assertEquals(WaterQuality.Relief.DISPLACEMENT, WaterQuality.relief);
        WaterQuality.relief = WaterQuality.Relief.OFF;
        String saved = HalcyonSettings.current().toString();
        WaterQuality.relief = WaterQuality.Relief.DISPLACEMENT;
        try {
            HalcyonSettings.apply(HalcyonSettings.read(saved));
            assertEquals(WaterQuality.Relief.OFF, WaterQuality.relief);
        } finally {
            WaterQuality.relief = WaterQuality.Relief.DISPLACEMENT;
        }
    }

    @Test
    void wavesAreKept() {
        assertEquals(WaterQuality.Waves.HIGH, WaterQuality.waves);
        WaterQuality.waves = WaterQuality.Waves.FLAT;
        String json = HalcyonSettings.current().toString();
        WaterQuality.waves = WaterQuality.Waves.HIGH;
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(WaterQuality.Waves.FLAT, WaterQuality.waves);
        WaterQuality.waves = WaterQuality.Waves.HIGH;
    }

    @Test
    void wetGroundIsKept() {
        assertTrue(SkyQuality.wetGround);
        SkyQuality.wetGround = false;
        String json = HalcyonSettings.current().toString();
        SkyQuality.wetGround = true;
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertFalse(SkyQuality.wetGround);
        SkyQuality.wetGround = true;
    }

    @Test
    void rainQualityIsKeptByName() {
        assertEquals(SkyQuality.Precipitation.HIGH, SkyQuality.precipitation);
        SkyQuality.precipitation = SkyQuality.Precipitation.LOW;
        assertEquals(SkyQuality.NetherSmoke.NORMAL, SkyQuality.smoke);
        SkyQuality.smoke = SkyQuality.NetherSmoke.THICK;
        String json = HalcyonSettings.current().toString();
        SkyQuality.precipitation = SkyQuality.Precipitation.HIGH;
        SkyQuality.smoke = SkyQuality.NetherSmoke.NORMAL;
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(SkyQuality.Precipitation.LOW, SkyQuality.precipitation);
        assertEquals(SkyQuality.NetherSmoke.THICK, SkyQuality.smoke);
        SkyQuality.smoke = SkyQuality.NetherSmoke.NORMAL;
        HalcyonSettings.apply(HalcyonSettings.read("{\"precipitationQuality\": \"torrential\"}"));
        assertEquals(SkyQuality.Precipitation.HIGH, SkyQuality.precipitation);
    }

    @Test
    void parallaxIsKeptByName() {
        assertEquals(2, TraceQuality.parallax);   // the default: with silhouettes
        TraceQuality.parallax = 1;
        String json = HalcyonSettings.current().toString();
        TraceQuality.parallax = 0;
        HalcyonSettings.apply(HalcyonSettings.read("{\"parallax\": \"deep\"}"));
        HalcyonSettings.apply(HalcyonSettings.read("{\"parallax\": 2}"));
        assertEquals(0, TraceQuality.parallax);
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertEquals(1, TraceQuality.parallax);
        TraceQuality.parallax = 2;
    }

    @Test
    void packSettingsComeBack() {
        TraceQuality.pbrPacks = false;
        TraceQuality.relief = 0.5f;
        String json = HalcyonSettings.current().toString();
        TraceQuality.pbrPacks = true;
        TraceQuality.relief = 1f;
        HalcyonSettings.apply(HalcyonSettings.read("{\"pbrPacks\": 1, \"relief\": \"deep\"}"));   // wrong types change nothing
        assertTrue(TraceQuality.pbrPacks);
        assertEquals(1f, TraceQuality.relief);
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertFalse(TraceQuality.pbrPacks);
        assertEquals(0.5f, TraceQuality.relief);
        HalcyonSettings.apply(HalcyonSettings.read("{\"relief\": 9}"));
        assertEquals(2f, TraceQuality.relief);
        TraceQuality.pbrPacks = true;
        TraceQuality.relief = 1f;
    }

    @Test
    void radianceCacheComesBack() {
        TraceQuality.radianceCache = false;
        String json = HalcyonSettings.current().toString();
        TraceQuality.radianceCache = true;
        HalcyonSettings.apply(HalcyonSettings.read("{\"radianceCache\": \"no\"}"));
        assertTrue(TraceQuality.radianceCache);
        HalcyonSettings.apply(HalcyonSettings.read(json));
        assertFalse(TraceQuality.radianceCache);
        TraceQuality.radianceCache = true;
    }

    @Test
    void brokenOrWrongValuesKeepTheCurrentOnes() {
        UpscalePass.kind = UpscalePass.Kind.BILINEAR;
        ExposurePass.compensation = 0.5f;
        HalcyonSettings.apply(HalcyonSettings.read("not json {"));
        HalcyonSettings.apply(HalcyonSettings.read("{\"upscaler\": 3, \"exposureCompensation\": \"high\"}"));
        assertEquals(UpscalePass.Kind.BILINEAR, UpscalePass.kind);
        assertEquals(0.5f, ExposurePass.compensation);
        HalcyonSettings.apply(HalcyonSettings.read("{\"exposureCompensation\": 99}"));
        assertEquals(3f, ExposurePass.compensation);
    }
}
