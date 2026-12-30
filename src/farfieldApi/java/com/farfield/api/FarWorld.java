package com.farfield.api;

import com.farfield.core.FarTile;
import com.farfield.core.FarView;

import java.util.List;

/**
 * The far terrain of one of the worlds (dimensions) being played, for whoever draws it. There is none on another machine's worlds.
 * Every method may be called from any thread.
 */
public interface FarWorld {
    /** How far a tile is: a rough look, the land without the structures nobody has built yet, everything. */
    int ROUGH = 0, LAND = 1, DONE = 2;
    /** Everything, for a place that was handed over before: its real chunks have changed. Takes the place of whatever is there. */
    int NEWER = 3;
    /** Tiles of coarser levels have no structures. */
    int LAST_WITH_STRUCTURES = 4;

    /** The planet's radius in blocks: at a distance d the land lies d * d / (2 * radius) lower. So large that nothing bends where there is no planet. */
    double planetRadius();

    /** Degrees north of the equator at a block's z. */
    default double latitude(double z) { return 40; }

    /**
     * What the season does to the colour of plants at {@code across} x {@code across} x {@code high} points, x first, then z, then the height: yellow, orange, grey, 0 for each, 0 to 255.
     * False: there are no seasons here. Mixed as in Geoforge's {@code PlantSeason.mix}.
     */
    default boolean seasons(double x0, double z0, double step, int across, double y0, double yStep, int high, byte[] out) { return false; }

    /** How a block takes the season's colour: 0 not at all, 1 autumn, 2 evergreen, 3 grass; its autumn colour (0xRRGGBB) from bit 8 on. */
    default int plant(int blockState) { return 0; }

    /** World height of the lowest block. */
    int floor();

    /** Takes what is finished, on a worker thread. */
    interface Ready {
        void tile(FarTile tile, int stage);
        /** The place's LAND tile lacks nothing. */
        void done(FarView.Place place);
        /** Is this place still looked at? Only then a change is worth a new tile. */
        boolean wants(FarView.Place place);
    }

    /**
     * Makes tiles: first a rough version of every place in {@code quick} (a few milliseconds each), then the land of those in {@code full}, then the structures of
     * those in {@code built} (seconds), each list in its order. A place may be in several. Whatever was asked for before and has not been started is dropped.
     * A tile that could not be made comes empty. Places of level {@link FarTile#CAVES} + l are caves; they come whole at once ({@link #DONE}).
     */
    void request(List<FarView.Place> quick, List<FarView.Place> full, List<FarView.Place> built, Ready ready);

    /** How many threads make tiles, from now on; 0: as many as suit the processor. One that is at a tile finishes it first. */
    void threads(int count);

    /** Real chunks around the player, made apart from the world and kept as far land only: never, while the player stands still, whenever the game has time to spare. */
    int AHEAD_OFF = 0, AHEAD_IDLE = 1, AHEAD_ALWAYS = 2;
    default void ahead(int when) {}

    /** The caves of {@link FarTile#CAVES} are there. */
    default boolean caves() { return true; }

    /** @param dimension its id, as "minecraft:overworld"; null when there is no far land there */
    static FarWorld of(String dimension) { return Worlds.ALL.get(dimension); }

    /** Farfield's side; null takes it away. */
    static void set(String dimension, FarWorld world) { if (world == null) Worlds.ALL.remove(dimension); else Worlds.ALL.put(dimension, world); }

    final class Worlds {
        private static final java.util.Map<String, FarWorld> ALL = new java.util.concurrent.ConcurrentHashMap<>();
        private Worlds() {}
    }
}
