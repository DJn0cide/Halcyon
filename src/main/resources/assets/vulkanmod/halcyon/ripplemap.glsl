// Looks at the ripples around the eye (ripples.comp). The including shader declares ripples and wp first.
// p: from the eye, y: the water's height in the world, d: the ray, across: a pixel's width there. xy slope, z variance of what no pixel shows
float ringsHigh;           // and how high they stand there
vec3 ripplesAt(vec2 p, float y, vec3 d, float across) {
    ringsHigh = 0.0;
    if (wp.rippleAt.z <= 0.0) return vec3(0.0);
    vec2 q = p + wp.rippleAt.xy, e = min(q, 1.0 / wp.rippleAt.w - q);
    float in_ = min(e.x, e.y);
    if (in_ <= 0.5) return vec3(0.0);
    uint column = wp.columns[int(q.y) * COLUMNS + int(q.x)];
    if (column != 0u && abs(float(column & 0xFFFFFu) / 64.0 - 1024.0 - y) > 0.3) return vec3(0.0);        // another water, over or under it
    vec2 way = d.xz / max(abs(d.y), 0.15) * -sign(d.y);
    for (int i = 0; i < 2; i++) q = p + wp.rippleAt.xy + way * textureLod(ripples, q * wp.rippleAt.w, 0.0).x;       // they stand up: the ray meets them sooner or later than the flat
    float long_ = across / max(abs(d.y), 0.02), looks = clamp(ceil(long_ / (2.0 * wp.rippleAt.z)), 1.0, 4.0);
    vec2 along = p * (long_ / max(length(p), 1e-3)), s = vec2(0.0), sq = vec2(0.0);
    for (float k = 0.5; k < looks; k++) { vec2 v = textureLod(ripples, (q + along * (k / looks - 0.5)) * wp.rippleAt.w, 0.0).zw; s += v; sq += v * v; }
    s /= looks;
    float fade = smoothstep(0.5, 3.0, in_);
    ringsHigh = fade * textureLod(ripples, q * wp.rippleAt.w, 0.0).x;
    return vec3(s, max(dot(sq / looks - s * s, vec2(1.0)), 0.0)) * vec3(fade, fade, fade * fade);
}
