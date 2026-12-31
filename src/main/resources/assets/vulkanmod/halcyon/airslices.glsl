// The including shader has fp and skylookup.glsl (airStart) first.
// Where along a ray its slices end, and in which slice a place lies (0 to 1). From high up the haze over the sea is a thin skin at the end of a long way: with slices that only widen with distance they
// were a thousand blocks deep there, and showed as rings on the sea (2026-12-31). So part of them, more the farther it is, end where the ray meets the low ground or comes closest to it, ever closer together.
const float AIR_GROUND = 40.0;
vec3 airWay(vec3 d) {       // x where the air begins, y where the ground is, z the share of the slices before that
    float t0 = airStart(d), k = fp.bend.x * dot(d.xz, d.xz), h = max(fp.eye.w - AIR_GROUND, 0.0), t = 0.0;
    if (d.y < 0.0) { float q = d.y * d.y - 4.0 * k * h; t = q >= 0.0 ? 2.0 * h / (sqrt(q) - d.y) : -0.5 * d.y / k; }
    // Only from high up. Close to the land the way to the ground jumps by kilometres from one row of the table to the next at eye level, and between two rows that divide the way differently nothing
    // fits: a line across everything on the horizon (user, 2026-12-31)
    t = mix(t0, clamp(t, t0, 0.9 * fp.bend.w), smoothstep(400.0, 1500.0, fp.eye.w));
    return vec3(t0, t, 0.75 * (t - t0) / (t - t0 + 2000.0));
}
float airSliceEnd(vec3 way, float s) {
    if (s < way.z) { float a = 1.0 - s / way.z; return way.y - (way.y - way.x) * a * a; }
    float a = (s - way.z) / (1.0 - way.z);
    return way.y + max(fp.bend.w - way.y, 1.0) * a * a * a;
}
float airSlice(vec3 d, float t) {
    vec3 way = airWay(d);
    if (t < way.y) return way.z * (1.0 - sqrt(clamp((way.y - t) / max(way.y - way.x, 1e-3), 0.0, 1.0)));
    return way.z + (1.0 - way.z) * pow(clamp((t - way.y) / max(fp.bend.w - way.y, 1.0), 0.0, 1.0), 1.0 / 3.0);
}
