// Rain and snow as stuff in the air (docs/plans/V2/rain.md): how much close by, and where drops and flakes send light. For near_air.comp and the curtains of cloudmarch.glsl.
// Include after farparams.glsl and the push constants that hold fp.
const float RAIN_NEAR = 0.002, RAIN_FAR = 0.0008;          // 1 / block in heavy rain (0.7), close by and far off
// How much mist an intensity of rain or snow (0 to 1) makes: hardly any from a drizzle, twice a heavy rain's from a downpour. RainPass.mistOf too.
float mistOf(float rain) { float s = max(rain - 0.05, 0.0) / 0.65; return s * s; }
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
// The sheets of a downpour: tall swathes that travel with the wind, with pulses running down them. p: from the eye, y in the world. 1 on the mean, near 0 between two sheets.
// Looked up at one place for a whole stretch of a ray (near_air.comp): summed along the way they would even out to nothing.
float rainCurtain(vec3 p) {
    const float K = 6.28318530718 / 1024.0;          // everything repeats every 1,024 blocks: whole numbers below
    vec2 q = (p.xz + fp.rainFall.xz + fp.rainAir.zw * (p.y - fp.eye.w)) * K;
    float h = (p.y + fp.rainFall.y) * K;
    float n = 0.65 * sin(q.x * 61.0 + q.y * 23.0 + 1.9 * sin(q.y * 47.0 + h * 17.0)) + 0.35 * sin(q.y * 97.0 - q.x * 41.0 + 1.3 * sin(q.x * 79.0 - h * 29.0));
    n = n * 0.75 + 0.45 * sin(h * 53.0 + 2.0 * sin(q.x * 37.0 - q.y * 19.0)) * (0.5 + 0.5 * n);          // the pulses, mostly inside the sheets
    float strong = (0.6 + 0.4 * min(fp.rainAir.x, 1.0)) * (1.0 - 0.8 * fp.rainAir.y);          // flakes fall in no sheets
    return clamp(1.0 + 0.9 * n * strong, 0.2, 1.9);
}
// How much one block takes at a place (from the eye, y in the world) t blocks off, without the sheets.
float rainDensity(vec3 v, float t) {
    float dens = fp.rainAir.x * mix(RAIN_NEAR, RAIN_FAR, smoothstep(32.0, 256.0, t));
    if (fp.cloudLife.w > 0.0) dens *= 1.0 - smoothstep(fp.cloudSpan.x - 40.0, fp.cloudSpan.x + 60.0, v.y);
    return dens * mix(1.0, 1.4, fp.rainAir.y);          // snow hides more than rain
}
// A stroke of lightning is a lamp in the air (from: the place from the camera).
vec3 strikeLight(vec3 from) {
    if (fp.strike.w <= 0.0) return vec3(0.0);
    vec3 a = from - fp.strike.xyz;
    return vec3(0.7, 0.8, 1.0) * (fp.strike.w * 0.5 / (1.0 + dot(a, a) / (350.0 * 350.0)));
}
