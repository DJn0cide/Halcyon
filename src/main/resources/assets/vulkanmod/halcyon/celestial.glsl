// Sun, moon, planets, stars and the Milky Way for rays that leave the world (docs/plans/M3/astronomy.md). Not for lighting: that is sunLight / moonLight / skyLight.
// Stars are for the eye alone: a reflected or scattered ray that hit one of them made a sparkle.
// Needs SkyParams with its second half, skylookup.glsl and rtcommon.glsl (F.camPos.w: a pixel's angle). Data: StarSky.java, tools/sky/bake.py.
layout(set = 0, binding = 33, std430) readonly buffer Stars { uint first[6145]; uint pad[3]; uvec4 star[]; } stars;     // by cells of a cube map, 32 x 32 a side
layout(set = 0, binding = 34) uniform sampler2D milkyWay;     // 2 t^3 * 2.7e-3 cd/m2, right ascension 0 in the middle, growing to the left
layout(set = 0, binding = 35) uniform sampler2D moonMap;      // left: colour, right: normals; north up
const float STAR_MARGIN = 5.2e-3;       // radians: a star is listed in every cell this near to it (StarSky.java)

float starShape(float a2, float px) {   // light of a point spread over a pixel, a tenth of it a little wider: bright stars look larger
    float s = 1.0 / (2.0 * 0.36 * px * px), w = s * 0.16;
    return (0.9 * s * exp(-a2 * s) + 0.1 * w * exp(-a2 * w)) / PI * smoothstep(STAR_MARGIN * STAR_MARGIN, 0.6 * STAR_MARGIN * STAR_MARGIN, a2);
}

// The sky behind the air along d, per lux and cd/m2.
vec3 starSky(vec3 d) {
    vec3 e = vec3(dot(sky.eq0.xyz, d), dot(sky.eq1.xyz, d), dot(sky.eq2.xyz, d)), a = abs(e), c;
    vec2 uv;
    float m;
    uint face;
    if (a.x >= a.y && a.x >= a.z) { face = e.x > 0.0 ? 0u : 1u; uv = e.yz; m = a.x; }
    else if (a.y >= a.z) { face = e.y > 0.0 ? 2u : 3u; uv = e.xz; m = a.y; }
    else { face = e.z > 0.0 ? 4u : 5u; uv = e.xy; m = a.z; }
    uvec2 q = min(uvec2((uv / m * 0.5 + 0.5) * 32.0), uvec2(31u));
    uint cell = face * 1024u + q.y * 32u + q.x;
    vec3 t = textureLod(milkyWay, vec2(0.5 - atan(e.y, e.x) / (2.0 * PI), acos(clamp(e.z, -1.0, 1.0)) / PI), 0.0).rgb;
    vec3 sum = 5.4e-3 * t * t * t;
    float px = min(F.camPos.w, STAR_MARGIN * 0.4);
    for (uint i = stars.first[cell]; i < stars.first[cell + 1u]; i++) {
        uvec4 s = stars.star[i];
        vec3 v = e - uintBitsToFloat(s.xyz);
        float a2 = dot(v, v);
        if (a2 < STAR_MARGIN * STAR_MARGIN) sum += unpackUnorm4x8(s.w).rgb * (4.0 * starShape(a2, px) * 2.54e-6 * exp2(-1.3288 * (float(s.w >> 24u) * 0.04 - 2.0)));
    }
    sum = mix(vec3(lum(sum)), sum, 0.6);      // so faint a light has little colour to the eye
    const vec3 HUE[5] = vec3[5](vec3(1.05, 0.98, 0.9), vec3(1.0, 1.0, 0.95), vec3(1.7, 0.85, 0.5), vec3(1.1, 0.99, 0.8), vec3(1.15, 0.98, 0.7));
    for (int i = 0; i < 5; i++) {
        vec3 v = e - sky.planets[i].xyz;
        float a2 = dot(v, v);
        if (a2 < STAR_MARGIN * STAR_MARGIN) sum += HUE[i] * (starShape(a2, px) * sky.planets[i].w);
    }
    return sum;
}

