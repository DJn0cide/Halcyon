package net.vulkanmod.halcyon.rt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every glowing block of the loaded world in a tree, so the shading pass finds a light for a point in a few steps, however many there are and
 * however far (docs/plans/M5/lights.md, 5.1). An octree over 16 x 16 x 16 sections: a changed section rebuilds itself and the path above it.
 * What the shader sees is flatter: a node lists up to WIDTH entries, and a child whose own list fits is replaced by it, so chains of single
 * children vanish and a handful of lamps sits right at the root. Entries hold wrapped world positions, so nothing changes when the camera or
 * the origin of the scene moves. Pure arithmetic, no game types, unit tested.
 *
 * Entry (4 words), a box of whole blocks: lowest corner x, y (12 bits each, wrapped every 4,096 blocks), z bits 0-7 | z bits 8-11, size x, y (11 bits
 * each, 0 = one block), size z bits 0-5 | where its list starts (22 bits, in entries), leaf (bit 22), length (4 bits), size z bits 6-10 | power (float,
 * its last 4 bits replaced by the highest light level).
 * A leaf's list: the section (x, y, z, 8 bits each, wrapped), then its glowing blocks, one word each: place in the section (x, y, z, 4 bits each),
 * light level (4), colour (16, index).
 */
final class LightTree {
    static final int WIDTH = 8, LEAF = 7, WRAP = 4096, LEAF_BIT = 1 << 22;
    private static final int SECTION = 4, TOP = 11;   // log2 of the cell sizes: 16 to 2,048 blocks
    static final int PAGE = 1024;                     // words

    private static final class Node {
        Node parent;
        int size, slot;
        final Node[] child = new Node[8];
        int[] leaf;                       // the glowing blocks of a leaf
        double power;
        double x0, y0, z0, x1, y1, z1;    // box around the block centres
        int level;
        int[] list = {};                  // interior: the entries of its list
        int at = -1, units;               // its place in the pool
        final int[] entry = new int[4];
    }

    final float[] colourPower = new float[65536];   // red + green + blue of a colour index
    private final float unit;
    private final Map<Long, Node> tops = new TreeMap<>(), sections = new HashMap<>();
    private final Map<Long, Integer> counts = new HashMap<>();
    private final List<List<Node>> dirty = new ArrayList<>();
    int[] words = new int[1 << 16];
    int[] pageVersion = new int[words.length / PAGE];
    int version = 1;
    private int end;
    private final List<List<Integer>> free = new ArrayList<>();
    int rootAt, rootCount, emitters, usedUnits;
    private final Node root = new Node();
    private boolean rootDirty;

    /** {@code unit}: power of one level-15 block of colour (1, 0, 0). */
    LightTree(float unit) {
        this.unit = unit;
        for (int i = 0; i <= TOP; i++) dirty.add(new ArrayList<>());
        for (int i = 0; i <= WIDTH; i++) free.add(new ArrayList<>());
    }

    void colour(int index, int rgb) { colourPower[index] = ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 255f; }

    /** Light level to relative power: the level squared, so a level 14 torch is 0.87 of a level 15 lamp and a level 7 one is 0.22. */
    static float weight(int level) {
        float f = level / 15f;
        return f * f;
    }

    static int pack(int x, int y, int z, int level, int colour) { return x | y << 4 | z << 8 | level << 12 | colour << 16; }

    boolean has(int sx, int sy, int sz) { return sections.containsKey(key(sx, sy, sz)); }

    /** The glowing blocks of section (sx, sy, sz), packed; none = the section leaves the tree. Seen by the shader after {@link #commit}. */
    void set(int sx, int sy, int sz, int[] blocks) {
        long key = key(sx, sy, sz);
        Node old = sections.remove(key);
        Integer had = counts.remove(key);
        if (had != null) emitters -= had;
        if (blocks.length == 0) {
            if (old != null) remove(old);
            return;
        }
        emitters += blocks.length;
        counts.put(key, blocks.length);
        Node parent = old != null ? old.parent : path(sx, sy, sz);
        if (old != null) freeAll(old);
        Node n = build(blocks, blocks.length, SECTION, sx * 16.0, sy * 16.0, sz * 16.0);
        n.parent = parent;
        n.slot = octant(sx, sy, sz, 0);
        parent.child[n.slot] = n;
        sections.put(key, n);
        mark(parent);
    }

