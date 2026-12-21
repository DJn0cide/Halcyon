package net.vulkanmod.halcyon.ui;

import net.vulkanmod.halcyon.rt.ExposurePass;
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
