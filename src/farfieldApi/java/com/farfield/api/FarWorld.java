package com.farfield.api;

import com.farfield.core.FarTile;
import com.farfield.core.FarView;

import java.util.List;

/**
 * The far terrain of the Overworld being played, for whoever draws it. Null while there is none (no Geoforge planet, or a world on another machine).
 * Every method may be called from any thread.
 */
public interface FarWorld {
    /** How far a tile is: a rough look, the land without the structures nobody has built yet, everything. */
    int ROUGH = 0, LAND = 1, DONE = 2;
    /** Everything, for a place that was handed over before: its real chunks have changed. Takes the place of whatever is there. */
    int NEWER = 3;
    /** Tiles of coarser levels have no structures. */
    int LAST_WITH_STRUCTURES = 4;

    /** The planet's radius in blocks: at a distance d the land lies d * d / (2 * radius) lower. */
    double planetRadius();

    /** Degrees north of the equator at a block's z. */
    default double latitude(double z) { return 40; }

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

    static FarWorld current() { return Current.world; }

    /** Farfield's side. */
    static void set(FarWorld world) { Current.world = world; }

    final class Current {
        private static volatile FarWorld world;
        private Current() {}
    }
}
