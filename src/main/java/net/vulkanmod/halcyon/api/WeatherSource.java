package net.vulkanmod.halcyon.api;

/**
 * The state of the air in the world the player is in, from whoever knows it: entry point "halcyon:weather". It says how warm, damp and restless the air is; Halcyon decides what
 * that looks like. {@link #fill} is called on a worker thread, for a single point also on the render thread at the same time, and must give the same answer for the same question, always.
 * No Minecraft class here: other mods compile against a copy of this file.
 */
public interface WeatherSource {
    /** Numbers a point, in this order. degC near the height GROUND, and never above it. */
    int TEMPERATURE = 0, DEW_POINT = 1;
    /** Relative humidity at the height of low, middle and high cloud, 0 to 1. */
    int HUMIDITY_LOW = 2, HUMIDITY_MID = 3, HUMIDITY_HIGH = 4;
    /** -1 sinking to 1 rising; how much taller a rising parcel would grow, 0 to 1; thunderstorm, 0 to 1. */
    int RISING = 5, INSTABILITY = 6, STORM = 7;
    /** A warm layer that holds rising air down: real metres above the ground, 0 to 1. */
    int LID_HEIGHT = 8, LID_STRENGTH = 9;
    /** The wind one feels, blocks a second, near the ground and high up. */
    int WIND_X = 10, WIND_Z = 11, WIND_HIGH_X = 12, WIND_HIGH_Z = 13;
    /** The steady wind that carries patterns: it changes with the place only. */
    int CARRY_X = 14, CARRY_Z = 15, CARRY_HIGH_X = 16, CARRY_HIGH_Z = 17;
    /** Rain, or snow where it is cold, 0 to 1; mean height of the land around, y; share of open water around, 0 to 1; how much of the land plants cover, 0 to 1. */
    int RAIN = 18, GROUND = 19, WATER = 20, PLANTS = 21;
    /** Height of the low land for some kilometres around, y: clouds hang over it, so mountains reach through them. */
    int LOWLAND = 22;
    /** Of open water, degC; by how many degC air that cooled at the ground and ran into hollows is colder than TEMPERATURE. */
    int WATER_TEMPERATURE = 23, CHILL = 24;
    /** By how many degC the air between plants is nearer to its dew point than TEMPERATURE says: their shade, and what they breathe out. */
    int BREATH = 25;
    /** What is in the water of a place, 0 to 1 each: earth that clouds it, small plants that turn it green, clear brown peat. */
    int DIRT = 26, ALGAE = 27, PEAT = 28;
    int VALUES = 29;

    /** Can this world be asked now? Render thread. */
    boolean ready();

    /** The world's clock in real seconds at its normal pace; jumps when the time is set. Render thread. */
    double seconds();

    /** across x across points from x0, z0 on, x first, step blocks apart, VALUES numbers each. seconds may lie ahead of the clock. */
    void fill(double seconds, double x0, double z0, double step, int across, float[] out);

    /** Below which height, y, caves hold lakes of lava at a place; NaN: nobody knows. Render thread. */
    default double lava(double x, double z) { return Double.NaN; }
}
