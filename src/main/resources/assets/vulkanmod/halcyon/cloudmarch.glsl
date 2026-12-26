// The clouds along a ray (docs/plans/V2/clouds.md, whole-sky.md): for the picture (cloud_march.comp) and for the whole sky around (sky_picture.comp). The including shader has the clouds'
// images, skylookup.glsl, airgrid.glsl, hazeshadow.glsl and veil.glsl, and says bySun, own and smooth_ (CloudPass.java).
const float GROUND = 0.25, REACH = 60000.0, NEAR_LIGHT = 52.0, LAYERS = 32.0;
const float DEEP = 0.1;     // with less than this left to come through, the samples behind send what the last lit one did: together they are no more than a tenth of the picture there

float gEyeY, gWide, gFrom = 0.0;   // the height the rays begin at, how wide one is a block away, how far off the first cloud is looked for
float height(float t, vec3 d, float flat_) { return gEyeY + t * (d.y + fp.bend.x * flat_ * t); }
// Where the ray is at a height: the first and the second time, -1 for never.
vec2 meets(float Y, vec3 d, float flat_) {
    float a = max(fp.bend.x * flat_, 1e-12), b = d.y, c = gEyeY - Y;
    float disc = b * b - 4.0 * a * c;
    if (disc < 0.0) return vec2(-1.0);
    float s = sqrt(disc);
    if (c < 0.0) return vec2(b >= 0.0 ? -2.0 * c / (b + s) : (s - b) / (2.0 * a), -1.0);          // from below: once
    return b < 0.0 ? vec2(2.0 * c / (s - b), (s - b) / (2.0 * a)) : vec2(-1.0);
}
float hg(float c, float g) { float k = max(1.0 + g * g - 2.0 * g * c, 1e-4); return (1.0 - g * g) / (4.0 * PI * k * sqrt(k)); }
float noiseOf(ivec2 p, int f) {            // interleaved gradient noise; a pixel's own values in time are spread as evenly as can be
    return fract(52.9829189 * fract(dot(vec2(p), vec2(0.06711056, 0.00583715))) + 0.618034 * float(f & 1023));
}

// The sun or the moon where a cloud is, before the clouds: the higher and the nearer to where it set, the longer it shines. The planet's own shadow climbs up through them.
vec3 lightAt(vec3 l, vec3 full, vec3 at) {
    float h = max(at.y - 63.0, 0.0) * sky.geo.z, r = BOTTOM + h, mu = l.y + 2.0 * fp.bend.x * dot(at.xz, l.xz), dip = sqrt(h * (2.0 * BOTTOM + h)) / r;
    return full * throughAir(r, mu) * smoothstep(-0.005, 0.005, mu + dip);
}
// What a place in a cloud sends on of it. before: cloud on the way there; x, y the share for the two orders of scattering (hg).
float answer(float before, vec2 phase, float up, float inst, float column) {
    float direct = phase.x * exp(-before) + phase.y * 0.55 * exp(-before * 0.22);
    // what has been scattered so often that it comes from everywhere: thick cloud keeps it (its top is white), and it dies away slowly on the way through
    float white = 1.0 - 1.0 / (1.0 + 0.11 * column);
    float meets_ = mix(0.25 + 0.75 * max(up, 0.0), 0.8, smoothstep(0.05, 0.4, inst));        // a low sun grazes a layer, but shines full on the side of a heap
    return direct + meets_ / PI * white / (1.0 + 0.07 * before);
}
vec2 phases(float c) { return vec2(mix(hg(c, 0.8), hg(c, -0.25), 0.3), mix(hg(c, 0.35), hg(c, -0.1), 0.4)); }

