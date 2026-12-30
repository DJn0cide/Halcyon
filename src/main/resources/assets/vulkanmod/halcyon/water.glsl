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
    float c = dot(h, n), v = max(-dot(d, n), 0.0), s = rough + fine + 0.00005;
    if (c <= 0.05 || l.y <= -0.02) return 0.0;
    float c2 = c * c, spread = exp(-(1.0 - c2) / (c2 * s)) / s;
    return waterMirror(dot(h, l)) * spread / (4.0 * c2 * c2 * sqrt(v * v + 0.5 * s)) * smoothstep(-0.02, 0.05, l.y);
}

// All of exp(-rate * depth) * exp(-see * s) along a way of len blocks that begins depth blocks down and gets deeper by down a block.
vec3 waterSum(vec3 rate, vec3 see, float depth, float down, float len) {
    vec3 a = see + rate * down, x = a * len;
    vec3 whole = mix((1.0 - exp(-clamp(x, vec3(-40.0), vec3(80.0)))) / a, vec3(len) * (1.0 - 0.5 * x), lessThan(abs(x), vec3(1e-3)));
    return exp(-rate * depth) * whole;
}

// Particles in water send light on mostly forward; what has met several of them goes anywhere. c: cosine between the ray and the way to the light.
float waterPhase(float c) { const float g = 0.7; return 0.35 * (1.0 - g * g) / (12.566371 * pow(1.0 + g * g - 2.0 * g * c, 1.5)) + 0.65 / 12.566371; }

// A ray that comes down into flat water, on its way there.
vec3 waterBent(vec3 d) { return normalize(vec3(d.x, 1.333 * sign(d.y) * sqrt(1.0 - (1.0 - d.y * d.y) / 1.777), d.z)); }

// The side of a wave (n) that is turned to the sun (l) takes in more of its light than flat water does, the other side less; over many waves it is as much. That is how one sees ripples from
// high up, where water hardly mirrors. In clear water the light comes from deep down, from under many waves at once, and the pattern is lost.
float waterFacet(vec3 n, vec3 l, Water w) {
    float near = w.see.g / (w.see.g + 0.1), sine = max(l.y, 0.25);
    vec2 tilt = -n.xz / max(n.y, 0.2);
    return 1.0 + near * clamp(-dot(tilt, l.xz) / sine, -0.9, 1.5);
}

// What the water itself sends along a way (d, in water) of len blocks that begins depth blocks down. dir: to the sun or the moon, above the water; full: its light there, as sunLight();
// up: what the whole sky brings to level ground.
vec3 waterGlow(Water w, vec3 d, vec3 dir, vec3 full, vec3 up, float depth, float len) {
    float sine = max(dir.y, 0.0), enters = 0.98 - 0.98 * pow(1.0 - sine, 5.0);
    vec3 sun = full * (3.1415927 * enters * waterPhase(dot(d, waterBent(vec3(dir.x, max(dir.y, 1e-3), dir.z))))) * waterSum(w.lit * waterSlant(sine), w.see, depth, -d.y, len);
    vec3 round = (0.3 * up + 0.05 * full * sine) * waterSum(w.lit * WATER_SKY, w.see, depth, -d.y, len);
    return w.glow * (sun + round);
}
