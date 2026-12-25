// The middle and the high clouds (docs/plans/V2/whole-sky.md). The including shader has farparams.glsl, cloudshade.glsl and cloud.glsl before this, and declares cloudMapC, veilFibres and
// veilCells (VeilNoise.java). A place is xz from the eye along the flat map. Heights: CloudModel.java.
const float MIDDLE_FOOT = 1000.0, MIDDLE_THICK = 110.0, HIGH_AT = 1800.0, CELL_BLOCKS = 4096.0, FIBRE_BLOCKS = 18432.0;      // the last two: CloudPass.java

// x: strength of the middle layer in spreads of its noise, y: 0 a sheet, 1 cells, z: strength of the high one, w: the wind's direction, 16 a turn
vec4 veilAt(vec2 p) {
    vec2 l = cloudLevel(p);
    vec4 c = cloudRead(cloudMapC, p, l), q = fp.cloudAt[int(l.x)];
    c.w = texelFetch(cloudMapC, ivec3(min(ivec2(fract(q.xy + p * q.z) * 512.0), 511), int(l.x)), 0).w;        // 16 is 0 again: never blended
    return c;
}
// Both channels in spreads. blocks: how wide a texel is, foot: how wide a ray's trace is there
vec2 veilNoise(sampler2DArray of, vec2 uv, float turn, float blocks, float foot) {
    float f = floor(turn), w = turn - f, lod = log2(max(foot / blocks, 1.0));
    vec2 a = textureLod(of, vec3(uv, mod(f, 16.0)), lod).rg, b = textureLod(of, vec3(uv, mod(f + 1.0, 16.0)), lod).rg;
    return (mix(a, b, w) - 0.5) * 8.0 / sqrt(w * w + (1.0 - w) * (1.0 - w));
}
vec2 fibresAt(vec2 p, float times, float turn, float foot) { return veilNoise(veilFibres, fp.veil.zw * times + p * times / FIBRE_BLOCKS, turn, FIBRE_BLOCKS / (1024.0 * times), foot); }
// Optical thickness of the ice clouds straight up: soft bodies, and threads in them that are strong in one place and hardly there in another.
float highCloud(vec2 p, vec4 c, float foot) {
    if (c.z < -3.4) return 0.0;
    vec2 wide = fibresAt(p, 1.0, c.w, foot), near = fibresAt(p, 3.0, c.w, foot);
    float s = c.z + 0.95 * wide.y + 0.5 * near.y, body = smoothstep(-0.7, 3.4, s);
    if (body <= 0.0) return 0.0;
    float much = smoothstep(-1.6, 1.8, veilNoise(veilFibres, fp.veil.wz + p.yx / FIBRE_BLOCKS, c.w, FIBRE_BLOCKS / 1024.0, max(foot, 60.0)).y);         // here hardly a breath, there a veil
    float hair = fibresAt(p, 11.0, c.w, foot).x, kind = smoothstep(-1.2, 1.2, wide.x + 0.4 * near.y), k = mix(0.25, 0.8, kind);
    float threads = exp(k * (0.95 * near.x + 0.5 * hair) - 0.65 * k * k);
    float anvil = smoothstep(3.6, 11.0, c.z + 1.3 * wide.y + 1.1 * near.y + 0.5 * near.x);                     // spread from the head of a tower: thick and smooth, frayed at its edge
    return mix(mix(0.05, 0.28, much), 1.3, anvil) * body * sqrt(body) * mix(threads, 1.0, 0.6 * anvil);
}
// Its height wanders by some 70 blocks to either side: seen along it, one height is a ruler's line before every tower. Not for a steep look, where a slope would draw it out. up: the ray's y
float middleLift(vec2 p, vec4 c, float foot, float up) {
    float flat_ = 1.0 - smoothstep(0.08, 0.25, abs(up));
    return flat_ > 0.0 ? flat_ * 32.0 * clamp(veilNoise(veilCells, fp.veil.xy + p / CELL_BLOCKS, c.w, CELL_BLOCKS / 512.0, max(foot, 90.0)).y, -2.2, 2.2) : 0.0;
}
// A closed layer hangs down in rags instead of beginning at one height: with that it drew a line across every tower it met. What its density is multiplied by; ragged: its noise there.
float middleRags(vec4 c, float ragged, float h) { return mix(1.0, 1.6 * smoothstep(-0.05, 0.85, h + 0.3 * ragged), smoothstep(1.0, 2.8, c.x)); }
// Of the middle layer: how strong it is at a place, and from that its optical thickness straight up at a height in it (0 to 1), as if all of it were like there.
float middleStrength(vec2 p, vec4 c, float foot) {
    if (c.x < -3.2) return -4.0;
    vec2 cells = veilNoise(veilCells, fp.veil.xy + p / CELL_BLOCKS, c.w, CELL_BLOCKS / 512.0, foot);
    float small = veilNoise(veilCells, fp.veil.xy * 3.0 + p * 3.0 / CELL_BLOCKS, c.w, CELL_BLOCKS / 1536.0, foot).x, puffs = 0.65 * cells.y + 0.6 * cells.x + 0.45 * small;
    return c.y > 0.99 ? c.x + puffs : c.x + mix(0.25 * cells.x + 0.5 * veilNoise(veilFibres, fp.veil.xy + p / CELL_BLOCKS, c.w, CELL_BLOCKS / 1024.0, foot).x, puffs, c.y);
}
// Up to where in the layer there is cloud: puffs are flakes, a sheet fills it.
float middleTop(float restless) { return 1.0 - 0.7 * restless; }
float middleCloud(float s, float restless, float h) {
    if (s < -2.0) return 0.0;
    h /= middleTop(restless);
    if (h >= 1.0) return 0.0;
    float up = h > 0.3 ? (h - 0.3) / 0.7 : (0.3 - h) / 0.6, edge = smoothstep(0.0, 0.08, h) * (1.0 - smoothstep(0.92, 1.0, h));       // flat below, round on top
    float puff = max(s - 0.8 * up * up, 0.0);
    return edge * mix(0.75 * log(1.0 + exp(min(2.0 * s, 40.0))), 2.6 * (1.0 - exp(-0.3 * puff * puff)), restless);
}