// Of the ray and the light, set by cloudSetup.
vec3 gToLight, gUp, gSides, gGround, gFullS, gFullM;
vec2 gPhaseS, gPhaseM, gCos;
float gOwn, gLow, gHigh, gLayer, gApart;
float gFoot = MIDDLE_FOOT;         // of the middle layer, for the ray
float gSunHere = 1.0;               // the share of the sun or the moon that trees and houses let through (near_air.comp)
bool gWithSun, gWithMoon, gTableSun, gLongWay;
int gLooks, gMore;
vec3 veilShine(vec3 at, float before, float half_, vec2 phaseS, vec2 phaseM, vec3 ringS, vec3 ringM, float inst, float column) {
    vec3 S = sky.sunDir.xyz, M = sky.moonDir.xyz, sum = vec3(0.0);
    float land = shadowed(at.xz, at.y) * gSunHere;
    bool tableSun = lum(sunLight()) >= lum(moonLight());
    if (S.y > -0.35) sum += lightAt(S, vec3(sky.geo.y), at) * (answer(bySun != 0 ? before : half_, phaseS, S.y, inst, column) + ringS) * (tableSun ? land : 1.0);
    if (bySun == 0 || sky.misc.z != 0.0) sum += lightAt(M, sky.geo.y * sky.moonDir.w * MOON_TINT, at) * (answer(bySun == 0 ? before : half_, phaseM, M.y, inst, column) + ringM) * (tableSun ? 1.0 : land);
    return sum;
}
// Light passing ice at 22 degrees and a little more is what most crystals send: a ring, red inside.
vec3 ring(float c) {
    vec3 a = vec3(acos(clamp(c, -1.0, 1.0))) - vec3(0.375, 0.380, 0.386);
    return 0.1 * smoothstep(vec3(-0.012), vec3(0.03), a) * exp(-14.0 * max(a, vec3(0.0)));
}
vec4 highLayer(vec3 d, float flat_, float land, out float t) {
    t = meets(HIGH_AT, d, flat_).x;
    if (t <= 0.0 || t >= min(land, REACH)) { t = REACH; return vec4(0, 0, 0, 1); }
    vec2 p = d.xz * t;
    float slope_ = max(abs(d.y + 2.0 * fp.bend.x * flat_ * t), 0.03), tau = highCloud(p, veilAt(p), 1.1 * t * gWide / sqrt(slope_));
    if (tau < 1e-3) return vec4(0, 0, 0, 1);
    tau *= 1.15 / (slope_ + 0.15) * (1.0 - smoothstep(0.8 * REACH, REACH, t));
    vec2 phaseS = vec2(mix(hg(gCos.x, 0.82), hg(gCos.x, -0.05), 0.5), 0.09), phaseM = vec2(mix(hg(gCos.y, 0.82), hg(gCos.y, -0.05), 0.5), 0.09);
    vec3 at = vec3(p.x, HIGH_AT, p.y);
    float half_ = 0.5 * min(tau, 3.0), thin = exp(-0.5 * tau);
    vec3 light = veilShine(at, half_, half_, phaseS, phaseM, ring(gCos.x) * thin, ring(gCos.y) * thin, 0.0, 2.0 * tau) + 0.55 * gUp + 0.3 * gSides + 0.6 * gGround;
    float pass = exp(-tau);
    return vec4(light * (1.0 - pass), pass);
}
// What a place in the middle layer sends on. full: how high it reaches there, above: cloud over all of the layer.
float middleAbove(vec2 p, float top) { return gOwn > 0.0 ? cloudAbove(vec3(p.x, top, p.y) + gToLight * (1.5 * gLayer / gToLight.y)) : 0.0; }
// Around towers and under rain it is as grey below as they are (deep): there is far more cloud over it than the layer itself.
vec3 middleSends(vec3 at, vec4 c, float h, float full, float dens, float wide, float above) {
    // toward the light: what lies over it here and a little way on
    vec2 aside = gToLight.xz / max(gToLight.y, 0.2) * 45.0;
    aside *= min(1.0, 90.0 / max(length(aside), 1.0));
    float there = c.y > 0.05 ? middleCloud(middleStrength(at.xz + aside, c, wide), c.y, min(h + 0.35 * full, 0.9 * full)) : dens, deep = 22.0 * smoothstep(1.5, 3.0, c.x) * max(full - h, 0.0), before = deep + 0.5 * max(full - h, 0.0) * (dens + there) * min(fp.cloudSun.w, 5.0);
    return veilShine(at, above + before, 0.6 * dens, gPhaseS, gPhaseM, vec3(0.0), vec3(0.0), 0.35 * c.y, 1.6 * dens)
         + gUp * (0.8 / (1.0 + 0.11 * (dens * (1.0 - h) + deep))) + gSides * (0.3 + 0.3 * h) + gGround * (1.0 - 0.5 * h);
}
// Where a ray is in the middle layer: from x to y blocks (y not beyond x: nowhere). full: how high the layer reaches there.
vec2 middleWay(vec3 d, float flat_, float land, out float full) {
    vec2 foot = meets(MIDDLE_FOOT, d, flat_);
    vec4 c = veilAt(d.xz * clamp(foot.x, 0.0, REACH));
    full = min(middleTop(c.y) + 0.08, 1.0);
    gFoot = MIDDLE_FOOT + middleLift(d.xz * clamp(foot.x, 0.0, REACH), c, clamp(foot.x, 0.0, REACH) * gWide / sqrt(max(abs(d.y), 0.03)), d.y);
    foot = meets(gFoot, d, flat_);
    float TOP = gFoot + MIDDLE_THICK * full;          // no looks wasted above the puffs
    vec2 top = meets(TOP, d, flat_);
    float a, b;
    if (gEyeY < gFoot) { a = foot.x; b = top.x; }
    else if (gEyeY < TOP) { a = 0.0; b = foot.x > 0.0 ? foot.x : top.x; }
    else { a = top.x; b = foot.x > 0.0 ? foot.x : top.y; }
    b = min(b, min(land, REACH));
    return a < 0.0 ? vec2(0.0) : vec2(max(a, gFrom), min(b, max(a, gFrom) + 4000.0));          // along the layer: what lies beyond is behind enough of it
}
// A piece of that way.
vec4 middleLayer(vec3 d, float flat_, float a, float b, float full, float jitter, out float t) {
    float TOP = gFoot + MIDDLE_THICK * full;
    t = REACH;
    if (b <= a) return vec4(0, 0, 0, 1);
    vec4 c = veilAt(d.xz * a);
    int looks = clamp(int((b - a) / 8.0), 6, gEyeY > gFoot - 60.0 && gEyeY < TOP + 60.0 ? 28 : 16);      // fewer show the grain of their places as dots
    float light = 1.0, mean = 0.0, weight = 0.0, fade = 1.0 - smoothstep(0.8 * REACH, REACH, a), above = -1.0;
    vec3 sum = vec3(0.0), sends = vec3(0.0);
    for (int i = 0; i < looks; i++) {
        float s = a + (b - a) * (float(i) + 0.25 + 0.5 * jitter) / float(looks), dt = (b - a) / float(looks);
        vec3 at = vec3(d.x * s, height(s, d, flat_), d.z * s);
        float h = (at.y - gFoot) / MIDDLE_THICK, wide = max(0.7 * s * gWide / sqrt(max(abs(d.y), 0.03)), 0.02 * dt);
        if (i == 0 || looks > 16) c = veilAt(at.xz);
        float strong = middleStrength(at.xz, c, wide), dens = middleCloud(strong, c.y, h) * middleRags(c, strong - c.x, h);
        if (dens <= 0.002) continue;
        if (above < 0.0) above = middleAbove(at.xz, TOP);
        float pass = exp(-dens * fade * dt / MIDDLE_THICK), w = light * (1.0 - pass);
        if (light >= DEEP || weight == 0.0) sends = middleSends(at, c, h, full, dens, wide, above);
        sum += w * sends;
        mean += w * s;
        weight += w;
        light *= pass;
        if (light < 0.01) { light = 0.0; break; }
    }
    if (weight > 0.0) t = mean / weight;
    return vec4(sum, light);
}

