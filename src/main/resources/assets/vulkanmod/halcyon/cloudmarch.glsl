// The clouds along a ray (docs/plans/V2/clouds.md, whole-sky.md): for the picture (cloud_march.comp) and for the whole sky around (sky_picture.comp). The including shader has the clouds'
// images, skylookup.glsl, airgrid.glsl, hazeshadow.glsl and veil.glsl, and says bySun, own and smooth_ (CloudPass.java).
const float GROUND = 0.25, REACH = 60000.0, NEAR_LIGHT = 52.0, LAYERS = 32.0;

float gEyeY, gWide;   // the height the rays begin at, how wide one is a block away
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

// What the layers above need to know of the ray and the light, set by cloudsAlong.
vec3 gToLight, gUp, gSides, gGround;
vec2 gPhaseS, gPhaseM, gCos;
float gOwn;
vec3 veilShine(vec3 at, float before, float half_, vec2 phaseS, vec2 phaseM, vec3 ringS, vec3 ringM, float inst, float column) {
    vec3 S = sky.sunDir.xyz, M = sky.moonDir.xyz, sum = vec3(0.0);
    float land = shadowed(at.xz, at.y);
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
vec4 middleLayer(vec3 d, float flat_, float land, float jitter, float layer, out float t) {
    vec2 foot = meets(MIDDLE_FOOT, d, flat_);
    vec4 c = veilAt(d.xz * clamp(foot.x, 0.0, REACH));
    float full = min(middleTop(c.y) + 0.08, 1.0), TOP = MIDDLE_FOOT + MIDDLE_THICK * full;          // no looks wasted above the puffs
    vec2 top = meets(TOP, d, flat_);
    float a, b;
    if (gEyeY < MIDDLE_FOOT) { a = foot.x; b = top.x; }
    else if (gEyeY < TOP) { a = 0.0; b = foot.x > 0.0 ? foot.x : top.x; }
    else { a = top.x; b = foot.x > 0.0 ? foot.x : top.y; }
    t = REACH;
    b = min(b, min(land, REACH));
    if (a < 0.0 || b <= a) return vec4(0, 0, 0, 1);
    b = min(b, a + 4000.0);          // along the layer: what lies beyond is behind enough of it
    int looks = clamp(int((b - a) / 8.0), 6, gEyeY > MIDDLE_FOOT - 60.0 && gEyeY < TOP + 60.0 ? 28 : 16);      // fewer show the grain of their places as dots
    vec2 aside = gToLight.xz / max(gToLight.y, 0.2) * 45.0;
    aside *= min(1.0, 90.0 / max(length(aside), 1.0));
    float light = 1.0, mean = 0.0, weight = 0.0, fade = 1.0 - smoothstep(0.8 * REACH, REACH, a), above = -1.0;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < looks; i++) {
        float s = a + (b - a) * (float(i) + 0.25 + 0.5 * jitter) / float(looks), dt = (b - a) / float(looks);
        vec3 at = vec3(d.x * s, height(s, d, flat_), d.z * s);
        float h = (at.y - MIDDLE_FOOT) / MIDDLE_THICK, wide = max(0.7 * s * gWide / sqrt(max(abs(d.y), 0.03)), 0.02 * dt);
        if (i == 0 || looks > 16) c = veilAt(at.xz);
        float strong = middleStrength(at.xz, c, wide), dens = middleCloud(strong, c.y, h);
        if (dens <= 0.002) continue;
        if (above < 0.0) above = gOwn > 0.0 ? cloudAbove(vec3(at.x, TOP, at.z) + gToLight * (1.5 * layer / gToLight.y)) : 0.0;
        // toward the light: what lies over it here and a little way on
        float there = c.y > 0.05 ? middleCloud(middleStrength(at.xz + aside, c, wide), c.y, min(h + 0.35 * full, 0.9 * full)) : dens, before = 0.5 * max(full - h, 0.0) * (dens + there) * min(fp.cloudSun.w, 5.0);
        vec3 shine = veilShine(at, above + before, 0.6 * dens, gPhaseS, gPhaseM, vec3(0.0), vec3(0.0), 0.35 * c.y, 1.6 * dens);
        vec3 around = gUp * (0.8 / (1.0 + 0.11 * dens * (1.0 - h))) + gSides * (0.3 + 0.3 * h) + gGround * (1.0 - 0.5 * h);
        float pass = exp(-dens * fade * dt / MIDDLE_THICK), w = light * (1.0 - pass);
        sum += w * (shine + around);
        mean += w * s;
        weight += w;
        light *= pass;
        if (light < 0.01) { light = 0.0; break; }
    }
    if (weight > 0.0) t = mean / weight;
    return vec4(sum, light);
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
    if (t0 < 0.0 || top <= low) t1 = t0 = 0.0;          // no low clouds this way
    bool layers = fp.veilOn.x + fp.veilOn.y > 0.0;
    if (t1 <= t0 && !layers) return vec4(0, 0, 0, 1);

    // both may shine on clouds at once: the sun on the high ones when the moon has the land already
    vec3 S = sky.sunDir.xyz, M = sky.moonDir.xyz, fullS = vec3(sky.geo.y), fullM = sky.geo.y * sky.moonDir.w * MOON_TINT;
    bool withSun = S.y > -0.35, withMoon = bySun == 0 || sky.misc.z != 0.0, tableSun = lum(sunLight()) >= lum(moonLight());      // the last: which of them the land's shadows are of (far_sun.comp)
    vec2 phaseS = phases(dot(d, S)), phaseM = phases(dot(d, M));
    vec3 up = texelFetch(air, ivec3(0, 0, AIR_SIDES), 0).rgb, sides = vec3(0.0), sum = vec3(0.0);
    for (int i = 2; i < 6; i++) sides += 0.25 * texelFetch(air, ivec3(i, 0, AIR_SIDES), 0).rgb;

    vec3 foot_ = vec3(0.0, low, 0.0), ground = 0.5 * GROUND * ((lightAt(S, fullS, foot_) * max(S.y, 0.0) + (withMoon ? lightAt(M, fullM, foot_) * max(M.y, 0.0) : vec3(0.0))) / PI + up);          // the lower half of all that shines on a cloud
    float light = 1.0, farSum = 0.0, farWeight = 0.0, begins = -1.0;
    // toward the light: a few places on the way to the next height the volume of light keeps, and exactly there the volume. Between two heights it would draw stripes: at sunset they lie 700 blocks apart.
    // With a low sun the way goes on to the height after it, and the first one counts less and less as it comes near: a jump from one to the next is a stripe, too
    float layer = 1.0 / (fp.cloudSpan.y * LAYERS), apart = layer * fp.cloudSun.w;
    // light that has been about in a cloud for long has mixed with the sun's: greyer than the sky it came from
    up = mix(up, vec3(dot(up, vec3(0.2126, 0.7152, 0.0722))), 0.55);
    sides = mix(sides, vec3(dot(sides, vec3(0.2126, 0.7152, 0.0722))), 0.55);
    vec3 toLight = vec3(fp.cloudSun.x, 1.0, fp.cloudSun.y) / fp.cloudSun.w;
    bool longWay = smooth_ != 0 && apart > 250.0;
    int more = apart < 600.0 ? 2 : 3;
    int looks = apart < 70.0 ? 2 : apart < 250.0 ? 3 : apart < 600.0 ? 4 : 5;
    int steps = int(180.0 * finer), empty = 9;
    float t = t0;
    t += max(16.0, min(16.0 + 0.05 * t, whole / 70.0)) / finer * jitter;
    // the layers above, each worked out as a whole and laid in where the ray meets it
    vec4 veil0 = vec4(0, 0, 0, 1), veil1 = veil0;         // no array: it would share its type with one of the parameters', which the rules forbid
    float when0 = REACH, when1 = REACH;
    if (layers) {
        gToLight = toLight; gPhaseS = phaseS; gPhaseM = phaseM; gUp = up; gSides = sides; gGround = ground; gOwn = own;
        gCos = vec2(dot(d, S), dot(d, M));
        if (fp.veilOn.x > 0.0) veil0 = middleLayer(d, flat_, land, jitter, layer, when0);
        if (fp.veilOn.y > 0.0) veil1 = highLayer(d, flat_, land, when1);
        if (when1 < when0) { vec4 v = veil0; veil0 = veil1; veil1 = v; float w = when0; when0 = when1; when1 = w; }
    }
    int next = 0;
    for (int i = 0; i < steps && t < t1; i++) {
        while (next < 2 && (next == 0 ? when0 : when1) <= t) {
            vec4 v = next == 0 ? veil0 : veil1;
            float w = light * (1.0 - v.a), at_ = next == 0 ? when0 : when1;
            sum += light * v.rgb; farSum += w * at_; farWeight += w; light *= v.a;
            if (v.a < 0.98 && (begins < 0.0 || at_ < begins)) begins = at_;
            next++;
        }
        float long_ = max(16.0, min(16.0 + 0.05 * t, whole / 70.0)) / finer, dt = empty > 5 ? long_ : long_ * 0.3;
        vec3 at = vec3(d.x * t, height(t, d, flat_), d.z * t);
        CloudPlace p = cloudPlace(at);
        float dens = cloudDensity(at, p, 1.0 - smoothstep(120.0, 220.0, long_));
        if (dens <= 0.0) { empty++; t += dt; continue; }
        if (empty > 5) { empty = 0; t = max(t0, t - long_ * 0.8); continue; }          // it begins somewhere on the last long step
        empty = 0;
        if (begins < 0.0) begins = t;
        float hollow = 0.6 + 0.4 * smoothstep(-0.45, 0.35, cloudHead);          // less of everything finds its way in between the heads
        vec2 foot0 = cloudFoot(at);
        float column = cloudRead(cloudMapA, foot0, vec2(min(cloudLevel(foot0).x + 1.0, 2.0), 0.0)).w;        // of the next coarser map: pixel by pixel it drew streaks down the sides of towers
        float spot = fract(jitter + 0.618034 * float(i));         // another one each step: along a ray they even out, or shadows' edges are grainy
        float in_ = clamp((at.y - p.base) / p.thick, 0.0, 1.0), before = 0.5 * column;
        if (own > 0.0) {
            float next = ceil((at.y + NEAR_LIGHT / fp.cloudSun.w - low) / layer - 0.5), way = (min(low + (next + 0.5) * layer, high) - at.y) * fp.cloudSun.w, done = 0.0, first = 0.0, last;
            for (int j = 0; j < looks; j++) {
                float to = float((j + 1) * (j + 1)) / float(looks * looks);
                vec3 q = at + toLight * (way * mix(done, to, spot));
                CloudPlace o = p;
                if (longWay) o = cloudPlace(q);          // far off: what grows there is of another kind and size
                else { vec2 foot = cloudFoot(q); o.s = cloudRead(cloudMapA, foot, cloudLevel(foot)).x; }
                first += cloudDensity(q, o, 0.0) * way * (to - done);
                done = to;
            }
            last = cloudAbove(at + toLight * way);
            float share = clamp((way - NEAR_LIGHT) / apart, 0.0, 1.0);
            if (longWay && share < 0.999) {
                float way2 = max(way, min(way + apart, (high - at.y) * fp.cloudSun.w)), beyond = 0.0;
                for (int j = 0; j < more; j++) {
                    vec3 q = at + toLight * mix(way, way2, (float(j) + spot) / float(more));
                    beyond += cloudDensity(q, cloudPlace(q), 0.0) * (way2 - way) / float(more);
                }
                last = mix(beyond + cloudAbove(at + toLight * way2), last, share);
            }
            before = mix(before, first + last, own);
        }
        float land_ = shadowed(at.xz, at.y);
        vec3 shine = vec3(0.0);
        if (withSun) shine += lightAt(S, fullS, at) * (answer(bySun != 0 ? before : 0.5 * column, phaseS, S.y, p.inst, column) * (tableSun ? land_ : 1.0));
        if (withMoon) shine += lightAt(M, fullM, at) * (answer(bySun == 0 ? before : 0.5 * column, phaseM, M.y, p.inst, column) * (tableSun ? 1.0 : land_));
        // the sky from above through what lies over it, and what the land sends back up
        vec3 around = (up * (0.8 / (1.0 + 0.11 * column * (1.0 - in_))) + sides * (0.3 + 0.3 * in_)) * hollow + ground * (1.0 - 0.5 * in_);
        float pass = exp(-dens * dt);
        sum += light * (1.0 - pass) * (shine * (0.4 + 0.6 * hollow) + around);
        farSum += light * (1.0 - pass) * t;
        farWeight += light * (1.0 - pass);
        light *= pass;
        if (light < 0.01) { light = 0.0; break; }
        t += dt;
    }
    while (next < 2) {
            vec4 v = next == 0 ? veil0 : veil1;
            float w = light * (1.0 - v.a), at_ = next == 0 ? when0 : when1;
            sum += light * v.rgb; farSum += w * at_; farWeight += w; light *= v.a;
            if (v.a < 0.98 && (begins < 0.0 || at_ < begins)) begins = at_;
            next++;
        }
    dist = vec2(farWeight > 0.0 ? farSum / farWeight : REACH, begins < 0.0 ? REACH : begins);
    return vec4(sum, light);
}
