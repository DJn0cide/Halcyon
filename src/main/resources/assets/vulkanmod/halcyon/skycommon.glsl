// Atmosphere constants and mappings after Hillaire 2020 ("A Scalable and Production Ready Sky and Atmosphere Rendering
// Technique"). Everything here is in Earth kilometres: the world is scaled onto an Earth-like atmosphere by the host
// (SkyPass: one block is blockKm of these kilometres, set from the planet radius), so the published coefficients stay valid.
// The including shader declares sampler2D transLut first. Docs: docs/plans/M3/sky.md.
const float PI = 3.14159265358979;
#ifdef SMALL_PLANET
const float BOTTOM = 1590.0, TOP = 1690.0;      // earth.comp
#else
const float BOTTOM = 6360.0, TOP = 6460.0;
#endif
const vec3 RAY_SCAT = vec3(0.005802, 0.013558, 0.033100);   // per km at sea level
const float RAY_H = 8.0, MIE_H = 1.2;
const float MIE_SCAT = 0.003996, MIE_ABS = 0.000444, MIE_G = 0.8;     // 0.00444 is scattering and absorption together (dust sends on 90 % of the light)
const vec3 OZONE_ABS = vec3(0.000650, 0.001881, 0.000085);
const vec3 GROUND_ALBEDO = vec3(0.3);
const float PLANET_OFFSET = 0.01;

struct Med { vec3 scat; vec3 scatR; float scatM; vec3 ext; };

Med medium(float h) {
    float dr = exp(-h / RAY_H), dm = exp(-h / MIE_H), dO = max(0.0, 1.0 - abs(h - 25.0) / 15.0);
    Med m;
    m.scatR = RAY_SCAT * dr;
    m.scatM = MIE_SCAT * dm;
    m.scat = m.scatR + vec3(m.scatM);
    m.ext = m.scat + vec3(MIE_ABS * dm) + OZONE_ABS * dO;
    return m;
}

float rayleighPhase(float c) { return 3.0 / (16.0 * PI) * (1.0 + c * c); }
float miePhase(float c, float g) {   // Cornette-Shanks
    float k = 3.0 / (8.0 * PI) * (1.0 - g * g) / (2.0 + g * g);
    float a = 1.0 + g * g - 2.0 * g * c;
    return k * (1.0 + c * c) / (a * sqrt(a));
}

// Nearest non-negative hit of a sphere at the origin, or -1 (from inside: the exit).
float raySphere(vec3 o, vec3 d, float r) {
    float b = dot(o, d), c = dot(o, o) - r * r, disc = b * b - c;
    if (disc < 0.0) return -1.0;
    float s = sqrt(disc), t0 = -b - s, t1 = -b + s;
    return t0 >= 0.0 ? t0 : (t1 >= 0.0 ? t1 : -1.0);
}

float toSubUv(float u, float res) { return (u + 0.5 / res) * (res / (res + 1.0)); }
float fromSubUv(float u, float res) { return (u - 0.5 / res) * (res / (res - 1.0)); }

// ---- transmittance LUT (256 x 64): (view height, view zenith cosine) <-> uv
void transUvToParams(vec2 uv, out float r, out float mu) {
    float H = sqrt(TOP * TOP - BOTTOM * BOTTOM), rho = H * uv.y;
    r = sqrt(rho * rho + BOTTOM * BOTTOM);
    float dMin = TOP - r, dMax = rho + H, d = dMin + uv.x * (dMax - dMin);
    mu = d == 0.0 ? 1.0 : clamp((H * H - rho * rho - d * d) / (2.0 * r * d), -1.0, 1.0);
}
vec2 transParamsToUv(float r, float mu) {
    r = clamp(r, BOTTOM, TOP);
    float H = sqrt(TOP * TOP - BOTTOM * BOTTOM), rho = sqrt(max(0.0, r * r - BOTTOM * BOTTOM));
    float disc = r * r * (mu * mu - 1.0) + TOP * TOP;
    float d = max(0.0, -r * mu + sqrt(max(0.0, disc)));
    float dMin = TOP - r, dMax = rho + H;
    return vec2((d - dMin) / (dMax - dMin), rho / H);
}
vec3 transmittanceTo(float r, float mu) {
    if (r > TOP) {      // above all air: from where the ray comes into it, if it does
        float disc = TOP * TOP - r * r * (1.0 - mu * mu);
        if (mu >= 0.0 || disc <= 0.0) return vec3(1.0);
        mu = -sqrt(disc) / TOP;
        r = TOP;
    }
    return texture(transLut, transParamsToUv(r, mu)).rgb;
}

// ---- sky view LUT (192 x 108): (view zenith, angle between view and sun azimuth) <-> uv, dense at the horizon
const vec2 SKY_RES = vec2(192.0, 108.0);
void skyUvToParams(vec2 uv, float r, out float cosZ, out float lightViewCos) {
    uv = vec2(fromSubUv(uv.x, SKY_RES.x), fromSubUv(uv.y, SKY_RES.y));
    float vh = sqrt(r * r - BOTTOM * BOTTOM), beta = acos(vh / r), zh = PI - beta;
    if (uv.y < 0.5) {
        float c = 1.0 - 2.0 * uv.y; c = 1.0 - c * c;
        cosZ = cos(zh * c);
    } else {
        float c = uv.y * 2.0 - 1.0;
        cosZ = cos(zh + beta * c * c);
    }
    float c = uv.x * uv.x;
    lightViewCos = -(c * 2.0 - 1.0);
}
vec2 skyParamsToUv(float r, float cosZ, float lightViewCos) {
    float vh = sqrt(max(0.0, r * r - BOTTOM * BOTTOM)), beta = acos(clamp(vh / r, -1.0, 1.0)), zh = PI - beta;
    float ang = acos(clamp(cosZ, -1.0, 1.0));
    vec2 uv;
    if (ang < zh) {
        float c = 1.0 - ang / zh;
        uv.y = (1.0 - sqrt(max(0.0, c))) * 0.5;
    } else {
        float c = (ang - zh) / max(beta, 1e-6);
        uv.y = sqrt(clamp(c, 0.0, 1.0)) * 0.5 + 0.5;
    }
    uv.x = sqrt(clamp(-lightViewCos * 0.5 + 0.5, 0.0, 1.0));
    return vec2(toSubUv(uv.x, SKY_RES.x), toSubUv(uv.y, SKY_RES.y));
}
