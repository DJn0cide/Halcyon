package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What decides between ray tracing and the plain-raster fallback (docs/base). */
class RtSupportTest {
    private static final Set<String> ALL = Set.copyOf(RtSupport.EXTENSIONS);

    @Test
    void nothingMissingOnACapableCard() {
        assertTrue(RtSupport.missing(ALL, true, true, true).isEmpty());
    }

    @Test
    void namesEveryMissingExtensionAndFeature() {
        assertEquals(List.of("VK_KHR_acceleration_structure", "VK_KHR_ray_query", "VK_KHR_deferred_host_operations",
                        "accelerationStructure", "rayQuery", "bufferDeviceAddress"),
                RtSupport.missing(Set.of(), false, false, false));
    }

    @Test
    void anExtensionWithoutItsFeatureIsNotEnough() {
        assertEquals(List.of("rayQuery"), RtSupport.missing(ALL, true, false, true));
    }
}
