// Scattering integration shared by the multiple scattering and sky view kernels (Hillaire 2020). The including kernel
// declares sampler2D transLut and msLut, and includes skycommon.glsl, before this file.
vec3 msLookup(float sunCos, float r) {
    vec2 uv = clamp(vec2(sunCos * 0.5 + 0.5, (r - BOTTOM) / (TOP - BOTTOM)), 0.0, 1.0);
    return texture(msLut, vec2(toSubUv(uv.x, 32.0), toSubUv(uv.y, 32.0))).rgb;
}

struct Scat { vec3 L; vec3 ms; };   // luminance per unit sun illuminance; multiple scattering transfer (Hillaire's "MultiScatAs1")

Scat integrateScattering(vec3 P0, vec3 D, vec3 sunDir, bool ground, int N, bool useMs) {
    Scat res;
    res.L = vec3(0.0);
    res.ms = vec3(0.0);
    float r0 = length(P0);
    if (r0 > TOP) {      // the eye is above all air (y = 6314 at the default scale): the way through it begins where the ray comes in
        float enter = raySphere(P0, D, TOP);
        if (enter < 0.0) return res;
        P0 += D * enter;
        P0 *= (TOP - 0.001) / length(P0);
    }
    float tBottom = raySphere(P0, D, BOTTOM), tTop = raySphere(P0, D, TOP), tMax;
    if (tBottom < 0.0) {
        if (tTop < 0.0) return res;
        tMax = tTop;
    } else {
        tMax = tBottom;
    }
    float cosT = dot(D, sunDir), mieP = miePhase(cosT, MIE_G), rayP = rayleighPhase(cosT), dt = tMax / float(N);
    vec3 thr = vec3(1.0);
    for (int i = 0; i < N; i++) {
        float t = tMax * (float(i) + 0.3) / float(N);
        vec3 P = P0 + t * D;
        float r = length(P);
        Med m = medium(r - BOTTOM);
        vec3 st = exp(-dt * m.ext), up = P / r;
        float sunCos = dot(up, sunDir);
        float shadow = raySphere(P + up * PLANET_OFFSET, sunDir, BOTTOM) >= 0.0 ? 0.0 : 1.0;
        vec3 ms = useMs ? msLookup(sunCos, r) : vec3(0.0);
        vec3 S = shadow * transmittanceTo(r, sunCos) * (m.scatM * mieP + m.scatR * rayP) + ms * m.scat;
        res.L += thr * (S - S * st) / max(m.ext, vec3(1e-9));
        res.ms += thr * (m.scat - m.scat * st) / m.ext;
        thr *= st;
    }
    if (ground && tBottom > 0.0) {
        vec3 P = P0 + tBottom * D;
        float r = length(P), sunCos = dot(P / r, sunDir);
        res.L += transmittanceTo(r, sunCos) * thr * clamp(sunCos, 0.0, 1.0) * GROUND_ALBEDO / PI;
    }
    return res;
}