// The light on all clouds of a ray, once.
void cloudSetup(vec3 d) {
    gLow = fp.cloudSpan.x; gHigh = fp.cloudSpan.z; gOwn = own;
    // both may shine on clouds at once: the sun on the high ones when the moon has the land already
    vec3 S = sky.sunDir.xyz, M = sky.moonDir.xyz;
    gFullS = vec3(sky.geo.y); gFullM = sky.geo.y * sky.moonDir.w * MOON_TINT;
    gWithSun = S.y > -0.35; gWithMoon = bySun == 0 || sky.misc.z != 0.0; gTableSun = lum(sunLight()) >= lum(moonLight());      // the last: which of them the land's shadows are of (far_sun.comp)
    gCos = vec2(dot(d, S), dot(d, M));
    gPhaseS = phases(gCos.x); gPhaseM = phases(gCos.y);
    vec3 up = texelFetch(air, ivec3(0, 0, AIR_SIDES), 0).rgb, sides = vec3(0.0);
    for (int i = 2; i < 6; i++) sides += 0.25 * texelFetch(air, ivec3(i, 0, AIR_SIDES), 0).rgb;
    vec3 foot_ = vec3(0.0, gLow, 0.0);
    gGround = 0.5 * GROUND * ((lightAt(S, gFullS, foot_) * max(S.y, 0.0) + (gWithMoon ? lightAt(M, gFullM, foot_) * max(M.y, 0.0) : vec3(0.0))) / PI + up);          // the lower half of all that send
    // toward the light: a few places on the way to the next height the volume of light keeps, and exactly there the volume. Between two heights it would draw stripes: at sunset they lie 700 blocks apart.
    // With a low sun the way goes on to the height after it, and the first one counts less and less as it comes near: a jump from one to the next is a stripe, too
    gLayer = 1.0 / (fp.cloudSpan.y * LAYERS); gApart = gLayer * fp.cloudSun.w;
    // light that has been about in a cloud for long has mixed with the sun's: greyer than the sky it came from
    gUp = mix(up, vec3(dot(up, vec3(0.2126, 0.7152, 0.0722))), 0.55);
    gSides = mix(sides, vec3(dot(sides, vec3(0.2126, 0.7152, 0.0722))), 0.55);
    gToLight = vec3(fp.cloudSun.x, 1.0, fp.cloudSun.y) / fp.cloudSun.w;
    gLongWay = smooth_ != 0 && gApart > 250.0;
    gMore = gApart < 600.0 ? 2 : 3;
    gLooks = gApart < 70.0 ? 2 : gApart < 250.0 ? 3 : gApart < 600.0 ? 4 : 5;
}
// What a place in a low cloud sends on of the light that falls on it. Right after cloudDensity (cloudHead). spot: 0 to 1, where the looks toward the light stand.
vec3 cloudSends(vec3 at, CloudPlace p, float spot) {
    float hollow = 0.6 + 0.4 * smoothstep(-0.45, 0.35, cloudHead);          // less of everything finds its way in between the heads
    vec2 foot0 = cloudFoot(at);
    float column = cloudRead(cloudMapA, foot0, vec2(min(cloudLevel(foot0).x + 1.0, 2.0), 0.0)).w;        // of the next coarser map: pixel by pixel it drew streaks down the sides of towers
    float in_ = clamp((at.y - p.base) / p.thick, 0.0, 1.0), before = 0.5 * column;
    if (gOwn > 0.0 && !gLongWay) {
        // The volume between the two heights it keeps before and behind a place on the way, along the light: both are right, and between them it grows evenly. With one of them alone the sides of towers had bands
        float way = min(NEAR_LIGHT + 0.5 * min(gApart, 250.0), max(gHigh - at.y, 0.0) * fp.cloudSun.w), done = 0.0, first = 0.0;
        for (int j = 0; j < gLooks; j++) {
            float to = float((j + 1) * (j + 1)) / float(gLooks * gLooks);
            vec3 q = at + gToLight * (way * mix(done, to, spot));
            CloudPlace o = p;
            vec2 foot = cloudFoot(q);
            o.s = cloudRead(cloudMapA, foot, cloudLevel(foot)).x;
            first += cloudDensity(q, o, 0.0) * way * (to - done);
            done = to;
        }
        vec3 end = at + gToLight * way;
        float place = (end.y - gLow) / gLayer - 0.5, under = floor(place);
        vec3 lower = end + gToLight * ((gLow + (under + 0.5) * gLayer - end.y) * fp.cloudSun.w);
        before = mix(before, first + mix(cloudAbove(lower), cloudAbove(lower + gToLight * gApart), place - under), gOwn);
    } else if (gOwn > 0.0) {
        float next = ceil((at.y + NEAR_LIGHT / fp.cloudSun.w - gLow) / gLayer - 0.5), way = (min(gLow + (next + 0.5) * gLayer, gHigh) - at.y) * fp.cloudSun.w, done = 0.0, first = 0.0, last;
        for (int j = 0; j < gLooks; j++) {
            float to = float((j + 1) * (j + 1)) / float(gLooks * gLooks);
            vec3 q = at + gToLight * (way * mix(done, to, spot));
            CloudPlace o = p;
            o = cloudPlace(q);          // far off: what grows there is of another kind and size
            first += cloudDensity(q, o, 0.0) * way * (to - done);
            done = to;
        }
        last = cloudAbove(at + gToLight * way);
        float share = clamp((way - NEAR_LIGHT) / gApart, 0.0, 1.0);
        if (share < 0.999) {
            float way2 = max(way, min(way + gApart, (gHigh - at.y) * fp.cloudSun.w)), beyond = 0.0;
            for (int j = 0; j < gMore; j++) {
                vec3 q = at + gToLight * mix(way, way2, (float(j) + spot) / float(gMore));
                beyond += cloudDensity(q, cloudPlace(q), 0.0) * (way2 - way) / float(gMore);
            }
            last = mix(beyond + cloudAbove(at + gToLight * way2), last, share);
        }
        before = mix(before, first + last, gOwn);
    }
    float land_ = shadowed(at.xz, at.y) * gSunHere;
    vec3 shine = vec3(0.0);
    if (gWithSun) shine += lightAt(sky.sunDir.xyz, gFullS, at) * (answer(bySun != 0 ? before : 0.5 * column, gPhaseS, sky.sunDir.y, p.inst, column) * (gTableSun ? land_ : 1.0));
    if (gWithMoon) shine += lightAt(sky.moonDir.xyz, gFullM, at) * (answer(bySun == 0 ? before : 0.5 * column, gPhaseM, sky.moonDir.y, p.inst, column) * (gTableSun ? 1.0 : land_));
    // the sky from above through what lies over it, and what the land sends back up
    vec3 around = (gUp * (0.8 / (1.0 + 0.11 * column * (1.0 - in_))) + gSides * (0.3 + 0.3 * in_)) * hollow + gGround * (1.0 - 0.5 * in_);
    return shine * (0.4 + 0.6 * hollow) + around;
}

