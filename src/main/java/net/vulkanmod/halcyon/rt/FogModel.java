package net.vulkanmod.halcyon.rt;

import static net.vulkanmod.halcyon.api.WeatherSource.*;

/** How much fog the air of a place can make (docs/plans/V2/fog.md); where in the land it lies is worked out on the card (fog_map.comp). Geoforge's WeatherTest (foggyMornings, foggyForests) has the same rules: change both. */
final class FogModel {
    /** So many blocks above the mean ground of a place no fog reaches (fog_map.comp: 3.5 + 0.7 * 60 and the waves on top). */
    static final float HIGHEST = 70;

    private FogModel() {}

    /** In hollows, 0 to 1: the air that cooled at the ground and ran down there is colder than its dew point. Bare dry ground has no water for it. */
    static float valley(float[] v, int from) {
        double below = v[from + CHILL] - (v[from + TEMPERATURE] - v[from + DEW_POINT]);
        return (float) (CloudModel.smoothstep(1.5, 7, below) * Math.min(1, 3 * v[from + PLANTS] + v[from + WATER]));
    }

    /** Between trees, 0 to 1: what they breathe out hangs there on still evenings and mornings, in warm damp lands most. */
    static float forest(float[] v, int from) {
        return (float) (v[from + PLANTS] * (1 - CloudModel.smoothstep(-3, 0, v[from + TEMPERATURE] - v[from + DEW_POINT] - v[from + BREATH])));
    }

    /** Over open water, 0 to 1: it steams into air much colder than itself, until the wind carries that off. Ice does not. */
    static float steam(float[] v, int from) {
        double water = v[from + WATER_TEMPERATURE];
        return water <= 0 ? 0 : (float) (CloudModel.smoothstep(3, 11, water - v[from + TEMPERATURE]) * (1 - CloudModel.smoothstep(2, 7, Math.hypot(v[from + WIND_X], v[from + WIND_Z]))));
    }
}
