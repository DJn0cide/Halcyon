package net.vulkanmod.halcyon.rt;

/**
 * One instance a source gives the scene: a built bottom-level structure (device address), its 3x4 row-major transform
 * into TLAS space (world space minus the rebase origin), the visibility mask and a custom index the shaders read back.
 *
 * <p>For shading, {@code geoms} lists the device address of each geometry's first vertex (in the structure's geometry
 * order) and {@code stride} says how a vertex is laid out: {@link #STRIDE_CHUNK} (position, light, UV, colour, material
 * row), {@link #STRIDE_ENTITY} (EntityCapture: position, colour, UV, texture, vertex of last frame; quads) or 0 for no vertex data (docs/plans/M2/design.md, 2.6).
 */
public record AccelInstance(long blas, float[] transform, int mask, int customIndex, long[] geoms, int stride) {
    public static final int STRIDE_CHUNK = 20, STRIDE_ENTITY = 28;

    /** An instance with no vertex data for shading (fake far tile in the tests). */
    public AccelInstance(long blas, float[] transform, int mask, int customIndex) {
        this(blas, transform, mask, customIndex, null, 0);
    }
}
