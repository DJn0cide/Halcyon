// Water as a body (docs/plans/V2/water.md): what is in it says how far one sees, how deep light goes and which colour comes back. The same numbers for loaded chunks and far land.
// The including shader has farparams.glsl; with WATER_MAP it also declares weather0 and weather1 and has weathermap.glsl: then water differs from place to place, else it is that at the eye.
// Rates a block, for red, green and blue. see: what the eye loses of what lies behind. lit: what light loses on its way down; most of what is scattered still goes forward. glow: what is scattered.
struct Water { vec3 see, lit, glow; };

// what: earth, small plants, peat, 0 to 1 each (Geoforge's WaterBody)
Water waterOf(vec3 what) {
    vec3 takes = vec3(0.330, 0.058, 0.028) + what.x * vec3(0.25, 0.45, 0.90) + what.y * vec3(0.55, 0.10, 0.50) + what.z * vec3(0.25, 0.90, 2.20);
    vec3 sends = vec3(0.010, 0.023, 0.040) + what.x * vec3(1.00, 0.78, 0.46) + what.y * vec3(0.08, 0.20, 0.09);
    return Water(takes + sends, takes + 0.3 * sends, sends);
}

// p: from the eye
vec3 waterWhat(vec2 p) {
#ifdef WATER_PLAIN
    return vec3(0.0, 0.03, 0.0);
#else
#ifdef WATER_MAP
    if (fp.weatherOn.y > 0.0) return clamp(weatherAt(p, 6).xyz, 0.0, 1.0);
#endif
    return fp.waterHere.xyz;
#endif
}

// Light from above bends as it comes in: how much longer its way is than straight down; sine: of its height above the horizon.
float waterSlant(float sine) { return 1.0 / sqrt(1.0 - (1.0 - sine * sine) / 1.777); }
const float WATER_SKY = 1.2;      // the same for light from the whole sky

// How much flat water mirrors from above; sine: of the ray's height over it. The full formula: the usual short one is a sixth too bright at low rays, and showed where loaded water ends.
float waterMirror(float sine) {
    float c = clamp(sine, 0.0, 1.0), t = sqrt(1.0 - (1.0 - c * c) / 1.777), s = (0.75 * c - t) / (0.75 * c + t), p = (c - 0.75 * t) / (c + 0.75 * t);
    return 0.5 * (s * s + p * p);
}

// The same of water with waves no pixel shows one by one; rough: the variance of their slopes. At low rays the sides that face the eye count, so it mirrors less, and higher places of the sky.
float waterMirrorRough(float sine, float rough) { return waterMirror(sqrt(sine * sine + 0.6 * rough)); }
vec3 waterMirrored(vec3 d, vec3 n, float rough) {
    vec3 r = reflect(d, n);
    r.y = 0.5 * (r.y + sqrt(r.y * r.y + 0.0016 + 2.0 * rough));      // other waves stand in the way of the lowest
    return normalize(r);
}
// The sun (l: to it) in those waves: what comes back of its light, given as sunLight() (that is what falls on a surface facing it, through pi). After Cox and Munk 1954.
float waterGlitter(vec3 d, vec3 n, vec3 l, float rough, float fine) {
    vec3 h = normalize(l - d);
    float c = dot(h, n), v = max(-dot(d, n), 0.0), s = rough + fine + 0.000012;         // the last: the disc's own size
    if (c <= 0.05 || l.y <= -0.02) return 0.0;
    float c2 = c * c, tan2 = (1.0 - c2) / c2, wide = 4.0 * s + 0.035, halo = s + 0.00025;
    // The disc, the glare close around it, and a glow far around the bright path (user: as in the pictures 2 and 3). The last only where the ripples are too fine to see: they make it.
    // Close by water is a clean mirror, there the glow lay on it as blurred patches
    float spread = exp(-tan2 / s) / s + 0.4 * exp(-tan2 / halo) / halo + 0.4 * smoothstep(0.0005, 0.008, rough + fine) * exp(-tan2 / wide) / wide;
    return waterMirror(dot(h, l)) * spread / (4.0 * c2 * c2 * sqrt(v * v + 0.5 * s)) * smoothstep(-0.02, 0.05, l.y);
}

// All of exp(-rate * depth) * exp(-see * s) along a way of len blocks that begins depth blocks down and gets deeper by down a block.
vec3 waterSum(vec3 rate, vec3 see, float depth, float down, float len) {
    vec3 a = see + rate * down, x = a * len;
    vec3 whole = mix((1.0 - exp(-clamp(x, vec3(-40.0), vec3(80.0)))) / a, vec3(len) * (1.0 - 0.5 * x), lessThan(abs(x), vec3(1e-3)));
    return exp(-rate * depth) * whole;
}