    void clear() {
        for (Node n : new ArrayList<>(sections.values())) remove(n);
        sections.clear();
        counts.clear();
        emitters = 0;
        commit();
    }

    /** Brings the levels above changed sections up to date. True when anything changed. */
    boolean commit() {
        boolean any = rootDirty;
        for (int s = SECTION + 1; s <= TOP; s++) {
            List<Node> l = dirty.get(s);
            for (Node n : l) {
                n.level &= 15;   // no longer marked
                if (n.parent == null && tops.get(topKey(n)) != n) continue;   // removed since
                refresh(n);
                if (n.parent != null) mark(n.parent);
                else rootDirty = true;
                any = true;
            }
            l.clear();
        }
        if (rootDirty) {
            Arrays.fill(root.child, null);
            int i = 0;
            for (Node t : tops.values()) if (i < 8) root.child[i++] = t;
            collect(root);
            store(root, root.list, root.list.length / 4);
            rootAt = Math.max(root.at, 0);
            rootCount = root.list.length / 4;
            rootDirty = false;
        }
        if (any) version++;
        return any;
    }

    // ---- the octree

    private final Map<Node, Long> topKeys = new HashMap<>();
    private long topKey(Node n) { return topKeys.getOrDefault(n, Long.MIN_VALUE); }

    private static long key(int x, int y, int z) { return (x & 0x3FFFFFL) << 42 | (z & 0x3FFFFFL) << 20 | y & 0xFFFFFL; }

    private static int octant(int x, int y, int z, int bit) { return x >> bit & 1 | (y >> bit & 1) << 1 | (z >> bit & 1) << 2; }

    private Node path(int sx, int sy, int sz) {
        int up = TOP - SECTION;
        long top = key(sx >> up, sy >> up, sz >> up);
        Node n = tops.get(top);
        if (n == null) {
            n = new Node();
            n.size = TOP;
            tops.put(top, n);
            topKeys.put(n, top);
        }
        for (int bit = up - 1; bit >= 1; bit--) {
            int o = octant(sx, sy, sz, bit);
            if (n.child[o] == null) {
                Node c = new Node();
                c.size = n.size - 1;
                c.parent = n;
                c.slot = o;
                n.child[o] = c;
            }
            n = n.child[o];
        }
        return n;
    }

    private void remove(Node n) {
        freeAll(n);
        for (Node p = n.parent; ; p = p.parent) {
            if (p == null) return;
            p.child[n.slot] = null;
            for (Node c : p.child) if (c != null) { mark(p); return; }
            freeBlock(p);   // empty now: it goes as well
            n = p;
            if (p.parent == null) {
                Long k = topKeys.remove(p);
                if (k != null) tops.remove(k);
                rootDirty = true;
                return;
            }
        }
    }

    private void mark(Node n) {
        if ((n.level & 16) != 0) return;
        n.level |= 16;
        dirty.get(n.size).add(n);
    }

    private void freeAll(Node n) {
        for (Node c : n.child) if (c != null) freeAll(c);
        freeBlock(n);
    }

    /** The tree below a section: leaves of at most LEAF blocks. */
    private Node build(int[] blocks, int count, int size, double ox, double oy, double oz) {
        Node n = new Node();
        n.size = size;
        if (count <= LEAF) {
            n.leaf = Arrays.copyOf(blocks, count);
            n.x0 = n.y0 = n.z0 = Double.MAX_VALUE;
            n.x1 = n.y1 = n.z1 = -Double.MAX_VALUE;
            for (int b : n.leaf) {
                int level = b >> 12 & 15;
                double w = unit * weight(level) * colourPower[b >>> 16], x = ox + (b & 15) + 0.5, y = oy + (b >> 4 & 15) + 0.5, z = oz + (b >> 8 & 15) + 0.5;
                add(n, w, x, y, z, x, y, z, level);
            }
            int[] list = new int[count + 1];
            list[0] = (int) Math.floor(ox / 16) & 255 | ((int) Math.floor(oy / 16) & 255) << 8 | ((int) Math.floor(oz / 16) & 255) << 16;
            System.arraycopy(n.leaf, 0, list, 1, count);
            store(n, list, (count + 4) / 4);
            encode(n, 1 | count << 1);
            return n;
        }
        int[][] part = new int[8][];
        int[] c = new int[8];
        for (int i = 0; i < count; i++) {
            int b = blocks[i], o = octant(b & 15, b >> 4 & 15, b >> 8 & 15, size - 1);
            if (part[o] == null) part[o] = new int[count];
            part[o][c[o]++] = b;
        }
        for (int o = 0; o < 8; o++)
            if (c[o] > 0) {
                n.child[o] = build(part[o], c[o], size - 1, ox, oy, oz);
                n.child[o].parent = n;
                n.child[o].slot = o;
            }
        refresh(n);
        return n;
    }

