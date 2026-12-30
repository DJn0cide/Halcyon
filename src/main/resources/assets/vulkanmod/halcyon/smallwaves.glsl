// The small waves at a place (docs/plans/V2/water.md, "Waves"): as strong as the wind there, not at the eye. The including shader has farparams.glsl, waves.glsl, weathermap.glsl, fp, wp and smallMap.
uint smallHash(ivec2 c) {
    uint h = uint(c.x) * 0x9E3779B1u ^ uint(c.y) * 0x85EBCA77u;
    h = (h ^ h >> 15) * 0x2C1B3C6Du;
    h = (h ^ h >> 12) * 0x297A2D39u;
    return h ^ h >> 15;
}
// How much longer than wide a pixel lies on the water, taken together: more by its length, along which waves blur first
float smallLong(float down) { return pow(max(abs(down), 0.02), -0.75); }
vec2 smallPart(uint h) { return vec2(h & 65535u, h >> 16) / 65536.0; }

// Slopes out of a tile without its repeating: the plane is cut into triangles, each corner takes the tile from somewhere else and turned a little, for the same few directions everywhere weave
// a mesh one sees from high up. Between the corners they blend so that the waves stay as steep. rel: from the corner, in tiles
vec4 smallPatch(int i, ivec2 c, vec2 rel) {
    uint h = smallHash(c & 127);
    float a = 0.9 * (float(h >> 8 & 255u) / 255.0 - 0.5), si = sin(a), co = cos(a);
    vec4 g = textureLod(smallMap, vec3(vec2(co * rel.x - si * rel.y, si * rel.x + co * rel.y) + smallPart(h), (float(i) + 0.5) / 3.0), 0.0);
    return vec4(co * g.x + si * g.y, co * g.y - si * g.x, co * g.z + si * g.w, co * g.w - si * g.z);
}
vec4 smallTile(int i, vec2 p) {
    vec2 v = wp.smallAt[i].xy + p * wp.smallAt[i].z, s = vec2(v.x - 0.5 * v.y, v.y), f = fract(s), r = vec2(f.x + 0.5 * f.y, f.y);
    ivec2 c = ivec2(floor(s));
    bool upper = f.x + f.y >= 1.0;
    vec3 w = upper ? vec3(f.x + f.y - 1.0, 1.0 - f.x, 1.0 - f.y) : vec3(1.0 - f.x - f.y, f.y, f.x);
    w *= w;
    vec4 sum = w.x * (upper ? smallPatch(i, c + 1, r - vec2(1.5, 1.0)) : smallPatch(i, c, r))
             + w.y * smallPatch(i, c + ivec2(0, 1), r - vec2(0.5, 1.0)) + w.z * smallPatch(i, c + ivec2(1, 0), r - vec2(1.0, 0.0));
    return sum / length(w);
}

// Gusts: patches of stronger and weaker wind that drift with it and never come again; about -1 to 1
float gustNoise(int i, vec2 p, float size) {
    vec2 v = wp.gust[i].xy + p / size, f = fract(v), u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    ivec2 c = ivec2(floor(v)) + ivec2(wp.gust[i].zw);
    vec4 g;
    for (int k = 0; k < 4; k++) { ivec2 o = ivec2(k & 1, k >> 1); g[k] = dot(smallPart(smallHash(c + o & 65535)) * 2.0 - 1.0, f - vec2(o)); }
    return 1.6 * mix(mix(g.x, g.y, u.x), mix(g.z, g.w, u.x), u.y);
}
float gustAt(vec2 p, float wide) {
    float g = 0.45 * gustNoise(0, p, 620.0) + 0.75 * gustNoise(1, p, 130.0);
    return wide < 20.0 ? g + 0.45 * (1.0 - smoothstep(10.0, 20.0, wide)) * gustNoise(2, p, 37.0) : g;
}

// How much of the wind reaches water at p, y blocks over the eye, and log2 of the blocks it came over water. sea: far out where nobody has looked it is wide.
vec2 shelterAt(vec2 p, float y, bool sea) {
    vec2 open_ = vec2(1.0, sea ? 11.5 : 8.0), q = wp.shelterAt.xy + p * wp.shelterAt.z, f = fract(q), e = min(q, float(SHELTER - 1) - q);
    float in_ = clamp(min(e.x, e.y) / 6.0, 0.0, 1.0);
    if (in_ <= 0.0) return open_;
    int at = int(q.y) * SHELTER + int(q.x);
    vec2 sum = vec2(0.0);
    float known = 0.0;
    for (int k = 0; k < 4; k++) {
        uint c = wp.shelter[at + (k & 1) + (k >> 1) * SHELTER], level = c >> 16;
        float w = ((k & 1) != 0 ? f.x : 1.0 - f.x) * ((k >> 1) != 0 ? f.y : 1.0 - f.y);
        if (level == 65535u) { sum += w * open_; known += w; continue; }
        if (level == 0u || abs(float(level) - 1024.0 - 0.11 - wp.shelterAt.w - y) > 1.2) continue;          // land, or other water above this
        sum += w * vec2(float(c & 255u) / 255.0, float(c >> 8 & 255u) / 21.0);
        known += w;
    }
    sum.y /= max(known, 1e-3);
    return mix(open_, sum, in_);
}
vec3 windAt(vec2 p) { return fp.weatherOn.y > 0.0 ? weatherAt(p, 7).xyz : wp.wind.xyz; }

// Slopes of the small waves at p (from the eye; y blocks over it) that a pixel so many blocks wide can show, z: the variance of the others, w: of all.
vec4 smallAt(vec2 p, float y, float wide, bool sea) {
    const vec3 middle = vec3(0.4, 1.7, 6.5), shortest = vec3(0.17, 0.75, 3.2), needs = vec3(5.0, 8.0, 11.0);         // blocks from crest to crest; log2 of the way over water they need to grow
    vec2 there = shelterAt(p, y, sea);
    vec3 wind = windAt(p);
    float u = length(wind.xy) * there.x;
    if (u < 0.3) return vec4(0.0);
    u *= max(1.0 + clamp(1.1 * (wind.z - 0.25), 0.0, 0.8) * gustAt(p, wide), 0.1);
    float all_ = 0.00512 * u * smoothstep(0.7, 2.5, u), longest = 0.8 * u * u;          // Cox and Munk 1954; the longest waves this wind can raise
    vec4 sum = vec4(0.0, 0.0, wp.wind.w * all_, wp.wind.w * all_);
    for (int i = 0; i < 3; i++) {
        float grown = middle[i] / max(longest, 1e-3), v = all_ * wp.smallAt[i].w / (1.0 + grown * grown) * exp2(min(there.y - needs[i], 0.0));
        vec2 shown = 1.0 - smoothstep(vec2(0.15), vec2(0.5), wide / (shortest[i] * vec2(1.0, 2.1)));      // two pixels a wave are the least that show it: more of them weave patterns
        sum.zw += v * vec2(1.0 - 0.5 * dot(shown, shown), 1.0);
        if (shown.y > 0.0 && v > 1e-6) { vec4 s = smallTile(i, p); sum.xy += (s.xy * shown.x + s.zw * shown.y) * sqrt(v); }
    }
    return sum;
}
// A side that faces away is hidden behind one that does not: what one sees there leans toward the eye as much. all_: how steep the waves are says how flat a look at them can be
vec3 waveLeaned(vec3 n, vec3 d, float rough, float all_) {
    float away = dot(n, d), least = 0.0004 + 0.25 * (rough + all_);
    return normalize(n - d * (away + sqrt(away * away + least)));
}
