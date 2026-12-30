// Fog as a layer on the land (docs/plans/V2/fog.md): a map says how thick it is and how high it reaches, its top is soft. The including shader has farparams.glsl and declares fogMap.
// x how much it takes a block (1 / blocks), y the height its top lies at, z how soft the top is in blocks. p: from the eye.
vec3 fogOf(vec2 p) {
    vec3 f = textureLod(fogMap, fp.fogAt.xy + p * fp.fogAt.z, 0.0).xyz;
    vec2 w = p * 0.0122718 + fp.fogWaves.xy;         // slow waves on the top, 512, 160 and 90 blocks long, carried by the wind
    f.y += f.z * (0.7 * sin(w.x + 1.3 * sin(w.y)) + 0.5 * sin(w.x * 3.0 - w.y * 1.0) + 0.35 * sin(w.y * 5.0 + w.x * 2.0));
    vec2 out_ = smoothstep(vec2(0.42), vec2(0.49), abs(p) * fp.fogAt.z);     // the map's edge
    f.x *= (1.0 - out_.x) * (1.0 - out_.y);
    return f;
}
float fogAtHeight(vec3 f, float y) { return f.x / (1.0 + exp(clamp((y - f.y) / f.z, -40.0, 40.0))); }
// All of it over a height, straight up: optical thickness.
float fogAbove(vec3 f, float y) { float q = (f.y - y) / f.z; return f.x * f.z * (q > 30.0 ? q : log(1.0 + exp(max(q, -30.0)))); }
// Between two heights, on a way of so many blocks.
float fogBetween(vec3 f, float y0, float y1, float len) {
    float dy = y1 - y0;
    return abs(dy) < 0.05 ? fogAtHeight(f, 0.5 * (y0 + y1)) * len : (fogAbove(f, y0) - fogAbove(f, y1)) * len / dy;
}
// Drops send light on mostly forward; a share has met several of them and goes anywhere.
float fogPhase(float c) { const float g = 0.75; return 0.55 * (1.0 - g * g) / (12.566371 * pow(1.0 + g * g - 2.0 * g * c, 1.5)) + 0.45 / 12.566371; }
// The straight light that comes down through the fog to a height; sine: of its height above the horizon.
float fogThrough(vec3 f, float y, float sine) { return exp(-fogAbove(f, y) / max(sine, 0.06)); }
// What fog sends of a light with this much left of it (full: as sunLight(), divided by pi): straight, and what the fog above has already spread.
vec3 fogSun(vec3 full, float phase, float direct, float sine) { return full * (3.1415927 * phase * direct + 0.5 * (1.0 - direct) * min(2.0 * max(sine, 0.0), 1.0)); }
// The sun or the moon on what lies in or under fog. Some of what fog takes from it still comes down from about there.
float fogOnLand(vec3 v) {           // from the eye, y in the world
    if (fp.fogAt.z <= 0.0 || v.y > fp.fogAt.w) return 1.0;
    vec3 f = fogOf(v.xz);
    return f.x <= 0.0 ? 1.0 : mix(fogThrough(f, v.y, max(abs(sky.sunDir.y), 0.1)), 1.0, 0.25);
}
// Damp air deep in caves, 1 / blocks at a place (from the eye, y in the world): thicker and thicker down to the lava, in slow swathes.
float caveFog(vec3 v) {
    float s = clamp((fp.caveFog.x - v.y) * fp.caveFog.y, 0.0, 1.1);
    if (fp.caveFog.z <= 0.0 || s <= 0.0) return 0.0;
    vec2 w = v.xz * 0.0122718 + fp.fogWaves.xy;
    float swathe = sin(w.x * 4.0 + 0.11 * v.y + 1.4 * sin(w.y * 3.0)) + 0.6 * sin(w.y * 7.0 - 0.23 * v.y + sin(w.x * 5.0));
    return fp.caveFog.z * s * s * (1.0 + 0.3 * swathe);
}
#ifdef FOG_AROUND
// Mean light from all sides in the open at a height (y in the world), with what the land throws back: needs the grid of the haze as air, airgrid.glsl and skypicture.glsl. full: as sunLight().
vec3 fogAround(float y, vec3 full, float sine) {
    vec3 up = texelFetch(air, ivec3(0, 0, AIR_SIDES), 0).rgb;
    if (fp.cloudLife.w > 0.0) up = mix(up, texelFetch(air, ivec3(8, 0, AIR_SIDES), 0).rgb, skyUnder(y));
    return 0.5 * up + 0.1 * (up + full * max(sine, 0.0));
}
// The fog a ray meets that is not the picture's: in mirrors, behind water (the picture's own is taken by the march of the clouds). v: where it begins, from the eye, y in the world; len blocks along d;
// dir, full: the sun or the moon, as sunLight(). Light it adds, a: what passes. Few steps in closed form, so without noise.
vec4 fogAlong(vec3 v, vec3 d, float len, vec3 dir, vec3 full) {
    float dim = fp.lens.z;
    if (fp.fogAt.z <= 0.0 || dim <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    float over = v.y - fp.fogAt.w, reach = 0.49 / fp.fogAt.z, bend = fp.bend.x * dot(d.xz, d.xz);
    if (over > 0.0) {
        if (d.y > -1e-3 || over > -d.y * len) return vec4(0.0, 0.0, 0.0, 1.0);
        v -= d * (over / d.y); len += over / d.y;
    } else if (d.y > 1e-3) len = min(len, -over / d.y);
    len = min(len, reach);
    float light = 1.0, from = 0.0, y0 = v.y, whole = 0.0, half_ = 0.0;
    vec3 mean = vec3(0.0);          // the fog where most of what it sends comes from: lit once, not at every look
    for (int i = 1; i <= 4; i++) {            // only mirrors ask: more looks show no difference
        float to = len * float(i * i) / 16.0, mid = 0.5 * (from + to), y1 = v.y + (d.y + bend * to) * to;
        vec3 f = fogOf(v.xz + d.xz * mid);
        float tau = f.x > 0.0 ? fogBetween(f, y0, y1, to - from) * dim : 0.0, pass = exp(-tau), gives = light * (1.0 - pass);
        half_ += gives * mid; mean += gives * f; whole += gives;
        light *= pass;
        from = to; y0 = y1;
    }
    if (whole < 1e-3) return vec4(0.0, 0.0, 0.0, 1.0);
    half_ /= whole;
    vec3 at = v + d * half_;
    at.y += bend * half_ * half_;
    vec3 lit = fogAround(at.y, full, dir.y);
    if (dir.y > -0.03) lit += fogSun(full, fogPhase(dot(d, dir)), fogThrough(mean / whole, at.y, dir.y), dir.y) * cloudShade(at);
    return vec4(whole * lit, light);
}
#endif
