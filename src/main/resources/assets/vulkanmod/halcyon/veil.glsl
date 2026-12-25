// The middle and the high clouds (docs/plans/V2/whole-sky.md). The including shader has farparams.glsl, cloudshade.glsl and cloud.glsl before this, and declares cloudMapC, veilFibres and
// veilCells (VeilNoise.java). A place is xz from the eye along the flat map. Heights: CloudModel.java.
const float MIDDLE_FOOT = 1000.0, MIDDLE_THICK = 110.0, HIGH_AT = 1800.0, CELL_BLOCKS = 4096.0, FIBRE_BLOCKS = 12288.0;      // the last two: CloudPass.java

// x: strength of the middle layer in spreads of its noise, y: 0 a sheet, 1 cells, z: strength of the high one, w: the wind's direction, 16 a turn
vec4 veilAt(vec2 p) {
    vec2 l = cloudLevel(p);
    vec4 c = cloudRead(cloudMapC, p, l), q = fp.cloudAt[int(l.x)];
    c.w = texelFetch(cloudMapC, ivec3(min(ivec2(fract(q.xy + p * q.z) * 512.0), 511), int(l.x)), 0).w;        // 16 is 0 again: never blended
    return c;
}
// blocks: how wide a texel is, foot: how wide a ray's trace is there
float veilNoise(sampler2DArray of, vec2 uv, float turn, float blocks, float foot) {
    float f = floor(turn), w = turn - f, lod = log2(max(foot / blocks, 1.0));
    float a = textureLod(of, vec3(uv, mod(f, 16.0)), lod).r, b = textureLod(of, vec3(uv, mod(f + 1.0, 16.0)), lod).r;
    return (mix(a, b, w) - 0.5) * 8.0 / sqrt(w * w + (1.0 - w) * (1.0 - w));
}
// Optical thickness of the ice clouds straight up.
float highCloud(vec2 p, vec4 c, float foot) {
    if (c.z < -3.6) return 0.0;
    float broad = veilNoise(veilFibres, fp.veil.zw + p / FIBRE_BLOCKS, c.w, FIBRE_BLOCKS / 1024.0, foot), fine = veilNoise(veilFibres, fp.veil.zw * 4.0 + p * 4.0 / FIBRE_BLOCKS, c.w, FIBRE_BLOCKS / 4096.0, foot);
    return 0.0933 * log(1.0 + exp(min((c.z + broad + 0.4 * fine) * 2.727, 40.0))) * (1.0 + 0.4 * clamp(fine, -1.5, 2.0));
}
// Of the middle layer: how strong it is at a place, and from that its optical thickness straight up at a height in it (0 to 1), as if all of it were like there.
float middleStrength(vec2 p, vec4 c, float foot) {
    if (c.x < -3.2) return -4.0;
    float cells = veilNoise(veilCells, fp.veil.xy + p / CELL_BLOCKS, c.w, CELL_BLOCKS / 512.0, foot);
    return c.y > 0.99 ? c.x + 0.8 * cells : c.x + mix(0.25 * cells + 0.5 * veilNoise(veilFibres, fp.veil.xy + p / CELL_BLOCKS, c.w, CELL_BLOCKS / 1024.0, foot), 0.8 * cells, c.y);
}
float middleCloud(float s, float restless, float h) {
    if (s < -2.0) return 0.0;
    h /= 1.0 - 0.4 * restless;          // cells are as high as they are wide
    if (h >= 1.0) return 0.0;
    float up = h > 0.3 ? (h - 0.3) / 0.7 : (0.3 - h) / 0.6, edge = smoothstep(0.0, 0.08, h) * (1.0 - smoothstep(0.92, 1.0, h));       // flat below, round on top
    return edge * mix(0.75 * log(1.0 + exp(min(2.0 * s, 40.0))), 2.6 * smoothstep(0.0, 1.5, s - 1.1 * up * up), restless);
}
