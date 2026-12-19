package net.vulkanmod.halcyon.rt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the glowing blocks of one section into few cluster lights (docs/plans/M3/lights.md, 3.3). Blocks that share a
 * 4x4x4 cell and a colour become one cluster: a lava lake or a glowstone ceiling would otherwise fill the capped list alone.
 * A cluster only decides which light is picked (its bounding sphere and total power); the light that is sampled is one of its
 * real emitter blocks, chosen by power, so light never comes from the empty space between blocks and no surface point ends up
 * inside a big sphere. Pure arithmetic, no game types, so it is unit tested.
 */
final class LightClusters {
    /** One glowing block: position, block light level 1..15, colour packed 0xRRGGBB. */
    record Emitter(int x, int y, int z, int level, int rgb) {}

    /**
     * One cluster. {@code r,g,b} is the colour times the total point-light intensity of its members (in the units of the sun's
     * radiance factor), {@code radius} bounds the members around the centre, {@code reach} is the distance from the centre at
     * which the light of its members is cut to zero. {@code members} holds x, y, z and the weight (level squared) of each emitter.
     */
    record Light(float x, float y, float z, float radius, float r, float g, float b, float reach, float[] members,
                 float totalWeight) {
        int memberCount() { return members.length / 4; }
    }

    /** Light level to relative power: the level squared, so a level 14 torch is 0.87 of a level 15 lamp and a level 7 one is 0.22. */
    static float weight(int level) {
        float f = level / 15f;
        return f * f;
    }

    /** {@code power} is the intensity of one level-15 block of white light. */
    static List<Light> cluster(List<Emitter> emitters, float power) {
        record Key(int cx, int cy, int cz, int rgb) {}
        class Acc { double w, x, y, z; int maxLevel; final List<double[]> m = new ArrayList<>(); }
        Map<Key, Acc> cells = new HashMap<>();
        for (Emitter e : emitters) {
            Acc a = cells.computeIfAbsent(new Key(e.x >> 2, e.y >> 2, e.z >> 2, e.rgb), k -> new Acc());
            double w = weight(e.level);
            a.w += w;
            a.x += w * (e.x + 0.5);
            a.y += w * (e.y + 0.5);
            a.z += w * (e.z + 0.5);
            a.maxLevel = Math.max(a.maxLevel, e.level);
            a.m.add(new double[]{e.x + 0.5, e.y + 0.5, e.z + 0.5, w});
        }
        List<Light> out = new ArrayList<>(cells.size());
        for (Map.Entry<Key, Acc> en : cells.entrySet()) {
            Acc a = en.getValue();
            if (a.w <= 0) continue;
            int rgb = en.getKey().rgb;
            double cx = a.x / a.w, cy = a.y / a.w, cz = a.z / a.w, far = 0;
            float[] members = new float[a.m.size() * 4];
            int i = 0;
            for (double[] m : a.m) {
                far = Math.max(far, Math.sqrt((m[0] - cx) * (m[0] - cx) + (m[1] - cy) * (m[1] - cy) + (m[2] - cz) * (m[2] - cz)));
                members[i++] = (float) m[0];
                members[i++] = (float) m[1];
                members[i++] = (float) m[2];
                members[i++] = (float) m[3];
            }
            float radius = 0.4f + (float) far;   // the members, plus the sphere a single emitter is sampled as
            float p = (float) (power * a.w);
            out.add(new Light((float) cx, (float) cy, (float) cz, radius,
                    p * ((rgb >> 16 & 255) / 255f), p * ((rgb >> 8 & 255) / 255f), p * ((rgb & 255) / 255f),
                    a.maxLevel + 2f + radius, members, (float) a.w));
        }
        return out;
    }
}
