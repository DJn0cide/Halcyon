// The haze of a place in the air (docs/plans/V2/air.md), for the grid of the whole view (far_air.comp) and that of the first blocks (near_air.comp). w: x times the sky's own dust at the ground,
// y the height in km over which it thins, z the ground's height (HazeModel.java, weatherAt(p, 0)). The including shader has skycommon.glsl, the sky's uniforms and farparams.glsl.
const float HAZE_GLOW = MIE_SCAT / (MIE_SCAT + MIE_ABS) / (4.0 * PI);
// The air at a height h (km above the sea) with this haze in it, plain: the sky's own.
Med hazy(Med plain, float h, vec3 w) {
    float dm = exp(-h / MIE_H), more = mix(dm, w.x * exp(-max(h - (w.z - 63.0) * sky.geo.z, 0.0) / w.y), fp.weatherOn.y) - dm;
    plain.scatM += MIE_SCAT * more;
    plain.scat += vec3(MIE_SCAT * more);
    plain.ext += vec3((MIE_SCAT + MIE_ABS) * more);
    return plain;
}

// How much air the haze puts between a height and space, straight up, more than the sky's own has.
float hazeAbove(float h, vec3 w) {
    return max((MIE_SCAT + MIE_ABS) * fp.weatherOn.y * (w.x * w.y * exp(-max(h - (w.z - 63.0) * sky.geo.z, 0.0) / w.y) - MIE_H * exp(-h / MIE_H)), 0.0);
}
// The share of a light at a height above the horizon (its sine) that comes straight through it.
float throughHaze(float above, float sine) {
    sine = max(sine, 0.0);
    return exp(-above / (sine + 0.012 * exp(-11.0 * sine)));
}

// What the haze takes from the straight light comes back from all sides. A low light only grazes the layer: little falls into each part of it.
float spread(float direct, float sine) { return (1.0 - direct) * min(2.0 * max(sine, 0.0), 1.0) * HAZE_GLOW; }
