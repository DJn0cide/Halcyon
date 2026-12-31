// Water as a body (docs/plans/V2/water.md): what is in it says how far one sees, how deep light goes and which colour comes back. The same numbers for loaded chunks and far land.
// The including shader has farparams.glsl; with WATER_MAP it also declares weather0 and weather1 and has weathermap.glsl: then water differs from place to place, else it is that at the eye.
// Rates a block, for red, green and blue. see: what the eye loses of what lies behind. lit: what light loses on its way down; most of what is scattered still goes forward. glow: what is scattered.
struct Water { vec3 see, lit, glow; };

// what: earth, small plants, peat, 0 to 1 each (Geoforge's WaterBody)
Water waterOf(vec3 what) {
    vec3 takes = vec3(0.330, 0.058, 0.028) + what.x * vec3(0.25, 0.45, 0.90) + what.y * vec3(0.55, 0.10, 0.50) + what.z * vec3(0.25, 0.90, 2.20);
    vec3 sends = vec3(0.0015, 0.0050, 0.0140) + what.x * vec3(1.00, 0.78, 0.46) + what.y * vec3(0.08, 0.20, 0.09);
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

const float WATER_OUT = 1.0 / 1.777;      // light that leaves water spreads over a wider angle: so much less of it reaches an eye above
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
#ifndef WATER_PLAIN
uint glintHash(uvec4 c) {
    uint h = c.x * 0x9E3779B1u ^ c.y * 0x85EBCA77u ^ c.z * 0xC2B2AE3Du ^ c.w * 0x27D4EB2Fu;
    h = (h ^ h >> 15) * 0x2C1B3C6Du;
    h = (h ^ h >> 12) * 0x297A2D39u;
    return h ^ h >> 15;
}
// Ripples finer than a pixel do not blur the sun (user, 2026-12-31: pin sharp at any distance): in their place stand some a pixel long, as steep as those are together (rough: the variance of their
// slopes, half of it each way, as a bell curve; a few of them steeper, steep: that variance). On these the sun is mirrored sharp. They lie in the world, drawn out as a pixel lies on the water, and
// swing. p: from the eye, wide: a pixel across the ray there
vec2 waterFacet(vec2 p, vec3 d, float wide, float rough, float steep) {
    float turn = round(atan(d.x, d.z) * 2.5464791), a = turn / 2.5464791;
    vec2 way = vec2(sin(a), cos(a)), at = vec2(fp.near.xy & 511) * 16.0 + fp.jitter.zw + p, level = ceil(2.0 * log2(vec2(1.0, 0.7) * vec2(wide, wide / max(abs(d.y), 0.02))));
    vec2 q = vec2(dot(at, vec2(way.y, -way.x)), dot(at, way)) * exp2(-0.5 * level), c = floor(q), f = q - c, sum = vec2(0.0);
    uint kind = uint(int(turn) + 8) | uint(int(level.x) + 64) << 5 | uint(int(level.y) + 64) << 13;
    f = f * f * (3.0 - 2.0 * f);
    float all_ = 0.0;
    for (uint k = 0u; k < 4u; k++) {
        ivec2 o = ivec2(k & 1u, k >> 1);
        uint h = glintHash(uvec4(ivec2(c) + o, kind, 0u)), g = glintHash(uvec4(h, kind, 1u, 2u));
        float w = (o.x == 1 ? f.x : 1.0 - f.x) * (o.y == 1 ? f.y : 1.0 - f.y), high = sqrt(-log((float(h & 65535u) + 0.5) / 65536.0) * ((h >> 16 & 15u) == 0u ? steep : rough));
        vec2 swing = vec2(g & 255u, g >> 8 & 255u) / 256.0 + fp.shine.w * floor(3.0 + vec2(g >> 16 & 7u, g >> 19 & 7u)) / 8.0;         // whole turns in the clock's 4096 seconds
        sum += w * high * cos(6.2831853 * fract(swing));
        all_ += w * w;
    }
    return sum / sqrt(all_);
}
// The sun (l: to it) in those waves: what comes back of its light, given as sunLight() (that is what falls on a surface facing it, through pi). After Cox and Munk 1954.
// t: blocks to the water along d
float waterGlitter(vec3 d, vec3 n, vec3 l, float rough, float fine, float t) {
    vec3 h = normalize(l - d);
    float c = dot(h, n), v = max(-dot(d, n), 0.0), blur = rough + fine, steep = blur + (2.0 * blur + 0.02) * smoothstep(0.0005, 0.008, blur);       // single steep ones far around the bright path are its glow (user: as in the pictures 2 and 3)
    if (c <= 0.05 || l.y <= -0.02 || 1.0 - c * c > 9.0 * (steep + 0.0005) * c * c) return 0.0;
    vec2 facet = blur > 1e-5 ? waterFacet(d.xz * t, d, t * fp.lens.x, 0.95 * blur, steep) : vec2(0.0);
    c = max(dot(h, normalize(n + vec3(facet.x, 0.0, facet.y) * abs(n.y))), 0.05);
    float c2 = c * c, tan2 = (1.0 - c2) / c2, s = 0.05 * blur + 0.000012, halo = s + 0.00025;         // the last of s: the disc's own size; halo: the glare close around it
    return waterMirror(dot(h, l)) * (exp(-tan2 / s) / s + 0.4 * exp(-tan2 / halo) / halo) / (4.0 * c2 * c2 * sqrt(v * v + 0.5 * blur)) * smoothstep(-0.02, 0.05, l.y);
}
#endif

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
// The glow toward the sun (user, 2026-12-31: narrow, and by what is in the water): clear sea has little that could shine, and only close to the sun's direction; the more earth and plants, the
// stronger and wider. Most of it sits in the sides of waves that are turned to the eye with the sun behind them: there the light's way through the water is short.
float waterThrough(vec3 d, vec3 n, vec3 l, Water w, float wide, float rough) {
    float low = length(l.xz), near = w.see.g / (w.see.g + 0.1);
    near *= mix(0.2, 1.0, smoothstep(0.0, 0.2, wide));
    near = mix(near, 1.8 + 1.4 * smoothstep(0.4, 2.0, wide), smoothstep(0.05, 0.6, wide));          // from high up clear sea shows its waves, too: they are longer there, and nothing else is left to see
    vec2 way = l.xz / max(low, 1e-3);
    float ahead = dot(d.xz, way), side = dot(-n.xz, way) / max(n.y, 0.2);       // side above 0: it rises toward the sun
    // between the two, looking down, the sides that lean across the sun's way take over: one wave or another always shows
    float turn = smoothstep(0.3, 0.8, ahead), across = dot(n.xz, vec2(-way.y, way.x)) / max(n.y, 0.2);
    float lit = (mix(-0.9, 1.4, turn) * side + 3.2 * turn * (1.0 - turn) * across) * low / max(l.y, 0.3);
    float full = w.glow.g / (w.glow.g + 0.02), glow = mix(2.0, 5.0, full) * low * low * pow(max(ahead, 0.0), mix(24.0, 9.0, full)) * (0.4 + 3.0 * clamp(side, 0.0, 0.4));
    // where no wave shows any more the rough patches do, darker than the calm lanes between them
    return (1.0 + near * clamp(lit, -0.35, 1.5)) * mix(1.0, 1.65 - 1.25 * rough / (rough + 0.025), smoothstep(0.3, 1.5, wide)) + glow;
}

// What the water itself sends along a way (d, in water) of len blocks that begins depth blocks down. dir: to the sun or the moon, above the water; full: its light there, as sunLight();
// up: what the whole sky brings to level ground.
vec3 waterGlow(Water w, vec3 d, vec3 dir, vec3 full, vec3 up, float depth, float len) {
    float sine = max(dir.y, 0.0), enters = 0.98 - 0.98 * pow(1.0 - sine, 5.0);
    vec3 sun = full * (3.1415927 * enters * waterPhase(dot(d, waterBent(vec3(dir.x, max(dir.y, 1e-3), dir.z))))) * waterSum(w.lit * waterSlant(sine), w.see, depth, -d.y, len);
    vec3 round = (0.3 * up + 0.05 * full * sine) * waterSum(w.lit * WATER_SKY, w.see, depth, -d.y, len);
    return w.glow * (sun + round);
}
