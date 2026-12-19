package net.vulkanmod.halcyon.rt;

/**
 * The planet the sky is drawn for. A stand-in for Farfield's world interface (docs/VERSION-1.md, "Planet curve and Geoforge"):
 * the radius is never hard-coded in the passes, they ask here, and only this class changes when Farfield provides it.
 * Dev value: -Dhalcyon.rt.planetRadius=<blocks>, default 398,000 (Geoforge's default world scale).
 */
public final class PlanetModel {
    /** The Earth radius the atmosphere LUTs are written in (km). */
    public static final double EARTH_RADIUS_KM = 6360.0;
    /** World height of the planet's surface (sea level): camera altitude is measured from it. */
    public static final double SURFACE_Y = 63.0;

    private PlanetModel() {}

    public static double radiusBlocks() { return Double.parseDouble(System.getProperty("halcyon.rt.planetRadius", "398000")); }

    /** Earth kilometres one block stands for: the world is a scaled-down Earth, so the Earth-sized atmosphere shrinks with it. */
    public static double blockKm() { return EARTH_RADIUS_KM / radiusBlocks(); }

    /** Camera distance from the planet's centre in LUT kilometres, for a camera at world height y. */
    public static double cameraRadiusKm(double y) { return EARTH_RADIUS_KM + Math.max(0.5, y - SURFACE_Y) * blockKm(); }
}
