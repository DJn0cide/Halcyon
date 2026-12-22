package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The light tree (docs/plans/M5/lights.md, 5.1): what the shader walks holds every glowing block once, inside bounds that never lie. */
class LightTreeTest {
    private static final int W = LightTree.WRAP;

    private static LightTree tree() {
        LightTree t = new LightTree(14f);
        t.colour(0, 0xFF8C33);
        t.colour(1, 0x4DB3FF);
        return t;
    }

    /** World blocks of the tree as "x y z level colour" (wrapped), reached from the root; checks each entry's bounds, power and level on the way. */
    private static Map<String, Integer> walk(LightTree t) {
        Map<String, Integer> out = new HashMap<>();
        for (int i = 0; i < t.rootCount; i++) entry(t, t.rootAt + i, out, 0);
        return out;
    }

    private static List<double[]> entry(LightTree t, int at, Map<String, Integer> out, int depth) {
        assertTrue(depth < 12);
        int a = t.words[at * 4], b = t.words[at * 4 + 1], c = t.words[at * 4 + 2];
        double x0 = a & 4095, y0 = a >>> 12 & 4095, z0 = a >>> 24 | (b & 15) << 8;
        int sx = b >>> 4 & 2047, sy = b >>> 15 & 2047, sz = b >>> 26 | c >>> 27 << 6;
        int level = t.words[at * 4 + 3] & 15, list = c & 0x3FFFFF, n = c >>> 23 & 15;
        assertTrue(n >= 1 && n <= 8);
        List<double[]> all = new ArrayList<>();
        if ((c & LightTree.LEAF_BIT) != 0) {
            int s = t.words[list * 4], ox = (s & 255) * 16, oy = (s >> 8 & 255) * 16, oz = (s >> 16) * 16;
            for (int i = 0; i < n; i++) {
                int m = t.words[list * 4 + 1 + i], x = ox + (m & 15), y = oy + (m >> 4 & 15), z = oz + (m >> 8 & 15), l = m >> 12 & 15;
                out.merge(x + " " + y + " " + z + " " + l + " " + (m >>> 16), 1, Integer::sum);
                all.add(new double[]{x + 0.5, y + 0.5, z + 0.5, 14 * LightTree.weight(l) * (m >>> 16 == 0 ? (255 + 140 + 51) / 255.0 : (77 + 179 + 255) / 255.0), l});
            }
        } else for (int i = 0; i < n; i++) all.addAll(entry(t, list + i, out, depth + 1));
        double power = 0;
        int max = 0, fx = 0, fy = 0, fz = 0;
        for (double[] m : all) {
            double x = above(m[0], x0), y = above(m[1], y0), z = above(m[2], z0);
            assertTrue(x < sx + 1 && y < sy + 1 && z < sz + 1, "a block lies outside its entry");
            fx = Math.max(fx, (int) x); fy = Math.max(fy, (int) y); fz = Math.max(fz, (int) z);
            power += m[3];
            max = Math.max(max, (int) m[4]);
        }
        assertEquals(power, Float.intBitsToFloat(t.words[at * 4 + 3]), power * 1e-4);
        assertEquals(max, level);
        assertEquals(List.of(sx, sy, sz), List.of(fx, fy, fz), "the box is not tight");
        return all;
    }

    private static double above(double v, double corner) { return v - corner - W * Math.floor((v - corner) / W); }

    private static String name(int x, int y, int z, int l, int c) { return Math.floorMod(x, W) + " " + Math.floorMod(y, W) + " " + Math.floorMod(z, W) + " " + l + " " + c; }

    /** Puts blocks (x, y, z, level, colour) into their sections. */
    private static Map<String, Integer> fill(LightTree t, List<int[]> blocks) {
        Map<List<Integer>, List<Integer>> by = new HashMap<>();
        Map<String, Integer> want = new HashMap<>();
        for (int[] b : blocks) {
            by.computeIfAbsent(List.of(b[0] >> 4, b[1] >> 4, b[2] >> 4), k -> new ArrayList<>()).add(LightTree.pack(b[0] & 15, b[1] & 15, b[2] & 15, b[3], b[4]));
            want.put(name(b[0], b[1], b[2], b[3], b[4]), 1);
        }
        by.forEach((k, v) -> t.set(k.get(0), k.get(1), k.get(2), v.stream().mapToInt(i -> i).toArray()));
        t.commit();
        return want;
    }

