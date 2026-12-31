// The wind over the water at a place, and its gusts (docs/plans/V2/water.md, "Waves"). The including shader has farparams.glsl, waves.glsl, weathermap.glsl, fp and wp.
uint smallHash(ivec2 c) {
    uint h = uint(c.x) * 0x9E3779B1u ^ uint(c.y) * 0x85EBCA77u;
    h = (h ^ h >> 15) * 0x2C1B3C6Du;
    h = (h ^ h >> 12) * 0x297A2D39u;
    return h ^ h >> 15;
}
vec2 smallPart(uint h) { return vec2(h & 65535u, h >> 16) / 65536.0; }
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

// The wind is nowhere even, and films on the water keep lanes of it smooth until the wind tears them (5 to 9 blocks a second): what one sees of a sea from high up, where no single wave shows any more
// (user, 2026-12-31: from 500 blocks and from space the water looked the same). Cells of 4,960, 1,240 and 310 blocks, in those of the largest gusts: they drift with them. A share of the wind u
float patchNoise(vec2 v, ivec2 c, uint kind) {
    vec2 f = fract(v), w = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    c += ivec2(floor(v));
    vec4 g;
    for (int k = 0; k < 4; k++) { ivec2 o = ivec2(k & 1, k >> 1); g[k] = dot(smallPart(smallHash(c + o & 65535) * (2u * kind + 1u)) * 2.0 - 1.0, f - vec2(o)); }
    return 1.6 * mix(mix(g.x, g.y, w.x), mix(g.z, g.w, w.x), w.y);
}
float patchAt(vec2 p, float u, float wide) {
    ivec2 c = ivec2(wp.gust[0].zw);
    vec2 v = wp.gust[0].xy + p / 620.0;
    float big = patchNoise((vec2(c & 7) + v) / 8.0, c >> 3, 1u), mid = patchNoise((vec2(c & 1) + v) / 2.0 + 0.25 * big, c >> 1, 2u), film = smoothstep(9.0, 5.0, u);
    // lanes only where the wind is weak already, wider there and torn at the ends: without that they were closed loops, like string on the sea
    float weak = smoothstep(0.15, -0.35, big), lanes = weak * smoothstep(0.05 + 0.25 * weak, 0.0, abs(mid)), much = clamp(1.0 + 0.7 * big + 0.4 * mid, 0.35, 1.45);
    if (film > 0.0 && wide < 60.0) lanes = max(lanes, 0.8 * smoothstep(0.05, -0.3, mid) * smoothstep(0.25, 0.0, abs(patchNoise(2.0 * v + 0.6 * mid, 2 * c, 3u))) * (1.0 - smoothstep(20.0, 60.0, wide)));
    return much * (1.0 - 0.55 * film * lanes);
}

vec3 windAt(vec2 p) { return fp.weatherOn.y > 0.0 ? weatherAt(p, 7).xyz : wp.wind.xyz; }
