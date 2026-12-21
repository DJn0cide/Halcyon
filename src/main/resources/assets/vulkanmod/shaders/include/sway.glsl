// Foliage sway (docs/plans/M4/foliage.md). The one source of the motion: the raster vertex shader, the compute pass that moves the
// traced copy and the motion vectors all include this. w: world position mod 1024 (the waves repeat there), t: seconds mod 600.
vec3 swayOffset(vec3 w, float t) {
    const float K = 6.28318530718 / 1024.0, W = 6.28318530718 / 600.0;
    float phase = dot(w, vec3(60.0, 34.0, 47.0)) * K;
    float a = t * W;
    return vec3(sin(a * 162.0 + phase) + 0.4 * sin(a * 372.0 + phase * 2.0),
                0.3 * sin(a * 200.0 + phase * 2.0 + 1.0),
                cos(a * 134.0 + phase) + 0.4 * cos(a * 315.0 + phase * 3.0)) * 0.05;
}
// 1 near the camera, 0 from the sway distance on; dist is the distance to the camera of the unmoved point
float swayFade(float dist, float radius) { return radius > 0.0 ? 1.0 - smoothstep(0.75 * radius, radius, dist) : 0.0; }
