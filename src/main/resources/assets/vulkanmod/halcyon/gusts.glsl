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

vec3 windAt(vec2 p) { return fp.weatherOn.y > 0.0 ? weatherAt(p, 7).xyz : wp.wind.xyz; }