    private static void add(Node n, double w, double x0, double y0, double z0, double x1, double y1, double z1, int level) {
        n.power += w;
        n.x0 = Math.min(n.x0, x0);
        n.y0 = Math.min(n.y0, y0);
        n.z0 = Math.min(n.z0, z0);
        n.x1 = Math.max(n.x1, x1);
        n.y1 = Math.max(n.y1, y1);
        n.z1 = Math.max(n.z1, z1);
        n.level = Math.max(n.level & 15, level) | n.level & 16;
    }

    private void refresh(Node n) {
        n.power = 0;
        n.x0 = n.y0 = n.z0 = Double.MAX_VALUE;
        n.x1 = n.y1 = n.z1 = -Double.MAX_VALUE;
        n.level &= 16;
        for (Node c : n.child)
            if (c != null) add(n, c.power, c.x0, c.y0, c.z0, c.x1, c.y1, c.z1, c.level & 15);
        collect(n);
        store(n, n.list, n.list.length / 4);
        encode(n, n.list.length / 4 << 1);
    }

    /** The list of a node: its children, the strongest of them replaced by their own lists as long as all fit. */
    private void collect(Node n) {
        List<Node> kids = new ArrayList<>(8);
        for (Node c : n.child) if (c != null) kids.add(c);
        int count = kids.size();
        boolean[] open = new boolean[count];
        for (;;) {
            int best = -1;
            for (int i = 0; i < kids.size(); i++) {
                Node c = kids.get(i);
                if (!open[i] && c.leaf == null && count - 1 + c.list.length / 4 <= WIDTH && (best < 0 || c.power > kids.get(best).power)) best = i;
            }
            if (best < 0) break;
            open[best] = true;
            count += kids.get(best).list.length / 4 - 1;
        }
        n.list = new int[count * 4];
        int o = 0;
        for (int i = 0; i < kids.size(); i++) {
            int[] from = open[i] ? kids.get(i).list : kids.get(i).entry;
            System.arraycopy(from, 0, n.list, o, from.length);
            o += from.length;
        }
    }

    /** {@code kind}: length of the list, with the leaf bit, as they sit above the 22 bits of the address. */
    private static void encode(Node n, int kind) {
        int x = (int) Math.floor(n.x0) & 4095, y = (int) Math.floor(n.y0) & 4095, z = (int) Math.floor(n.z0) & 4095;
        int sx = (int) (n.x1 - n.x0), sy = (int) (n.y1 - n.y0), sz = (int) (n.z1 - n.z0);
        n.entry[0] = x | y << 12 | z << 24;
        n.entry[1] = z >> 8 | sx << 4 | sy << 15 | sz << 26;
        n.entry[2] = n.at | kind << 22 | sz >> 6 << 27;
        n.entry[3] = Float.floatToRawIntBits((float) n.power) & ~15 | n.level & 15;
    }

    // ---- the pool: blocks of 1 to WIDTH entries

    private void store(Node n, int[] data, int units) {
        if (units != n.units) {
            freeBlock(n);
            if (units == 0) return;
            List<Integer> f = free.get(units);
            if (!f.isEmpty()) n.at = f.remove(f.size() - 1);
            else {
                n.at = end;
                end += units;
                if (end * 4 > words.length) {
                    words = Arrays.copyOf(words, words.length * 2);
                    pageVersion = Arrays.copyOf(pageVersion, words.length / PAGE);
                }
            }
            n.units = units;
            usedUnits += units;
        }
        if (units == 0) return;
        int o = n.at * 4;
        System.arraycopy(data, 0, words, o, data.length);
        for (int p = o / PAGE; p <= (o + data.length - 1) / PAGE; p++) pageVersion[p] = version + 1;   // the version commit() makes
    }

    private void freeBlock(Node n) {
        if (n.units == 0) return;
        free.get(n.units).add(n.at);
        usedUnits -= n.units;
        n.units = 0;
        n.at = -1;
    }

    /** Words in use, whole pages. */
    int size() { return Math.min(words.length, (end * 4 + PAGE - 1) / PAGE * PAGE); }
}
