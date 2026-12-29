package net.vulkanmod.halcyon.rt;

import java.util.Arrays;
import java.util.List;

/**
 * Where the geometry entries of each chunk instance stand in the shading table (SceneAccel). An instance keeps its place as long as they fit, so after a change
 * only what is new has to be written again, not the entries of everything behind it.
 */
final class EntryPlaces {
    /** By instance: its first entry, and how many fit there. */
    private int[] at = new int[1024], room = new int[1024];
    private int count, top;

    int at(int instance) { return at[instance]; }
    /** No entry stands at this place or behind it. */
    int top() { return top; }

    void lay(List<AccelInstance> all) {
        int n = all.size(), need = 0;
        if (n > at.length) { at = Arrays.copyOf(at, n * 2); room = Arrays.copyOf(room, n * 2); }
        for (int i = 0; i < n; i++) {
            int g = size(all.get(i));
            need += g;
            if (g > room[i]) give(i, g);
        }
        for (int i = n; i < count; i++) room[i] = 0;
        count = n;
        if (top > 2 * need + 4096) {         // more gaps than entries: close them
            top = 0;
            for (int i = 0; i < n; i++) give(i, size(all.get(i)));
        }
    }

    private void give(int i, int g) {
        room[i] = g + 3 & ~3;                // a little over: a rebuilt chunk often has a piece more
        at[i] = top;
        top += room[i];
    }

    private static int size(AccelInstance in) { return in.geoms() == null ? 0 : in.geoms().length; }
}
