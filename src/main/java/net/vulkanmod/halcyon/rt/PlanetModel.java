package net.vulkanmod.halcyon.rt;

/**
 * The planet the sky and the far land are drawn for: Farfield's (docs/VERSION-1.md, "Planet curve and Geoforge"), or without it one of
 * 398,000 blocks (Geoforge's default world scale). Dev value: -Dhalcyon.rt.planetRadius=<blocks>.
 */
public final class PlanetModel {
    /** The Earth radius the atmosphere LUTs are written in (km). */
    public static final double EARTH_RADIUS_KM = 6360.0;
    /** World height of the planet's surface (sea level): camera altitude is measured from it. */
    public static final double SURFACE_Y = 63.0;

    private PlanetModel() {}

    private static final double FIXED = Double.parseDouble(System.getProperty("halcyon.rt.planetRadius", "0"));

    public static double radiusBlocks() {
        if (FIXED > 0) return FIXED;
        double far = FarPass.planetRadius();
        return far > 0 ? far : 398_000;
    }

    /** Dev: a fixed latitude in degrees. */
    private static final double LATITUDE = Double.parseDouble(System.getProperty("halcyon.rt.latitude", "NaN"));
    /** Degrees north of the equator at a block's z: the planet's; 40 on a world that is none. */
    public static double latitude(double z) {
        if (!Double.isNaN(LATITUDE)) return LATITUDE;
        double far = FarPass.latitude(z);
        return Double.isNaN(far) ? 40 : far;
    }

    /** Earth kilometres one block stands for: the world is a scaled-down Earth, so the Earth-sized atmosphere shrinks with it. */
    public static double blockKm() { return EARTH_RADIUS_KM / radiusBlocks(); }

    /** Camera distance from the planet's centre in LUT kilometres, for a camera at world height y. */
    public static double cameraRadiusKm(double y) { return EARTH_RADIUS_KM + Math.max(0.5, y - SURFACE_Y) * blockKm(); }
}