// The rain of a place (x, z from the eye, y in the world) as the cloud map has it: how much mist it makes (mistOf), none above its cloud's foot. column: the cloud over it.
float rainOf(vec3 at, out float column) {
    vec2 p = at.xz + fp.cloudLean.xy * max(fp.cloudSpan.x - at.y, 0.0), l = cloudLevel(p);          // what falls stays behind its cloud
    vec4 a = cloudRead(cloudMapA, p, l);
    column = a.w;
    if (a.x < 0.15) return 0.0;
    float under = smoothstep(a.y + 40.0, a.y - 60.0, at.y);
    if (under <= 0.0) return 0.0;
    float rain = cloudRead(cloudMapB, p, l).z;
    return mix(mistOf(rain), curtainOf(rain), smoothstep(200.0, 1200.0, length(at.xz))) * smoothstep(0.15, 0.45, a.x) * under;          // near: the near grid's mist
}
// The sky's light from all sides on rain at a height: fogAround of fog.glsl, so that the near grid and the march light the same rain alike.
vec3 rainAround(float y, vec3 full, float sine) {
    vec3 up = texelFetch(air, ivec3(0, 0, AIR_SIDES), 0).rgb;
    if (fp.cloudLife.w > 0.0) up = mix(up, texelFetch(air, ivec3(8, 0, AIR_SIDES), 0).rgb, 1.0 - smoothstep(0.0, 1.0, (y - fp.cloudGrey.z) * fp.cloudGrey.w));
    return 0.5 * up + 0.1 * (up + full * max(sine, 0.0));
}
// Rain and fog lie in the same air as the clouds, and the same ray takes them, in depth order (docs/plans/V2/clouds.md: one march). They are smooth, so they have longer steps of
// their own, taken as far as the ray has come whenever something of the clouds is added. gSoftAt, gSoftTo: how far they are taken and how far they go.
const float SOFT_FROM = 64.0, SOFT_TO = 16000.0;          // rain without the near grid begins here: close by it is the falling drops
float gSoftAt, gSoftTo, gSoftJitter;
bool gGrid;          // the near grid holds the first 256 blocks (near_air.comp)
void softSetup(vec3 d, float flat_, float land, float jitter) {
    gGrid = fp.fogWaves.z > 0.5;
    gSoftJitter = jitter;
    float grid = gGrid ? 256.0 : 0.0, from = 1e9, to = 0.0;
    if (fp.veilOn.w > 0.0) {          // rain: below the highest feet there is rain under
        float roof = fp.cloudSpan.x + 300.0;
        vec2 up = meets(roof, d, flat_);
        if (gEyeY < roof) { from = max(grid, SOFT_FROM); to = up.x > 0.0 ? up.x : SOFT_TO; }
        else if (up.x > 0.0) { from = up.x; to = up.y > 0.0 ? up.y : SOFT_TO; }          // from above: only what looks down into it
    }
#ifdef FOG_IN_MARCH
    if (fp.fogAt.z > 0.0) {          // fog: under the highest of its tops, as far as its map reaches
        vec2 f = meets(fp.fogAt.w, d, flat_);
        float a = grid, b = 0.0;
        if (gEyeY < fp.fogAt.w) b = f.x > 0.0 ? f.x : SOFT_TO;
        else if (f.x > 0.0) { a = max(f.x, grid); b = f.y > 0.0 ? f.y : SOFT_TO; }
        b = min(b, 0.49 / (fp.fogAt.z * sqrt(max(flat_, 1e-6))));
        if (b > a) { from = min(from, a); to = max(to, b); }
    }
#endif
    from = max(from, grid);
    to = min(min(to, land), SOFT_TO);
    gSoftAt = from;
    gSoftTo = to > from ? to : 0.0;
}
// Every piece whose middle lies before t: its rain (the shafts, the near grid's look) and its fog, lit by the sun or the moon as far as clouds and mountains let it through
// and by the sky around, added behind what the ray has so far. Lightning is laid over all of it later (cloud_lay.comp).
void softUpTo(float t, vec3 d, float flat_, inout vec3 sum, inout float light, inout vec2 mean, inout float begins) {
    if (gSoftAt >= gSoftTo) return;
    vec3 toLight = gTableSun ? sky.sunDir.xyz : sky.moonDir.xyz, full = gTableSun ? sunLight() : moonLight();
    float cosL = dot(d, toLight), snow = fp.rainAir.y;
    vec3 drops = toLight.y > -0.02 ? full * (PI * mix(rainPhase(cosL), snowPhase(cosL), snow) + 0.22 * (1.0 - snow) * bow(-cosL)) : vec3(0.0);
    while (gSoftAt < gSoftTo && light > 0.0) {
        float piece = max(gGrid ? 32.0 : 8.0 + 0.1 * gSoftAt, 0.14 * gSoftAt);
        if (gSoftAt + 0.5 * piece >= t) return;          // the rest lies behind what is added now
        float from = gSoftAt, part = min(gSoftTo - from, piece), s = from + part * (0.25 + 0.5 * gSoftJitter);
        gSoftAt += piece;
        vec3 at = vec3(d.x * s, height(s, d, flat_), d.z * s);
        float column, amount = fp.veilOn.w > 0.0 ? rainOf(at, column) : 0.0, rain = 0.0, fog = 0.0;
        if (amount > 0.0) rain = rainDensity(amount, s) * rainShafts(at, piece) * part * (gGrid ? 1.0 : smoothstep(SOFT_FROM, 4.0 * SOFT_FROM, s));
#ifdef FOG_IN_MARCH
        vec3 f = vec3(0.0);
        if (fp.fogAt.z > 0.0) {
            f = fogOf(at.xz);
            if (f.x > 0.0) fog = fogBetween(f, height(from, d, flat_), height(from + part, d, flat_), part) * (gGrid ? 1.0 : fp.lens.z);
        }
#endif
        float tau = rain + fog;
        if (tau <= 1e-4) continue;
        float pass = exp(-tau), w = light * (1.0 - pass);
        light *= pass;
        float open_ = cloudShade(at) * shadowed(at.xz, at.y);
        vec3 around = rainAround(at.y, full, toLight.y), sends = rain * (around + drops * open_) * rainShade() * curtainShade(s);
#ifdef FOG_IN_MARCH
        if (fog > 0.0) {
            vec3 lit = around;
            if (toLight.y > -0.03) lit += fogSun(full, fogPhase(cosL), fogThrough(f, at.y, toLight.y), toLight.y) * open_;
            sends += fog * lit;
        }
#endif
        sum += w * sends / tau;
        mean += w * vec2(s, 1.0);
        if (w > 0.002 && (begins < 0.0 || from < begins)) begins = from;
        if (light < 0.02) light = 0.0;
    }
}

