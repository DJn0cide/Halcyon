// Rain on the ground (docs/plans/V2/rain.md, RainPass.soak): wet under open sky, darker and smoother, puddles on the flat, drops ringing in them. Into the G-buffer, so the light, the
// reflections and the denoiser all see the same surface. The including shader has the frame block F with soakAt and soak, and sway (the camera's place, mod 1024).
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer SoakHeights { int h[]; };          // 256 x 256 columns: the height from which up the sky is open
const int SOAK_ACROSS = 256;

// P: from the camera, n: toward the viewer. Outside the table all is open.
bool openAbove(vec3 P, vec3 n) {
    ivec2 c = ivec2(floor(F.soakAt.xz + P.xz + n.xz * 0.02));
    if (any(lessThan(c, ivec2(0))) || any(greaterThanEqual(c, ivec2(SOAK_ACROSS)))) return true;
    return F.soakAt.y + P.y + n.y * 0.02 >= float(SoakHeights(F.soak.xy).h[c.y * SOAK_ACROSS + c.x]) - 0.06;
}
float soakHash(ivec2 p) { uint h = uint(p.x) * 374761393u + uint(p.y) * 668265263u; h = (h ^ h >> 13) * 1274126177u; return float(h >> 8) / 16777216.0; }
// Value noise that wraps with the camera's place: cell must divide 1024.
float soakNoise(vec2 at, float cell) {
    vec2 p = at / cell, f = fract(p);
    ivec2 i = ivec2(floor(p)), m = ivec2(int(1024.0 / cell) - 1);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(soakHash(i & m), soakHash((i + ivec2(1, 0)) & m), f.x), mix(soakHash((i + ivec2(0, 1)) & m), soakHash((i + 1) & m), f.x), f.y);
}
void soakIn(vec3 P, vec3 n, float t, bool plant, inout vec3 albedo, inout float rough, float metal, inout vec3 bump) {
    float wet = F.soakAt.w, up = smoothstep(0.3, 0.9, n.y);
    if (metal < 0.5) albedo *= 1.0 - 0.35 * wet * rough;          // the more pores, the darker
    if (plant) { rough = mix(rough, 0.6 * rough, wet); return; }
    rough = mix(rough, 0.45 * rough, wet * (0.4 + 0.6 * up));
    if (up < 0.9) return;
    vec2 at = P.xz + F.sway.xz;
    float low = 0.65 * soakNoise(at, 4.0) + 0.35 * soakNoise(at, 2.0);
    float puddle = smoothstep(0.66 - 0.1 * wet, 0.72 - 0.1 * wet, low) * smoothstep(0.5, 1.0, wet);
    if (puddle <= 0.0) return;
    rough = mix(rough, 0.03, puddle);
    albedo *= 1.0 - 0.2 * puddle;
    if (dot(bump, bump) > 0.0) bump = normalize(mix(normalize(bump), n, puddle));          // water lies flat
    float rain = uintBitsToFloat(F.soak.z), fade = 1.0 - smoothstep(8.0, 16.0, t);
    if (rain <= 0.0 || fade <= 0.0) return;
    // a drop in each cell of half a block: a ring that grows and dies
    ivec2 cell = ivec2(floor(at * 2.0));
    float when = fract(uintBitsToFloat(F.soak.w) * 1.5 + soakHash(cell & 2047));
    vec2 middle = (vec2(cell) + 0.3 + 0.4 * vec2(soakHash((cell + 17) & 2047), soakHash((cell + 39) & 2047))) * 0.5, from = at - middle;
    float far_ = length(from), off = (far_ - 0.14 * when) / 0.015;
    if (far_ > 1e-3) {
        float tilt = -off * exp(-off * off) * (1.0 - when) * 0.25 * min(rain * 2.0, 1.0) * puddle * fade;
        bump = normalize((dot(bump, bump) > 0.0 ? bump : n) + vec3(from.x, 0.0, from.y) / far_ * tilt);
    }
}
