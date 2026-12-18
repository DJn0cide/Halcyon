package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The acceleration structure must see chunk vertices where the vertex shader draws them. */
class ChunkAccelMathTest {
    @Test
    void asDecodeMatchesShaderDecodeEverywhereVerticesCanBe() {
        // Section-local coordinates run from about -4 to 20 blocks: shorts from -16384 to 16384 (and beyond for margin).
        for (int s = -24000; s <= 24000; s++) {
            assertEquals(ChunkAccelMath.decode((short) s), ChunkAccelMath.asDecode((short) s), 1e-4f, "s=" + s);
        }
    }

    @Test
    void transformIsRowMajorScaleAndOffset() {
        float[] m = ChunkAccelMath.vertexTransform();
        assertEquals(12, m.length);
        assertEquals(ChunkAccelMath.SCALE, m[0]);
        assertEquals(ChunkAccelMath.SCALE, m[5]);
        assertEquals(ChunkAccelMath.SCALE, m[10]);
        assertEquals(4f, m[3]);
        assertEquals(4f, m[7]);
        assertEquals(4f, m[11]);
        assertEquals(0f, m[1]);
    }
}
