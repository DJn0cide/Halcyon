package com.farfield.api;

import com.farfield.core.FarTile;
import com.farfield.core.FarView;

import java.util.List;

/**
 * The far terrain of the Overworld being played, for whoever draws it. Null while there is none (no Geoforge planet, or a world on another machine).
 * Every method may be called from any thread.
 */
public interface FarWorld {
    /** The planet's radius in blocks: at a distance d the land lies d * d / (2 * radius) lower. */
    double planetRadius();

    /** World height of the lowest block. */
    int floor();

    /** Takes a finished tile, on a worker thread. */
    interface Ready { void tile(FarTile tile, boolean rough); }

    /**
     * Makes tiles: first a rough version of every place in {@code quick} (a few milliseconds each), then the real one of those in {@code full},
     * each list in its order. Whatever was asked for before and has not been started is dropped. A tile that could not be made comes empty.
     */
    void request(List<FarView.Place> quick, List<FarView.Place> full, Ready ready);

    static FarWorld current() { return Current.world; }

    /** Farfield's side. */
    static void set(FarWorld world) { Current.world = world; }

    final class Current {
        private static volatile FarWorld world;
        private Current() {}
    }
}
