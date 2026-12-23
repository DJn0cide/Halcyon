package net.vulkanmod.halcyon.material;

/**
 * One row of the material table (docs/plans/M2/design.md). Rows are shared: many block states map to one row, and
 * the row number is what a vertex stores. Fields marked "reserved" are not read by anything yet; they exist so
 * translucent foliage (M3 3.2) and subsurface scattering (later) need no new vertex format or table layout.
 *
 * @param roughness       0 = mirror, 1 = fully rough; bounce spread follows it
 * @param metal           0 or 1 (reflection tinted by the albedo)
 * @param emission        block light level 0..15
 * @param medium          what a ray is travelling through behind this surface
 * @param absorption      per-block absorption in the medium, 0..255 per colour channel (water, glass, ice)
 * @param flags           FLAG_* bits
 * @param translucency    reserved: 0..255, light passing through thin material such as leaves
 * @param scatterColor    reserved: packed RGB of light scattered inside the material
 * @param scatterDistance reserved: 0..255, how far scattered light travels
 */
public record Material(int roughness, int metal, int emission, Medium medium, int absorption, int flags,
                       int translucency, int scatterColor, int scatterDistance) {
    public enum Medium { NONE, WATER, GLASS, ICE, SLIME }

    /** Leaves: their quads stay in their own range of the section buffer (M4 moving foliage). */
    public static final int FLAG_FOLIAGE = 1;
    public static final int FLAG_LEAVES = 2;

    /** Bits 2 to 4: how much a ray turns when it enters (frosted ice), 0 none, then 0.02 x 2^level (shade.comp, frostOf). From level 3 on part of the light stops at the surface: milky. */
    public static final int FROST_SHIFT = 2, FROST_MASK = 7 << FROST_SHIFT, MILKY = 3;

    public int frost() { return (flags & FROST_MASK) >> FROST_SHIFT; }

    public static final Material DEFAULT = new Material(204, 0, 0, Medium.NONE, 0, 0, 0, 0, 0);

    public Material withEmission(int level) {
        return new Material(roughness, metal, level, medium, absorption, flags, translucency, scatterColor, scatterDistance);
    }
}
