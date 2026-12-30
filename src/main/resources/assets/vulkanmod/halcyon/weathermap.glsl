// Numbers of the weather at a place, from the three squares of points (HazeAir.java). g: which four: 0 haze and fog in hollows, 1 to 5 the clouds' (CloudModel.java), 2.w steam over water, 6 what is in the water, 7 the wind along x and z and how unsteady it is.
// The including shader has farparams.glsl and declares weather0 and weather1. p: from the eye.
vec4 weatherOf(sampler2D of, int first, vec2 p, int g) {
    vec2 size = vec2(192.0, 512.0);
    for (int i = 0; i < 3; i++) {
        vec4 q = fp.weather[first + i];
        vec2 at = (p + q.xy) * q.z;
        float e = max(abs(at.x - 32.0), abs(at.y - 32.0));
        if (i < 2 && e > 28.0) continue;
        vec4 v = textureLod(of, (clamp(at, 0.0, 63.0) + 0.5 + vec2(float(i) * 64.0, float(g) * 64.0)) / size, 0.0);
        if (i == 2 || e <= 24.0) return v;
        vec4 n = fp.weather[first + i + 1];
        return mix(v, textureLod(of, (clamp((p + n.xy) * n.z, 0.0, 63.0) + 0.5 + vec2(float(i + 1) * 64.0, float(g) * 64.0)) / size, 0.0), smoothstep(24.0, 28.0, e));
    }
    return vec4(0.0);
}
vec4 weatherAt(vec2 p, int g) { return mix(weatherOf(weather0, 0, p, g), weatherOf(weather1, 3, p, g), fp.weatherOn.x); }
