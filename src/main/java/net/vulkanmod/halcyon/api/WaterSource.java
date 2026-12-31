package net.vulkanmod.halcyon.api;

/**
 * The waves of the sea in the world the player is in, from whoever knows them: entry point "halcyon:water". The sea is a fixed set of wave trains; wind and depth only say how high each of them is at
 * a place, so nothing jumps and everybody sees the same sea. Without one Halcyon makes its own. Geoforge has a copy of this file: keep the two the same.
 */
public interface WaterSource {
    int TRAINS = 64;
    /** Strengths are known on places so many blocks apart and at moments so many seconds apart; between them they blend. */
    double PLACE = 2048, SLOT = 60;

    /** Can this world be asked now? Render thread. */
    boolean ready();

    /** The waves' clock, seconds: does not jump when the time of day is set. Render thread. */
    double seconds();

    /** Height of the flat sea, y. */
    double level();

    /** Radians a block along x and z and a second, and where each train starts: the height is the sum of strength * cos(kx x + kz z - omega t + phase). From the longest to the shortest. */
    void trains(double[] kx, double[] kz, double[] omega, double[] phase);

    /** The moment the weather is asked for, to be given to {@link #strengths}: the weather's clock less the waves'. Render thread. */
    double shift();

    /** How high each train is, blocks above the middle, at place (px, pz) * PLACE and moment slot * SLOT: TRAINS numbers. Any thread. */
    void strengths(long slot, double shift, int px, int pz, float[] out, int from);

    /** The same for a wind, blocks a second; rough: 0 steady, 1 from everywhere. */
    void strengths(double windX, double windZ, double rough, float[] out, int from);

    /** How high waves may get, trough to crest: across x across points from x0, z0 on, x first, step blocks apart; knows nothing of what players built. Any thread. */
    void limits(double x0, double z0, double step, int across, float[] out);

    /** The same for a place with so many blocks of water. */
    double limit(double depth);

    /**
     * How high waves may get in cells of 8 blocks, across x across from cell (x, z) on, x first, with what stands in the loaded water: whoever floats things on the waves knows it, and the picture must
     * not know better. Only asked while waves are drawn: things ride only then. False: not known, Halcyon looks for itself. Render thread, once a frame, always
     * with the same array: it still holds the last answer, and only what has changed need be written.
     */
    default boolean calm(int x, int z, int across, float[] out) { return false; }
}
