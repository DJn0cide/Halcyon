package net.vulkanmod.halcyon.rt;

import java.util.Map;
import java.util.TreeMap;

/** Hands out ranges of one growing array: the first free one that fits, neighbours joined again when given back. */
final class RunPool {
    private final TreeMap<Integer, Integer> free = new TreeMap<>();     // start, length
    private int size, used;

    RunPool(int size) { this.size = size; free.put(0, size); }

    int size() { return size; }
    int used() { return used; }

    /** Start of a range, or -1 when none fits. */
    int take(int n) {
        for (Map.Entry<Integer, Integer> e : free.entrySet()) {
            int at = e.getKey(), length = e.getValue();
            if (length < n) continue;
            free.remove(at);
            if (length > n) free.put(at + n, length - n);
            used += n;
            return at;
        }
        return -1;
    }

    boolean canTake(int n) {
        for (int length : free.values()) if (length >= n) return true;
        return false;
    }

    void give(int at, int n) {
        used -= n;
        join(at, n);
    }

    void grow(int to) {
        int from = size;
        size = to;
        join(from, to - from);
    }

    private void join(int at, int n) {
        var before = free.floorEntry(at);
        if (before != null && before.getKey() + before.getValue() == at) { at = before.getKey(); n += before.getValue(); }
        Integer after = free.remove(at + n);
        free.put(at, after == null ? n : n + after);
    }
}
