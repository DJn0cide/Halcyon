package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The compute shaders are assembled from a shared include (ShaderSource); a broken include would only show in the game. */
class ShaderSourceTest {
    @Test
    void includesAreExpandedInBothShaders() {
        for (String name : new String[]{"primary.comp", "shade.comp"}) {
            String src = ShaderSource.load(name);
            assertFalse(src.contains("#include"), name + " still has an include");
            assertTrue(src.contains("float visibility("), name + " lacks the shared visibility ray");
            assertTrue(src.contains("bool geometryBase("), name + " lacks the shared vertex access");
            assertEquals(1, src.split("#version", -1).length - 1, name + " must have exactly one #version");
        }
    }

    @Test
    void versionLineStaysFirst() {
        assertTrue(ShaderSource.load("shade.comp").startsWith("#version 460"));
    }
}
