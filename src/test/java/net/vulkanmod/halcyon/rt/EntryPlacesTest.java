package net.vulkanmod.halcyon.rt;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Chunk instances keep the place of their shading entries, and no two ever share one. */
class EntryPlacesTest {
    private static AccelInstance of(int geoms) { return new AccelInstance(1, new float[12], 1, 0, new long[geoms], 20); }

    private static void check(EntryPlaces p, List<AccelInstance> all) {
        boolean[] used = new boolean[p.top()];
        for (int i = 0; i < all.size(); i++)
            for (int g = 0; g < all.get(i).geoms().length; g++) {
                assertFalse(used[p.at(i) + g], "shared entry");
                used[p.at(i) + g] = true;
            }
    }

    @Test
    void othersStayWhereTheyAreWhenOneChanges() {
        EntryPlaces p = new EntryPlaces();
        List<AccelInstance> all = new ArrayList<>(List.of(of(3), of(5), of(2)));
        p.lay(all);
        int a = p.at(0), c = p.at(2);
        all.set(1, of(40));
        p.lay(all);
        assertEquals(a, p.at(0));
        assertEquals(c, p.at(2));
        check(p, all);
    }

    @Test
    void neverSharedAndNeverMuchLargerThanNeeded() {
        EntryPlaces p = new EntryPlaces();
        Random r = new Random(7);
        List<AccelInstance> all = new ArrayList<>();
        for (int round = 0; round < 3000; round++) {
            for (int k = 0; k < 20; k++) {
                int what = r.nextInt(3);
                if (what == 0 || all.isEmpty()) all.add(of(r.nextInt(30)));
                else if (what == 1) all.set(r.nextInt(all.size()), of(r.nextInt(30)));
                else if (all.size() > 1) { AccelInstance last = all.removeLast(); all.set(r.nextInt(all.size()), last); }
            }
            p.lay(all);
            if (round % 50 == 0) check(p, all);
            int need = all.stream().mapToInt(i -> i.geoms().length).sum();
            assertTrue(p.top() <= 2 * need + 4096 + 4 * all.size());
        }
    }
}