// Foam: a white, dull layer. n: of the water; dir, full, up as in waterGlow. It is a froth, light gets into it from all sides: no hard shadow line
// The sky is brighter where the sun is, behind clouds, too: so ripples show in foam without sun
const float FOAM_HIDES = 0.85;        // of the water under it
vec3 foamLit(vec3 n, vec3 dir, vec3 full, vec3 up) { return vec3(0.72, 0.75, 0.77) * (up * (1.0 + 0.9 * dot(n.xz, dir.xz) / max(length(dir.xz), 0.05)) + full * max(0.2 * dir.y + 0.8 * dot(n, dir), 0.15 * max(dir.y, 0.0))); }

// The bubbles a breaking wave leaves in the water, under its foam and around it: turquoise. left: of the foam there (foam.glsl)
vec3 foamUnder(float left, vec3 dir, vec3 full, vec3 up) { return vec3(0.012, 0.115, 0.115) * (left * (up + full * max(dir.y, 0.0))); }

// Particles in water send light on mostly forward; what has met several of them goes anywhere. c: cosine between the ray and the way to the light.
float waterPhase(float c) { const float g = 0.7; return 0.35 * (1.0 - g * g) / (12.566371 * pow(1.0 + g * g - 2.0 * g * c, 1.5)) + 0.65 / 12.566371; }

// A ray that comes down into flat water, on its way there.
vec3 waterBent(vec3 d) { return normalize(vec3(d.x, 1.333 * sign(d.y) * sqrt(1.0 - (1.0 - d.y * d.y) / 1.777), d.z)); }

// Shadows lie on the ripples as on ground that rises and falls (user, 2026-12-31: seen through them, bent by the light's way, they looked like a picture behind frosted glass). The scene's water is
// flat, so its place moves instead: to where the eye's ray (d) meets the skin that stands so high there, and from there along the sun's (l) back down to the level. As if they stood twice as high.
vec2 waterLies(vec3 d, vec3 l, float high) {
    high *= 2.0;
    vec2 by = d.xz / max(abs(d.y), 0.3) * (d.y < 0.0 ? -high : high) - l.xz / max(l.y, 0.12) * high;
    return by / (1.0 + length(by) / 0.4);        // a shadow keeps its shape: what a bobbing boat throws up tore it into rings
}

// How much more or less of the sun's light (l: to it) a wave (n) sends to the eye along d than flat water. Water is no ground with a dark side: light goes through it. With the sun behind the eye
// the sides turned to it take in a little more, that is how one sees ripples from high up; with the sun ahead the sides turned to the eye are lit from behind, and all water glows toward it.
// In clear water the light comes from deep down, from under many waves at once, and the pattern is lost. So it is with ripples a hand wide in any water: light spreads farther in it than
// they are long, and with all of them in it water close by looked like scratched cloth. wide: a pixel's width there; the wider, the longer the waves n still has.
float waterThrough(vec3 d, vec3 n, vec3 l, Water w, float wide) {
    float low = length(l.xz), near = w.see.g / (w.see.g + 0.1) * mix(0.2, 1.0, smoothstep(0.1, 0.4, wide));
    vec2 way = l.xz / max(low, 1e-3);
    float ahead = dot(d.xz, way), side = dot(-n.xz, way) / max(n.y, 0.2);       // side above 0: it rises toward the sun
    float lit = mix(-0.8, 1.4, smoothstep(0.0, 0.7, ahead)) * side * low / max(l.y, 0.3);
    return 1.0 + near * clamp(lit, -0.3, 1.5) + 3.0 * low * low * pow(max(ahead, 0.0), 3.0);
}

// What the water itself sends along a way (d, in water) of len blocks that begins depth blocks down. dir: to the sun or the moon, above the water; full: its light there, as sunLight();
// up: what the whole sky brings to level ground.
vec3 waterGlow(Water w, vec3 d, vec3 dir, vec3 full, vec3 up, float depth, float len) {
    float sine = max(dir.y, 0.0), enters = 0.98 - 0.98 * pow(1.0 - sine, 5.0);
    vec3 sun = full * (3.1415927 * enters * waterPhase(dot(d, waterBent(vec3(dir.x, max(dir.y, 1e-3), dir.z))))) * waterSum(w.lit * waterSlant(sine), w.see, depth, -d.y, len);
    vec3 round = (0.3 * up + 0.05 * full * sine) * waterSum(w.lit * WATER_SKY, w.see, depth, -d.y, len);
    return w.glow * (sun + round);
}