// skyLum: the air's own light along d. eye: what the camera itself sees, not a mirror image.
// sky.eq2.w: how much brighter the night sky looks to an eye used to the dark. Only the sky: raising the exposure instead lit up every trace of light on the land.
vec3 celestial(vec3 d, vec3 skyLum, bool eye) {
    if (aboveHorizon(d.y) == 0.0) return vec3(0.0);
    vec3 c = vec3(0.0), T = throughAir(sky.geo.x, d.y);
    vec3 md = sky.moonDir.xyz;
    float px = F.camPos.w, mR = sky.eq0.w, sR = sky.sunDir.w, off = length(d - md), hidden = 1.0 - smoothstep(mR - 0.5 * px, mR + 0.5 * px, off);

    if (hidden < 1.0) {
        // Moonlight is a few hundred times stronger than on Earth, or nights would be black; misc.y makes the stars stronger by as much. By day that would show them in a
        // blue sky, so it goes as the air gets bright.
        float k = eye ? sky.misc.y / (1.0 + lum(skyLum) * 200.0) : 0.0;
        if (k > 2e-4) c += (starSky(d) * T * sky.eq2.w + (sky.geo.x < TOP ? AIRGLOW * (sky.eq2.w - 1.0) : vec3(0.0))) * k;
        if (dot(d, sky.sunDir.xyz) > cos(sR)) c += min(sky.geo.y / sky.misc.x * T / (PI * sR * sR), vec3(6e4));
        // The corona, when nothing is left of the sun
        float all = 1.0 - smoothstep(0.0, 0.02, sky.eq1.w);
        if (all > 0.0 && off < mR * 8.0) {
            vec3 r = d - md, u = sky.moonUp.xyz;
            float w = atan(dot(r, cross(md, u)), dot(r, u)), q = off / mR;
            float rays = 0.65 + 0.35 * sin(w * 2.0 + 0.6) * sin(w * 5.0 + 1.0) + 0.12 * sin(w * 23.0) * sin(w * 13.0 + 2.0);
            c += vec3(1.0, 0.98, 0.95) * T * (all * 0.12 * pow(q, -4.0 - 1.5 * rays) * (0.5 + rays) + all * 0.25 * vec3(1.0, 0.35, 0.3) * smoothstep(1.03, 1.0, q));
        }
        c *= 1.0 - hidden;
    }
    if (hidden > 0.0) {
        if (!eye && !space()) return c + moonAt(sky.geo.x) / (mR * mR) * 0.15 * hidden;       // glitter on water: the light it really sends
        vec3 up = sky.moonUp.xyz, right = cross(md, up);
        vec2 p = vec2(dot(d, right), dot(d, up)) / mR;
        float z = sqrt(max(1.0 - dot(p, p), 0.0));
        p /= max(1.0, length(p));
        vec2 uv = vec2(p.x * 0.25 + 0.25, 0.5 - 0.5 * p.y);
        float lod = max(log2(256.0 * px / mR), 0.0);
        vec3 col = pow(textureLod(moonMap, uv, lod).rgb, vec3(2.2)) * 2.6;
        vec2 bump = textureLod(moonMap, uv + vec2(0.5, 0.0), lod).xy * 2.0 - 1.0;
        vec3 n = right * p.x + up * p.y - md * z, b = normalize(n + (right * bump.x + up * bump.y) * 1.2);
        // Its dust throws light back towards where it came from: a full moon is as bright at the rim as in the middle (Lommel-Seeliger)
        float in0 = dot(b, sky.sunDir.xyz), lit = in0 > 0.0 ? 2.0 * in0 / (in0 + max(z, 0.02)) * smoothstep(-0.02, 0.06, dot(n, sky.sunDir.xyz)) : 0.0;
        // The Earth's shadow, with the red light its air bends into it; the half shadow around it
        float s = length(d + sky.sunDir.xyz), umbra = sky.moonUp.w, open = smoothstep(umbra, umbra * 1.771, s);
        vec3 light = lit * (vec3(open) + (1.0 - open) * vec3(0.16, 0.035, 0.012) * (0.35 + 0.65 * smoothstep(0.0, umbra, s)));
        light += vec3(0.006, 0.0075, 0.01) * max(dot(md, sky.sunDir.xyz) * 0.5 + 0.5, 0.0);     // light from the Earth on its dark side
        c += col * light * T * (sky.misc.w * hidden);
    }
    return c;
}
