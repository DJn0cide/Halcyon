package net.vulkanmod.halcyon.rt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the emissive blocks of one section into a few sphere lights (docs/plans/M3/lights.md, 3.3). Blocks that share a
 * 4x4x4 cell and a colour become one light: a lava lake or a glowstone ceiling would otherwise fill the capped list alone.
 * Pure arithmetic, no game types, so it is unit tested.
 */
final class LightClusters {
    /** One glowing block: position, block light level 1..15, colour packed 0xRRGGBB. */
    record Emitter(int x, int y, int z, int level, int rgb) {}

    /**
     * One sphere light. {@code power} is the point-light intensity (radiance times the solid angle it fills, as seen from far
     * away) in the units of the sun's radiance factor, {@code reach} the distance at which its light is cut to zero.
     */
    record Light(float x, float y, float z, float radius, float r, float g, float b, float reach) {}

    /** Light level to relative power: the level squared, so a level 14 torch is 0.87 of a level 15 lamp and a level 7 one is 0.22. */
    static float weight(int level) {
        float f = level / 15f;
        return f * f;
    }

    /** {@code power} is the intensity of one level-15 block of white light. */
    static List<Light> cluster(List<Emitter> emitters, float power) {
        record Key(int cx, int cy, int cz, int rgb) {}
        class Acc { double w, x, y, z; int n, maxLevel, minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE,
                maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE; }
        Map<Key, Acc> cells = new HashMap<>();
        for (Emitter e : emitters) {
            Acc a = cells.computeIfAbsent(new Key(e.x >> 2, e.y >> 2, e.z >> 2, e.rgb), k -> new Acc());
            double w = weight(e.level);
            a.w += w;
            a.x += w * (e.x + 0.5);
            a.y += w * (e.y + 0.5);
            a.z += w * (e.z + 0.5);
            a.n++;
            a.maxLevel = Math.max(a.maxLevel, e.level);
            a.minX = Math.min(a.minX, e.x); a.maxX = Math.max(a.maxX, e.x);
            a.minY = Math.min(a.minY, e.y); a.maxY = Math.max(a.maxY, e.y);
            a.minZ = Math.min(a.minZ, e.z); a.maxZ = Math.max(a.maxZ, e.z);
        }
        List<Light> out = new ArrayList<>(cells.size());
        for (Map.Entry<Key, Acc> en : cells.entrySet()) {
            Acc a = en.getValue();
            if (a.w <= 0) continue;
            int rgb = en.getKey().rgb;
            // half the longest side of the cluster's box, plus the half block a single emitter has
            float extent = Math.max(a.maxX - a.minX, Math.max(a.maxY - a.minY, a.maxZ - a.minZ)) * 0.5f;
            float radius = 0.4f + extent;
            float p = (float) (power * a.w);
            out.add(new Light((float) (a.x / a.w), (float) (a.y / a.w), (float) (a.z / a.w), radius,
                    p * ((rgb >> 16 & 255) / 255f), p * ((rgb >> 8 & 255) / 255f), p * ((rgb & 255) / 255f),
                    a.maxLevel + 2f + radius));
        }
        return out;
    }
}
