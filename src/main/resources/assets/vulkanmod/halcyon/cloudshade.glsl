// The light under and between clouds (docs/plans/V2/clouds.md). The including shader has farparams.glsl and declares cloudLight, the volume of cloud_light.comp.
// Which of the three maps, and how much of the next: x the finer one, y the share of the coarser.
vec2 cloudLevel(vec2 p) {
    float far = max(abs(p.x), abs(p.y));
    for (int i = 0; i < 2; i++) {
        float e = far * fp.cloudAt[i].z;             // 0.5 at the map's edge
        if (e < 0.46) return vec2(float(i), smoothstep(0.38, 0.45, e));
    }
    return vec2(2.0, 0.0);
}
// How much cloud lies between a place and the sun or the moon: optical thickness, from the volume of slanted columns (cloud_light.comp).
float cloudAbove(vec3 at) {
    vec4 s = fp.cloudSun, v = fp.cloudSpan;
    vec2 p = at.xz - s.xy * (at.y - s.z), l = cloudLevel(p);
    float z = (clamp((at.y - v.x) * v.y * 32.0, 0.5, 31.5)) / 96.0;
    if (at.y >= v.z) return 0.0;
    vec4 q = fp.cloudAt[int(l.x)];
    float a = textureLod(cloudLight, vec3(q.xy + p * q.z, z + l.x / 3.0), 0.0).r;
    if (l.y > 0.0) { q = fp.cloudAt[int(l.x) + 1]; a = mix(a, textureLod(cloudLight, vec3(q.xy + p * q.z, z + (l.x + 1.0) / 3.0), 0.0).r, l.y); }
    return a;
}
// The share of the sun or the moon that arrives at a place.
float cloudShade(vec3 at) { return fp.cloudLife.w > 0.0 ? exp(-cloudAbove(at)) : 1.0; }
// Under a grey sky: how much of what the open sky would send is replaced at a height (y in the world).
float cloudGrey(float y) { return fp.cloudGrey.x * (1.0 - smoothstep(0.0, 1.0, (y - fp.cloudGrey.z) * fp.cloudGrey.w)); }
// What a grey sky sends from a direction, of its mean on level ground: brightest overhead (Moon and Spencer).
float cloudFrom(float up) { return (1.0 + 2.0 * max(up, 0.0)) * (3.0 / 7.0); }
