// What shade.comp takes from the sky LUTs (docs/plans/M3/sky.md). The including shader declares SkyParams sky,
// sampler2D skyViewLut and transLut, and includes skycommon.glsl, before this file. All values are linear radiance in render units.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

// Atmosphere radiance seen along world direction d (a ray that leaves the world), from the camera's sky view LUT.
// Below the planet's horizon the table holds the air up to the ground; the ground itself is not in the world yet (far terrain,
// M7), so those directions show the horizon's haze, dimmed: a stand-in, not a model.
vec3 skyRadiance(vec3 d) {
    float r = sky.geo.x;
    float cosBeta = sqrt(max(0.0, r * r - BOTTOM * BOTTOM)) / r;
    float mu = d.y, scale = 1.0;
    if (mu < -cosBeta) { mu = -cosBeta; scale = 0.35; }
    vec2 hs = sky.sunDir.xz, hv = d.xz;
    float ls = length(hs), lv = length(hv);
    float lvc = (ls < 1e-4 || lv < 1e-4) ? 1.0 : clamp(dot(hs, hv) / (ls * lv), -1.0, 1.0);
    return texture(skyViewLut, skyParamsToUv(r, mu, lvc)).rgb * (sky.geo.y * scale);
}

// 1 when a direction with elevation sine mu is above the planet's horizon seen from the camera, else 0.
float aboveHorizon(float mu) {
    float r = sky.geo.x, cosBeta = sqrt(max(0.0, r * r - BOTTOM * BOTTOM)) / r;
    return mu > -cosBeta ? 1.0 : 0.0;
}

// The sun and the moon as directional lights: radiance of a surface facing them, already divided by pi (diffuse out =
// albedo * this * cos). Through the atmosphere's transmittance, so the sun reddens towards the horizon and fades below it.
vec3 sunLight() { return sky.geo.y / PI * transmittanceTo(sky.geo.x, sky.sunDir.y) * aboveHorizon(sky.sunDir.y); }
vec3 moonLight() { return sky.geo.y / PI * sky.moonDir.w * vec3(0.7, 0.82, 1.0) * transmittanceTo(sky.geo.x, sky.moonDir.y) * aboveHorizon(sky.moonDir.y); }

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

// Sun disc, moon disc and stars for a primary ray that leaves the world (not for lighting: that is sunLight / moonLight).
vec3 celestial(vec3 d, vec3 skyLum) {
    vec3 c = vec3(0.0);
    float angR = sky.sunDir.w, cosR = cos(angR);
    if (dot(d, sky.sunDir.xyz) > cosR) c += sunLight() * PI / (PI * angR * angR) * aboveHorizon(d.y);
    if (dot(d, sky.moonDir.xyz) > cosR) c += moonLight() * PI / (PI * angR * angR) * 0.15 * aboveHorizon(d.y);
    // stars: fixed on the sphere that turns with the sun (rotation about the east-west axis by the sun's angle)
    float a = sky.misc.x, ca = cos(a), sa = sin(a);
    vec3 s = vec3(d.x * ca + d.y * sa, -d.x * sa + d.y * ca, d.z) * 90.0;
    vec3 cell = floor(s), f = fract(s) - 0.5;
    float h = hash13(cell);
    // Few are bright and many faint, as in the real sky: P(brighter than b) goes like b^-1.25. What the eye can make out depends on how far it is used to the dark
    // (misc.z, exposure.comp): beside a lamp none, after some seconds of darkness the brightest, then more and more.
    float b = step(0.96, h) * min(0.08 * pow(max(hash13(cell + 7.0), 1e-4), -0.8), 1.0), least = exp2(-6.0 * sky.misc.z);
    float star = max(b - least * 1.02, 0.0) * smoothstep(0.14, 0.0, length(f));
    float dark = clamp(1.0 - lum(skyLum) * 60.0, 0.0, 1.0);
    c += vec3(0.9, 0.95, 1.0) * star * sky.misc.y * dark * aboveHorizon(d.y);
    return c;
}
