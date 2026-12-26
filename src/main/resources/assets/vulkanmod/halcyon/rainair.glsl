// Rain and snow as stuff in the air (docs/plans/V2/rain.md): how much close by, and where drops and flakes send light. For near_air.comp and the march of cloudmarch.glsl.
// Include after farparams.glsl and the push constants that hold fp.
const float RAIN_NEAR = 0.002, RAIN_FAR = 0.0008;          // 1 / block in heavy rain (0.7), close by and far off
// How much mist an intensity of rain or snow (0 to 1) makes: hardly any from a drizzle, twice a heavy rain's from a downpour. RainPass.mistOf too.
float mistOf(float rain) { float s = max(rain - 0.05, 0.0) / 0.65; return s * s; }
// The same seen as a curtain from far off. Rain hangs under a low foot, so a few kilometres off its curtain is a short strip: to be seen it must be dense. A light rain
// (0.2) takes two thirds of a storm-free downpour's, far more than its mist close by; a storm's own mist is above all of this.
float curtainOf(float rain) { return max(mistOf(rain), 2.0 * smoothstep(0.03, 0.3, rain)); }
float dropHg(float c, float g) { float k = max(1.0 + g * g - 2.0 * g * c, 1e-4); return (1.0 - g * g) / (12.566371 * k * sqrt(k)); }
// Drops send light on strongly forward, some back, the rest anywhere; flakes nearly evenly.
float rainPhase(float c) { return 0.5 * dropHg(c, 0.8) + 0.3 * dropHg(c, -0.2) + 0.2 / 12.566371; }
float snowPhase(float c) { return dropHg(c, 0.35); }
// The bow: drops send the sun back at 42 degrees from straight behind it, red outside; faint again at 51, the other way round. back: cosine of the angle from there.
vec3 bow(float back) {
    float a = degrees(acos(clamp(back, -1.0, 1.0)));
    vec3 first = (vec3(a) - vec3(42.2, 41.4, 40.6)) / 0.6, second = (vec3(a) - vec3(50.4, 51.5, 53.0)) / 0.9;
    return exp(-first * first) + 0.35 * exp(-second * second);
}
// The downpour's shafts: random lumps stretched upright, falling and leaning with the wind, about 1 on the mean. Read where the rain is (every cell of the near grid,
// every step of the march), never for a whole ray at once: read on balls round the eye they drew rings. p: x, z from the eye, y in the world; wide: how far apart
// the places lie where it is read (lumps finer than that fade out). Everything repeats every 1,024 blocks.
float rainCell(uvec3 c) {
    uint h = c.x * 0x8da6b343u ^ c.y * 0xd8163841u ^ c.z * 0xcb1ab31fu;
    h = (h ^ h >> 13u) * 0x85ebca6bu;
    return float(h >> 24u) / 255.0;
}
float rainLumps(vec3 u, uvec3 mask) {
    vec3 i = floor(u), f = u - i;
    f = f * f * (3.0 - 2.0 * f);
    uvec3 c = uvec3(ivec3(i));
    float a = mix(mix(rainCell(c & mask), rainCell(c + uvec3(1u, 0u, 0u) & mask), f.x), mix(rainCell(c + uvec3(0u, 0u, 1u) & mask), rainCell(c + uvec3(1u, 0u, 1u) & mask), f.x), f.z);
    float b = mix(mix(rainCell(c + uvec3(0u, 1u, 0u) & mask), rainCell(c + uvec3(1u, 1u, 0u) & mask), f.x), mix(rainCell(c + uvec3(0u, 1u, 1u) & mask), rainCell(c + 1u & mask), f.x), f.z);
    return mix(a, b, f.y);
}
float rainShafts(vec3 p, float wide) {
    vec3 q = vec3(p.x + fp.rainFall.x, p.y + fp.rainFall.y, p.z + fp.rainFall.z);
    q.xz += fp.rainAir.zw * (p.y - fp.eye.w);
    float n = 0.0;
    // hundreds of blocks: showers and gaps within one rain. Tens: shafts. A few: the pulses running down them
    float huge = 1.0 - smoothstep(96.0, 320.0, wide), mid = 1.0 - smoothstep(12.0, 40.0, wide), fine = 1.0 - smoothstep(2.0, 6.0, wide);
    // (means of 0.5 each, so the whole stays about 1)
    if (huge > 0.0) n += huge * (smoothstep(0.3, 0.7, rainLumps(vec3(q.x / 128.0, 0.0, q.z / 128.0), uvec3(7u, 0u, 7u))) - 0.5);          // hardened: curtains with gaps
    if (mid > 0.0) n += 0.8 * mid * (smoothstep(0.25, 0.75, rainLumps(q / vec3(32.0, 128.0, 32.0), uvec3(31u, 7u, 31u))) - 0.5);
    if (fine > 0.0) n += 0.9 * fine * (rainLumps(q / vec3(8.0, 32.0, 8.0), uvec3(127u, 31u, 127u)) - 0.5);
    float strong = (0.6 + 0.4 * min(fp.rainAir.x, 1.0)) * (1.0 - 0.7 * fp.rainAir.y);          // snow falls more evenly
    return clamp(1.0 + 1.2 * strong * n, 0.1, 2.4);
}
// How much one block takes t blocks off where so much mist falls (mistOf), without the shafts. Thinner far off, where one looks through far more of it; a
// thunderstorm's nine-fold counts in full close by and by its root far off, or nothing at all showed past a few hundred blocks.
float rainDensity(float amount, float t) {
    float far = smoothstep(24.0, 160.0, t);
    return mix(amount * RAIN_NEAR, min(amount, sqrt(amount)) * RAIN_FAR, far) * mix(1.0, 1.4, fp.rainAir.y);          // snow hides more than rain
}
// Rain sends back less of the light than cloud: its curtains stand darker than the clouds they hang from. Snow stays nearly as white.
float rainShade() { return mix(0.55, 0.9, fp.rainAir.y); }
// A curtain seen from far stands under its own cloud, and only as a darker shape does it show against the hazy horizon: lit as the air around, it was lost in it.
float curtainShade(float t) { return mix(1.0, 0.55, smoothstep(200.0, 1200.0, t) * (1.0 - fp.rainAir.y)); }          // snow stays bright
// A stroke of lightning is a lamp in the air (from: the place from the camera).
vec3 strikeLight(vec3 from) {
    if (fp.strike.w <= 0.0) return vec3(0.0);
    vec3 a = from - fp.strike.xyz;
    return vec3(0.7, 0.8, 1.0) * (fp.strike.w * 0.5 / (1.0 + dot(a, a) / (350.0 * 350.0)));
}
