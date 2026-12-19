package net.vulkanmod.halcyon.rt;

/**
 * How chunk vertices are read as ray tracing geometry without copying them (docs/plans/M2, G0). A terrain vertex
 * stores each coordinate as a short s with x = s / 2048 + 4 (section-local blocks). The acceleration structure reads
 * them as R16G16B16A16_SNORM, n = s / 32767, so the geometry transform is x = n * SCALE + OFFSET.
 */
public final class ChunkAccelMath {
    public static final float SCALE = 32767f / 2048f;
    public static final float OFFSET = 4f;

    private ChunkAccelMath() {}

    /** The row-major 3x4 geometry transform (VkTransformMatrixKHR): scale and offset on each axis. */
    public static float[] vertexTransform() {
        return new float[]{SCALE, 0, 0, OFFSET, 0, SCALE, 0, OFFSET, 0, 0, SCALE, OFFSET};
    }

    /** What the vertex shader computes for a stored short. */
    public static float decode(short s) {
        return s / 2048f + OFFSET;
    }

    /** What the acceleration structure computes: SNORM conversion, then the geometry transform. */
    public static float asDecode(short s) {
        float n = Math.max(s / 32767f, -1f);
        return n * SCALE + OFFSET;
    }
}
