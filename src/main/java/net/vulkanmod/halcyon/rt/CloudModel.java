package net.vulkanmod.halcyon.rt;

import static net.vulkanmod.halcyon.api.WeatherSource.*;

/**
 * What clouds the air of a place makes (docs/plans/V2/clouds.md): how much of the sky, from which height to which, and where in the table of shapes (CloudShapes) they stand.
 * It names no kinds of cloud: deck, heap and tower are places in one table, and the conditions slide between them.
 */
final class CloudModel {
    static final int COVER = 0, BASE = 1, THICK = 2, INSTABLE = 3, LID = 4, WET = 5, STORMY = 6, STEAM = 7, CARRIED_X = 8, CARRIED_Z = 9, LEAN_X = 10, LEAN_Z = 11,
            MID_COVER = 12, MID_RESTLESS = 13, HIGH_COVER = 14, FOREST = 15, MID_X = 16, MID_Z = 17, HIGH_X = 18, HIGH_Z = 19, VALUES = 20;
    /** Real metres above the ground and the blocks they become: a real 1 km would be 62 blocks at the planet's scale. */
    private static final double[] REAL = {0, 1000, 3500, 8000, 12000}, BLOCKS = {0, 400, 900, 1500, 1900};
    /** Below this humidity at their height no layer forms by itself. */
    private static final double LAYER_FROM = 0.6;
    /** Lower clouds would be fog, and that is a step of its own (W4). */
    static final double LOWEST = 110;
    static final double LEAN_MOST = 0.6;
    /** They hang over the low land around and climb a mountain by this share of its height only: it stands in them and above them. */
    static final double CLIMB = 0.2;
    /** The layers above (veil.glsl): the foot of the middle one, how thick it is, and the high one, y. The same everywhere, so a ray meets each once. */
    static final double MIDDLE = 1000, MIDDLE_THICK = 110, HIGH = 1800;

    private CloudModel() {}

    static double blocks(double metres) {
        if (metres <= 0) return 0;
        for (int i = 1; i < REAL.length; i++) if (metres <= REAL[i]) return BLOCKS[i - 1] + (metres - REAL[i - 1]) / (REAL[i] - REAL[i - 1]) * (BLOCKS[i] - BLOCKS[i - 1]);
        return BLOCKS[BLOCKS.length - 1];
    }

    static void cloud(float[] v, int from, float[] out, int to) {
        double t = v[from + TEMPERATURE], dew = v[from + DEW_POINT], humid = Math.clamp(HazeModel.relative(t, dew), 0, 1), storm = v[from + STORM], inst = v[from + INSTABILITY], rain = v[from + RAIN];
        double lid = v[from + LID_STRENGTH];
        // layers by humidity (weather models take a root here, which shuts the last tenth of the sky at once), and heaps where the ground warms the air
        double low = Math.clamp((double) v[from + HUMIDITY_LOW], 0, 1), layer = low <= LAYER_FROM ? 0 : 1 - Math.pow((1 - low) / (1 - LAYER_FROM), 0.85);
        double lifts = smoothstep(0, 0.5, v[from + RISING]) * smoothstep(0.12, 0.42, humid), cover = Math.max(layer, 0.45 * lifts);
        cover += (Math.max(cover, 0.72) - cover) * smoothstep(0, 0.4, storm);       // cells beside each other, not one block

        double base = Math.max(LOWEST, blocks(125 * Math.max(0, t - dew)));
        double wet = smoothstep(0, 0.35, rain);
        // restless air under a closed sky makes the deck thicker, not full of holes; only a storm breaks out of it
        double shape = Math.max(0.4 * lifts * (1 - layer), (0.62 * inst + 0.38 * storm) * (1 - 0.8 * layer * (1 - smoothstep(0, 0.6, storm))));
        double deck = 90 + (160 + 150 * inst) * layer + 120 * wet, heap = Math.max(deck, 220 + 560 * Math.clamp((shape - 0.15) / 0.5, 0, 1)), k = smoothstep(0.05, 0.4, shape);
        double thick = deck + (heap - deck) * k;
        double under = Math.max(90 + 160 * layer + 110 * k, blocks(v[from + LID_HEIGHT]) - base);       // up to the warm layer; a closed deck lifts it
        thick += (Math.min(thick, under) - thick) * lid * (1 - wet);
        thick += (blocks(12000) - base - thick) * smoothstep(0.1, 0.8, storm);

        out[to + COVER] = (float) cover;
        out[to + BASE] = (float) (v[from + LOWLAND] + CLIMB * (v[from + GROUND] - v[from + LOWLAND]) + base);
        out[to + THICK] = (float) Math.max(90, thick);
        out[to + INSTABLE] = (float) shape;
        out[to + LID] = (float) lid;
        out[to + WET] = (float) rain;          // the rain itself, for the mist under the cloud; the shaders make the cloud's wetness of it
        out[to + STORMY] = (float) storm;
        out[to + STEAM] = FogModel.steam(v, from);
        out[to + CARRIED_X] = v[from + CARRY_X];
        out[to + CARRIED_Z] = v[from + CARRY_Z];
        // heads are carried further than their feet: blocks sideways a block up
        double x = 0.02 * (v[from + WIND_HIGH_X] - v[from + WIND_X]), z = 0.02 * (v[from + WIND_HIGH_Z] - v[from + WIND_Z]), far = Math.hypot(x, z), most = far > LEAN_MOST ? LEAN_MOST / far : 1;
        out[to + LEAN_X] = (float) (x * most);
        out[to + LEAN_Z] = (float) (z * most);

        above(v, from, out, to);
    }

    /** The middle layer (fields of small cells, closing to a sheet as the air gets damper: so a front comes) and the ice clouds above it. In Geoforge's temperate lands some of each shows four parts in ten of the
     * time, a third of that puffs without rain (debug/whole-sky/profile.md). */
    private static void above(float[] v, int from, float[] out, int to) {
        double mid = v[from + HUMIDITY_MID], high = v[from + HUMIDITY_HIGH];
        out[to + MID_COVER] = (float) Math.max(smoothstep(0.6, 0.97, mid), smoothstep(0, 0.3, v[from + RAIN]));
        out[to + MID_RESTLESS] = (float) ((1 - smoothstep(0.78, 0.92, mid)) * (1 - smoothstep(0, 0.2, v[from + RAIN])));
        out[to + HIGH_COVER] = (float) smoothstep(0.58, 0.98, high);
        out[to + FOREST] = FogModel.forest(v, from);
        out[to + HIGH_X] = v[from + CARRY_HIGH_X];
        out[to + HIGH_Z] = v[from + CARRY_HIGH_Z];
        out[to + MID_X] = 0.5f * (v[from + CARRY_X] + v[from + CARRY_HIGH_X]);
        out[to + MID_Z] = 0.5f * (v[from + CARRY_Z] + v[from + CARRY_HIGH_Z]);
    }

    static double smoothstep(double a, double b, double x) { double t = Math.clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }
}
