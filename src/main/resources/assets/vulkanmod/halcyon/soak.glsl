// Rain on the ground (docs/plans/V2/rain.md, RainPass.soak): wet under open sky, darker and smoother, puddles on the flat, drops ringing in them. Into the G-buffer, so the light, the
// reflections and the denoiser all see the same surface. The including shader has the frame block F with soakAt and soak, and sway (the camera's place, mod 1024).
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer SoakHeights { int h[]; };          // 256 x 256 columns: the height from which up the sky is open
const int SOAK_ACROSS = 256;

float soakHash(ivec2 p) { uint h = uint(p.x) * 374761393u + uint(p.y) * 668265263u; h = (h ^ h >> 13) * 1274126177u; return float(h >> 8) / 16777216.0; }
// Value noise that wraps with the camera's place: cell must divide 1024.
float soakNoise(vec2 at, float cell) {
    vec2 p = at / cell, f = fract(p);
    ivec2 i = ivec2(floor(p)), m = ivec2(int(1024.0 / cell) - 1);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(soakHash(i & m), soakHash((i + ivec2(1, 0)) & m), f.x), mix(soakHash((i + ivec2(0, 1)) & m), soakHash((i + 1) & m), f.x), f.y);
}
// How much of the rain gets to a place, 0 to 1. P: from the camera, n: toward the viewer. Outside the table all is open. Rain is blown in under a roof's edge and water
// creeps on: the share of open columns within two blocks, its line frayed by noise. A neighbour counts as roof only well above the place, or every step up would dry the
// ground at its foot.
float openShare(vec3 P, vec3 n) {
    vec2 w = P.xz + F.sway.xz;
    vec2 at = F.soakAt.xz + P.xz + n.xz * 0.02 + 2.2 * (vec2(soakNoise(w, 2.0), soakNoise(w + 37.0, 2.0)) - 0.5) + 0.8 * (vec2(soakNoise(w, 0.5), soakNoise(w + 11.0, 0.5)) - 0.5) - 0.5;
    float y = F.soakAt.y + P.y + n.y * 0.02;
    ivec2 c = ivec2(floor(at)), own = ivec2(floor(F.soakAt.xz + P.xz + n.xz * 0.02));
    vec2 f = at - vec2(c);
    float open = 0.0;
    for (int j = -1; j <= 2; j++) for (int i = -1; i <= 2; i++) {
        ivec2 k = c + ivec2(i, j);
        vec2 aside = max(1.0 - 0.5 * abs(vec2(i, j) - f), 0.0);
        bool roofed = all(greaterThanEqual(k, ivec2(0))) && all(lessThan(k, ivec2(SOAK_ACROSS)))
                && float(SoakHeights(F.soak.xy).h[k.y * SOAK_ACROSS + k.x]) > y + (k == own ? 0.06 : 1.6);
        if (!roofed) open += aside.x * aside.y;
    }
    return smoothstep(0.1, 0.9, open * 0.25);
}
void soakIn(vec3 P, vec3 n, float t, float share, bool plant, inout vec3 albedo, inout float rough, float metal, inout vec3 bump) {
    float wet = F.soakAt.w * share, up = smoothstep(0.3, 0.9, n.y);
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
    // Drops at random: rings that grow and die, in two grids of cells of half a block, one shifted against the other. A cell's turn comes every 2/3 s; each time the drop falls
    // somewhere else in it, and in a light rain often not at all.
    vec2 tilted = vec2(0.0);
    float time = uintBitsToFloat(F.soak.w) * 1.5;          // whole at the clock's wrap (3,600 s)
    for (int g = 0; g < 2; g++) {
        vec2 p = at * 2.0 + float(g) * vec2(0.5, 0.37);
        ivec2 cell = ivec2(floor(p)) & 2047;
        float run = time + soakHash(cell + g * 71);
        ivec2 turn = cell + int(run) * ivec2(3011, 5839) + g * 9973;
        if (soakHash(turn + 5) > rain) continue;
        float when = fract(run);
        vec2 from = (fract(p) - 0.3 - 0.4 * vec2(soakHash(turn + 17), soakHash(turn + 39))) * 0.5;
        float far_ = length(from), off = (far_ - 0.14 * when) / 0.015;
        if (far_ > 1e-3) tilted += from / far_ * (-off * exp(-off * off) * (1.0 - when));
    }
    tilted *= 0.25 * min(rain * 2.0, 1.0) * puddle * fade;
    if (tilted != vec2(0.0)) bump = normalize((dot(bump, bump) > 0.0 ? bump : n) + vec3(tilted.x, 0.0, tilted.y));
}
