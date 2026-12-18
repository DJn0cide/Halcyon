package net.vulkanmod.halcyon.rt;

/**
 * One instance a source gives the scene: a built bottom-level structure (device address), its 3x4 row-major transform
 * into TLAS space (world space minus the rebase origin), the visibility mask and a custom index the shaders read back.
 */
public record AccelInstance(long blas, float[] transform, int mask, int customIndex) {}