void layIn(vec4 v, float at, inout vec3 sum, inout float light, inout vec2 mean, inout float begins) {
    float w = light * (1.0 - v.a);
    sum += light * v.rgb;
    mean += w * vec2(at, 1.0);
    light *= v.a;
    if (v.a < 0.98 && (begins < 0.0 || at < begins)) begins = at;
}
// The clouds along a ray from the height gEyeY over the camera's place, up to the land. jitter: 0 to 1; finer: times the steps. Light they send there, w what passes them;
// dist: how far off they are, in the middle and where they begin.
vec4 cloudsAlong(vec3 d, float land, float jitter, float finer, out vec2 dist) {
    dist = vec2(REACH);
    float flat_ = dot(d.xz, d.xz), low = fp.cloudSpan.x, high = fp.cloudSpan.z, top = fp.veilOn.z, t0, t1;
    vec2 toLow = meets(low, d, flat_), toHigh = meets(top, d, flat_);
    if (gEyeY < low) { t0 = toLow.x; t1 = toHigh.x; }
    else if (gEyeY < top) { t0 = 0.0; t1 = toLow.x > 0.0 ? toLow.x : toHigh.x; }
    else { t0 = toHigh.x; t1 = toLow.x > 0.0 ? toLow.x : toHigh.y; }
    t1 = min(t1, REACH);
    float whole = t1 - t0;         // without the land: steps that end at it would be shorter below the horizon than above, and draw it as a line through a cloud
    t1 = min(t1, land);
    if (t0 >= 0.0) t0 = max(t0, gFrom);
    if (t0 < 0.0 || top <= low) t1 = t0 = 0.0;          // no low clouds this way
    bool layers = fp.veilOn.x + fp.veilOn.y > 0.0;
    gTableSun = lum(sunLight()) >= lum(moonLight());
    softSetup(d, flat_, land, jitter);
    if (t1 <= t0 && !layers && gSoftTo <= gSoftAt) return vec4(0, 0, 0, 1);

    cloudSetup(d);
    vec3 sum = vec3(0.0), sends = vec3(0.0);
    float light = 1.0, begins = -1.0;
    bool lit = false;
    vec2 mean = vec2(0.0);           // how far off, times its weight, and the weight
    int steps = int(180.0 * finer), empty = 9;
    float t = t0;
    t += max(16.0, min(16.0 + 0.05 * t, whole / 70.0)) / finer * jitter;
    // The layers above. The high one is a sheet, laid in where the ray meets it. The middle one is as long as the way through it: what of it lies before a low cloud is laid in before that,
    // the rest after it. As a whole at one distance it was cut off along the outline of every tower
    float highAt = REACH, full = 1.0;
    vec4 high_ = vec4(0, 0, 0, 1);
    vec2 middle = vec2(0.0);
    if (fp.veilOn.x > 0.0) middle = middleWay(d, flat_, land, full);
    if (fp.veilOn.y > 0.0) high_ = highLayer(d, flat_, land, highAt);
    bool highLeft = highAt < REACH, meetsOne = false;
    int met = 0;
    for (int i = 0; i <= steps; i++) {
        bool over = i == steps || t >= t1;
        if (highLeft && (over || highAt <= t) && (highAt <= middle.x || middle.y <= middle.x)) { softUpTo(highAt, d, flat_, sum, light, mean, begins); layIn(high_, highAt, sum, light, mean, begins); highLeft = false; }
        if (middle.y > middle.x && (over || middle.y <= t || meetsOne && middle.x < t)) {
            float to = over ? middle.y : min(middle.y, t), at_;
            vec4 v = middleLayer(d, flat_, middle.x, to, full, jitter, at_);
            softUpTo(middle.x, d, flat_, sum, light, mean, begins);
            layIn(v, min(at_, to), sum, light, mean, begins);
            middle.x = to;
        }
        meetsOne = false;
        if (over) {
            if (highLeft) { softUpTo(highAt, d, flat_, sum, light, mean, begins); layIn(high_, highAt, sum, light, mean, begins); }
            softUpTo(1e9, d, flat_, sum, light, mean, begins);
            break;
        }
        if (light < 0.01) { light = 0.0; break; }
        float long_ = max(16.0, min(16.0 + 0.05 * t, whole / 70.0)) / finer, dt = empty > 5 ? long_ : long_ * 0.3;
        vec3 at = vec3(d.x * t, height(t, d, flat_), d.z * t);
        CloudPlace p = cloudPlace(at);
        float dens = cloudDensity(at, p, 1.0 - smoothstep(120.0, 220.0, long_));
        if (dens <= 0.0) { empty++; t += dt; continue; }
        if (empty > 5) { empty = 1; t = max(t0, t - long_); continue; }          // it begins somewhere on the last long step
        if (empty > 0) { empty = 0; meetsOne = ++met < 3; if (meetsOne) continue; }          // the middle layer before it first
        softUpTo(t, d, flat_, sum, light, mean, begins);          // what rain and fog lie before this
        if (begins < 0.0 || t < begins) begins = t;
        float pass = exp(-dens * dt);
        if (light >= DEEP || !lit) { sends = cloudSends(at, p, gLongWay ? fract(jitter + 0.618034 * float(i)) : 0.5); lit = true; }
        sum += light * (1.0 - pass) * sends;         // a low sun: another spot each step, along a ray they even out. Else they are grain on bright rims
        mean += light * (1.0 - pass) * vec2(t, 1.0);
        light *= pass;
        if (light < 0.01) { light = 0.0; break; }
        t += dt;
    }
    dist = vec2(mean.y > 0.0 ? mean.x / mean.y : REACH, begins < 0.0 ? REACH : begins);
    return vec4(sum, light);
}