    private static List<int[]> random(Random r, int n, int ox, int oy, int oz, int spread) {
        Map<String, int[]> m = new HashMap<>();
        while (m.size() < n) {
            int[] b = {ox + r.nextInt(spread), oy + r.nextInt(spread / 4 + 1), oz + r.nextInt(spread), 1 + r.nextInt(15), r.nextInt(2)};
            m.put(b[0] + " " + b[1] + " " + b[2], b);
        }
        return new ArrayList<>(m.values());
    }

    @Test
    void aFewLampsSitAtTheRoot() {
        LightTree t = tree();
        var want = fill(t, List.of(new int[]{3, 70, -5, 14, 0}, new int[]{200, 70, -5, 15, 1}, new int[]{-300, 10, 90, 7, 0}));
        assertEquals(want, walk(t));
        assertEquals(3, t.rootCount);
        for (int i = 0; i < 3; i++) assertTrue((t.words[(t.rootAt + i) * 4 + 2] & LightTree.LEAF_BIT) != 0, "each is a leaf right away");
    }

    @Test
    void everyBlockIsFoundOnce() {
        Random r = new Random(5);
        for (int[] o : new int[][]{{-260, -500, -260}, {3840, 600, -1860}, {2040, 1500, 4090}, {29_999_000, 0, -29_999_000}}) {
            LightTree t = tree();
            assertEquals(fill(t, random(r, 3000, o[0], o[1], o[2], 500)), walk(t));
            assertEquals(3000, t.emitters);
        }
    }

    @Test
    void changesLeaveNothingBehind() {
        Random r = new Random(9);
        LightTree t = tree();
        Map<List<Integer>, int[]> have = new HashMap<>();
        for (int step = 0; step < 4000; step++) {
            int sx = r.nextInt(12) - 6, sy = r.nextInt(5) - 2, sz = r.nextInt(12) - 6, n = r.nextInt(3) == 0 ? 0 : 1 + r.nextInt(r.nextInt(4) == 0 ? 300 : 9);
            Set<Integer> places = new HashSet<>();
            while (places.size() < n) places.add(r.nextInt(4096));
            int[] b = places.stream().mapToInt(p -> p | (1 + p % 15) << 12 | p % 2 << 16).toArray();
            t.set(sx, sy, sz, b);
            if (n == 0) have.remove(List.of(sx, sy, sz));
            else have.put(List.of(sx, sy, sz), b);
            if (step % 7 == 0) t.commit();
            if (step % 500 == 499) {
                t.commit();
                Map<String, Integer> want = new HashMap<>();
                have.forEach((k, v) -> { for (int m : v) want.put(name(k.get(0) * 16 + (m & 15), k.get(1) * 16 + (m >> 4 & 15), k.get(2) * 16 + (m >> 8 & 15), m >> 12 & 15, m >>> 16), 1); });
                assertEquals(want, walk(t));
            }
        }
        t.clear();
        assertEquals(0, t.rootCount);
        assertEquals(0, t.usedUnits);
        assertFalse(t.commit());
    }

    @Test
    void onlyChangedPagesAreNew() {
        LightTree t = tree();
        fill(t, random(new Random(3), 40000, 0, 0, 0, 500));
        int before = t.version;
        t.set(3, 3, 3, new int[]{LightTree.pack(1, 2, 3, 14, 0)});
        assertTrue(t.commit());
        int pages = 0;
        for (int p = 0; p < t.size() / LightTree.PAGE; p++) if (t.pageVersion[p] > before) pages++;
        assertTrue(pages > 0 && pages < 14, pages + " pages of " + t.size() / LightTree.PAGE);
    }
}
