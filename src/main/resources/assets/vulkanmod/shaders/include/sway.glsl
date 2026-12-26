// Foliage in the wind (docs/plans/M4/foliage.md, rt/SwayWind.java). The one source of the motion: the raster vertex shader, the compute pass that moves the
// traced copy and the motion vectors all include this. w: world position mod 1024 (everything here repeats there: whole numbers only before K).
// drift: xy how far the wind has carried its gusts, z the plants' own beat (radians), w turbulence; push: xy how far plants lean on average, blocks,
// z how far they swing, w how far leaves rustle. plant: 1 for what grows from its foot, 0 for leaves and vines, which bend less.
// The gusts at a place (w: world x, z mod 1024): the wind there is times this, 1 in smooth air. drift as below. Also the falling rain's (precip.comp) and SwayWind.gust's.
float swayGust(vec2 w, vec4 drift) {
    const float K = 6.28318530718 / 1024.0;
    vec2 g = (w - drift.xy) * K;                         // gusts stand still in the moving air: 120, 30 and 12 blocks across
    float gust = 0.75 * sin(dot(g, vec2(7.0, -5.0)) + 1.2 * sin(dot(g, vec2(3.0, 9.0))))
               + 0.45 * sin(dot(g, vec2(-21.0, 26.0)) + 1.1 * sin(dot(g, vec2(17.0, 8.0))))
               + 0.25 * sin(dot(g, vec2(71.0, 47.0)));
    return max(1.0 + drift.w * gust, 0.05);
}
vec3 swayOffset(vec3 w, vec4 drift, vec4 push, float plant) {
    const float K = 6.28318530718 / 1024.0;
    float gust = swayGust(w.xz, drift);
    float p = dot(w, vec3(60.0, 34.0, 47.0)) * K, a = drift.z, swing = push.z * (0.4 + 0.6 * gust);
    vec3 off = vec3(sin(a * 5.0 + p) + 0.4 * sin(a * 11.0 + p * 2.0),
                    0.3 * sin(a * 6.0 + p * 2.0 + 1.0),
                    cos(a * 4.0 + p) + 0.4 * cos(a * 9.0 + p * 3.0)) * swing;
    float r = dot(w, vec3(310.0, 230.0, 270.0)) * K;
    off += vec3(sin(a * 23.0 + r), sin(a * 19.0 + r * 2.0), cos(a * 21.0 + r)) * (push.w * gust);
    off.xz += push.xy * (gust * mix(0.3, 1.0, plant));
    off.y -= 0.5 * plant * dot(off.xz, off.xz);          // a stem bends over, it does not grow
    return off;
}
// How much of the wind gets here, from the sky light (0 to 1) of the mesh: caves and rooms are calm.
float swayOpen(float sky) { return mix(0.12, 1.0, smoothstep(0.15, 0.6, sky)); }
// 1 near the camera, 0 from the sway distance on; dist is the distance to the camera of the unmoved point
float swayFade(float dist, float radius) { return radius > 0.0 ? 1.0 - smoothstep(0.75 * radius, radius, dist) : 0.0; }
