package net.vulkanmod.halcyon.material;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** LabPBR texels into the packed maps, and what averaging does to them. */
class PbrAtlasTest {
    private static PbrAtlas.Maps maps(int w, int h) {
        PbrAtlas.Maps m = new PbrAtlas.Maps();
        m.w = w;
        m.h = h;
        m.s = new float[w * h * 4];
        m.n = new float[w * h * 5];
        for (int i = 0; i < w * h; i++) {
            PbrAtlas.readMaterial(215, 10, 255, m.s, i * 4);
            PbrAtlas.readNormal(128, 128, 255, 200, m.n, i * 5);
        }
        return m;
    }

    @Test
    void smoothnessBecomesRoughnessAndAlpha255MeansNoGlow() {
        int t = maps(1, 1).material(0);
        assertEquals(40, t & 255, 1);   // 255 - 215
        assertEquals(0, t >> 8 & 255);
        assertEquals(0, t >> 16 & 255);
        assertTrue(t >>> 24 > 0);
    }

    @Test
    void metalsAndUnsaidReflectance() {
        float[] to = new float[4];
        PbrAtlas.readMaterial(200, 231, 100, to, 0);
        assertEquals(1f, to[1]);
        assertEquals(100 / 254f, to[2], 1e-6);
        PbrAtlas.readMaterial(200, 0, 255, to, 0);
        assertEquals(0.2f, to[3], 1e-6);   // sqrt 0.04
    }

    @Test
    void flatStaysFlatAtEveryLevel() {
        PbrAtlas.Maps m = maps(4, 4);
        int first = m.normal(0), rough = m.material(0);
        assertEquals(128, first & 255);
        assertEquals(128, first >> 8 & 255);
        assertEquals(first, m.half().half().normal(0));
        assertEquals(rough, m.half().half().material(0));
    }

    @Test
    void lostReliefBecomesRoughness() {
        PbrAtlas.Maps m = maps(2, 1);
        PbrAtlas.readNormal(200, 128, 255, 200, m.n, 0);
        PbrAtlas.readNormal(55, 128, 255, 200, m.n, 5);
        assertTrue((m.half().material(0) & 255) > (m.material(0) & 255));
        assertEquals(128, m.half().normal(0) & 255, 1);
    }

    @Test
    void onlyTexturesARayCanWalkThroughGetASize() {
        assertEquals(1, PbrAtlas.sizeCode(16, 16, 48, 32));
        assertEquals(3, PbrAtlas.sizeCode(64, 64, 0, 128));
        assertEquals(0, PbrAtlas.sizeCode(16, 32, 0, 0));    // not square: an animation's strip
        assertEquals(0, PbrAtlas.sizeCode(24, 24, 0, 0));
        assertEquals(0, PbrAtlas.sizeCode(8, 8, 0, 0));
        assertEquals(0, PbrAtlas.sizeCode(128, 128, 0, 0));
        assertEquals(0, PbrAtlas.sizeCode(16, 16, 8, 0));    // it could not repeat by its bits (relief.glsl reliefStep)
    }

    @Test
    void heightsAreLiftedToTheFace() {
        PbrAtlas.Maps m = maps(2, 1);
        assertFalse(PbrAtlas.level(m.n));                    // all the same: nothing to look into
        PbrAtlas.readNormal(128, 128, 255, 100, m.n, 0);
        assertTrue(PbrAtlas.level(m.n));
        assertEquals(255, m.normal(1) >>> 24);
        assertEquals(155, m.normal(0) >>> 24, 1);
    }

    @Test
    void theSizeSharesAByteWithTheOcclusion() {
        PbrAtlas.Maps m = maps(1, 1);
        int without = m.normal(0) >> 16 & 255;
        m.size = 3;
        int with = m.normal(0) >> 16 & 255;
        assertEquals(0, without & 7);
        assertEquals(3, with & 7);
        assertEquals(without >> 3, with >> 3);
        assertEquals(31, with >> 3);
    }

    @Test
    void aTextureWithoutMapsSaysNothing() {
        PbrAtlas.Maps m = maps(1, 1);
        m.s = null;
        assertEquals(0, m.material(0));
        m.n = null;
        assertEquals(0, m.normal(0));
    }
}
