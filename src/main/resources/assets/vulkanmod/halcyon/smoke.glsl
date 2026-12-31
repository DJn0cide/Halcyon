// Smoke of a world of lava without a sky (docs/plans/V2/nether.md, Smoke.java): thick over the lava, thin under the roof, in billows that rise. Include after farparams.glsl and the push constants
// that hold fp; the including shader declares fogMap (here the map of open lava) and, for the billows, cloudNoise with SMOKE_NOISE defined.
const float SMOKE_THINS = 2.1;                        // e to the minus this is left of it under the roof. Smoke.java too
const vec3 SMOKE_LAVA = vec3(2.8, 0.86, 0.19);        // what the rays of the near grid bring over a sea of lava, measured in pictures: redder than its lamps' colour, for they also meet the lava itself and red rock
bool smoky() { return fp.smoke[0].z > 0.0; }
// Taken a block at a height (y in the world), without the billows.
float smokeMean(float y) {
    float s = (y - fp.smoke[0].x) * fp.smoke[0].y;
    return fp.smoke[0].z * exp(-SMOKE_THINS * max(s, 0.0)) * (1.0 - smoothstep(1.0, 1.04, s));
}
// From the lava straight up to a height: optical thickness.
float smokeUnder(float y) { return fp.smoke[0].z / (SMOKE_THINS * fp.smoke[0].y) * (1.0 - exp(-SMOKE_THINS * clamp((y - fp.smoke[0].x) * fp.smoke[0].y, 0.0, 1.0))); }
#ifdef SMOKE_NOISE
// v: from the eye, y in the world; wide: how far apart the places lie where it is read (billows finer than that fade out, so nothing shimmers). About 1 on the mean.
float smokeLumps(vec3 v, float wide) {
    vec3 p = vec3(v.x + fp.smoke[2].x / fp.smoke[2].z, v.y - fp.smoke[2].w, v.z + fp.smoke[2].y / fp.smoke[2].z);          // both sizes fit into the map of lava a whole number of times
    float large = 1.0 - smoothstep(60.0, 200.0, wide), small = 1.0 - smoothstep(10.0, 45.0, wide), n = 0.0;
    if (large <= 0.0) return 1.0;
    n = 0.75 * textureLod(cloudNoise, p * (12.0 / 8192.0), 0.0).r;
    p.y -= fp.smoke[2].w;
    if (small > 0.0) n += 0.5 * small * textureLod(cloudNoise, p * (48.0 / 8192.0), 0.0).r;
    return mix(1.0, 0.05 + 2.5 * smoothstep(-0.28, 0.22, n), large);
}
float smokeAt(vec3 v, float wide) { float m = smokeMean(v.y); return m <= 0.0 ? 0.0 : m * smokeLumps(v, wide); }
#endif
// It sends light on mostly forward: what comes up from the lava is seen best looking down into it. down: how far the eye looks down, -1 to 1.
float smokeForward(float down) { return 1.0 + 0.5 * down; }
// The mean light from all sides at a place, by the open lava below and around it and the smoke in between.
vec3 smokeLit(vec3 v) {
    vec2 at = fp.smoke[2].xy + v.xz * fp.smoke[2].z;
    float up = max(v.y - fp.smoke[0].x, 0.0), r = (24.0 + 0.9 * up) * fp.smoke[2].z;
    float share = 0.3 * textureLod(fogMap, at, 0.0).x + 0.175 * (textureLod(fogMap, at + vec2(r, 0.4 * r), 0.0).x + textureLod(fogMap, at + vec2(-0.4 * r, r), 0.0).x
                                                              + textureLod(fogMap, at - vec2(r, 0.4 * r), 0.0).x + textureLod(fogMap, at + vec2(0.4 * r, -r), 0.0).x);
    return SMOKE_LAVA * ((0.5 * share + 0.012) * exp(-0.8 * smokeUnder(v.y)));
}
// All of it on len blocks along d from v, in closed form and without billows: for mirrors and what is seen through glass. Light it adds, a: what passes.
vec4 smokeAlong(vec3 v, vec3 d, float len) {
    if (!smoky()) return vec4(0.0, 0.0, 0.0, 1.0);
    float top = fp.smoke[0].x + 1.0 / fp.smoke[0].y;
    if (v.y > top) {
        if (d.y > -1e-3) return vec4(0.0, 0.0, 0.0, 1.0);
        float t = (top - v.y) / d.y;
        if (t >= len) return vec4(0.0, 0.0, 0.0, 1.0);
        v += d * t; len -= t;
    } else if (d.y > 1e-3) len = min(len, (top - v.y) / d.y);
    float y1 = v.y + d.y * len, dy = y1 - v.y, tau = abs(dy) < 0.5 ? smokeMean(v.y + 0.5 * dy) * len : (smokeUnder(y1) - smokeUnder(v.y)) * len / dy;
    vec3 half_ = v + d * min(0.5 * len, 0.7 / max(smokeMean(v.y), 1e-4));
    return vec4(fp.smoke[1].rgb * smokeLit(half_) * (smokeForward(-d.y) * (1.0 - exp(-tau))), exp(-tau));
}
