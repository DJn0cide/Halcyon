// What shade.comp takes from the sky LUTs (docs/plans/M3/sky.md). The including shader declares SkyParams sky,
// sampler2D skyViewLut and transLut, and includes skycommon.glsl, before this file. All values are linear radiance in render units.

// A world without air: the End hangs in space, the Nether has nothing around it at all (SkyPass.Around; its sun, moon and stars are 0).
bool space() { return sky.geo.x > 1e5; }
vec3 throughAir(float r, float mu) { return space() ? vec3(1.0) : transmittanceTo(r, mu); }

// The planet below the End (earth.comp, EarthPass.java): its picture lies where the tables of the sky would, for there is no air. sky.misc.z: how much of it is there (0: none, and in the Nether).
const float EARTH_HALF = 1.3264502, EARTH_LIMB = -0.4226183;      // half the picture's angle; the sine under which the planet hides what is behind it
const float EARTH_SOFT = 7.0;       // the small copy that light from everywhere is taken from, some six degrees a place
vec3 earthAt(vec3 d, float lod) {
    if (sky.misc.z <= 0.0 || d.y > -0.2) return vec3(0.0);
    float flat_ = length(d.xz);
    return textureLod(skyViewLut, 0.5 + d.xz * (atan(flat_, -d.y) / (max(flat_, 1e-6) * 2.0 * EARTH_HALF)), lod).rgb * (sky.geo.y * sky.misc.z);
}

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

// Atmosphere radiance seen along world direction d (a ray that leaves the world), from the camera's sky view LUT.
// Below the planet's horizon the table holds the air up to the ground; the ground itself is not in the world yet (far terrain,
// M7), so those directions show the horizon's haze, dimmed: a stand-in, not a model.
// The image holds two tables for the sun: the sky from the eye and, when the eye is above LIGHT_TOP (sky.geo.w = 1), the sky from there; at night (sky.misc.z = 1) the same two for
// the moon. sky.misc: x light left in an eclipse, y strength of starlight (radiance per cd/m2), z above, w brightness of the moon's disc. What lies on the ground is lit
// by the ground's sky, or from high up all land would be lit as if it hung in space (black sky, white sun).
const float LIGHT_TOP = BOTTOM + 8.0;     // 500 blocks up at the default scale; SkyPass.java has it, too
vec3 skyTable(float r, float mu, vec2 hs, vec2 hv, float table) {
    float ls = length(hs), lv = length(hv);
    float lvc = (ls < 1e-4 || lv < 1e-4) ? 1.0 : clamp(dot(hs, hv) / (ls * lv), -1.0, 1.0);
    vec2 uv = skyParamsToUv(r, mu, lvc);
    return texture(skyViewLut, vec2(uv.x, (uv.y + table) * 0.25)).rgb;
}
const vec3 MOON_TINT = vec3(0.7, 0.82, 1.0);
vec3 skyOf(vec3 d, float r, float table) {
    if (space()) return vec3(0.0);
    float cosBeta = sqrt(max(0.0, r * r - BOTTOM * BOTTOM)) / r;
    float mu = d.y, scale = 1.0;
    if (mu < -cosBeta) { mu = -cosBeta; scale = 0.35; }
    vec3 L = skyTable(r, mu, sky.sunDir.xz, d.xz, table);
    if (sky.misc.z != 0.0) L += skyTable(r, mu, sky.moonDir.xz, d.xz, table + 2.0) * MOON_TINT * sky.moonDir.w;
    // an eclipse of the sun: day goes on beyond the shadow, all around the horizon
    if (sky.misc.x < 0.02 && sky.misc.x > 0.0) L += vec3(1.0, 0.42, 0.16) * (0.35 * (1.0 - smoothstep(0.004, 0.02, sky.misc.x)) * exp(-9.0 * max(mu, 0.0)));
    return L * (sky.geo.y * scale);
}
// The air's own faint glow at night (2.5e-4 cd/m2), and what reaches the land of it and of all the stars, some thirty times stronger than real, or the land would be wholly black without a moon: about 2 of 255 on grass
const vec3 AIRGLOW = vec3(2.2e-4, 2.5e-4, 2.7e-4), STARLIGHT = vec3(7.2e-3, 8.4e-3, 10.4e-3);
vec3 skyRadiance(vec3 d) { return space() ? earthAt(d, 0.0) : skyOf(d, sky.geo.x, 0.0) + (sky.geo.x < TOP ? AIRGLOW * sky.misc.y : vec3(0.0)); }      // from the eye
vec3 skyLight(vec3 d) { return space() ? earthAt(d, EARTH_SOFT) + STARLIGHT * sky.misc.y : skyOf(d, min(sky.geo.x, LIGHT_TOP), sky.geo.w) + STARLIGHT * sky.misc.y; }        // from the land

// 1 when a direction with elevation sine mu is above the planet's horizon seen from the camera, else 0.
float aboveHorizon(float mu, float r) {
    if (space()) return sky.misc.z > 0.0 && mu < EARTH_LIMB ? 0.0 : 1.0;
    float cosBeta = sqrt(max(0.0, r * r - BOTTOM * BOTTOM)) / r;
    return mu > -cosBeta ? 1.0 : 0.0;
}

float aboveHorizon(float mu) { return aboveHorizon(mu, sky.geo.x); }

// The sun and the moon as directional lights: radiance of a surface facing them, already divided by pi (diffuse out =
// albedo * this * cos). Through the atmosphere's transmittance, so the sun reddens towards the horizon and fades below it.
vec3 sunAt(float r) { return sky.geo.y / PI * throughAir(r, sky.sunDir.y) * aboveHorizon(sky.sunDir.y, r); }
vec3 moonAt(float r) { return sky.geo.y / PI * sky.moonDir.w * MOON_TINT * throughAir(r, sky.moonDir.y) * aboveHorizon(sky.moonDir.y, r); }
vec3 sunLight() { return sunAt(min(sky.geo.x, LIGHT_TOP)); }        // on the land
vec3 moonLight() { return moonAt(min(sky.geo.x, LIGHT_TOP)); }

// Blocks along d until the air gets thicker (40 km up): the tables of far land's haze spend none of their steps on the empty way before it. 0 from below that.
float airStart(vec3 d) {
    const float THICK = BOTTOM + 40.0;
    return sky.geo.x <= THICK ? 0.0 : max(raySphere(vec3(0.0, sky.geo.x, 0.0), d, THICK), 0.0) / sky.geo.z;
}
