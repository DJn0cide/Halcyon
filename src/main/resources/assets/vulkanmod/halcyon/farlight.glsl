// The light far land sends back (docs/plans/M7/far-land.md): for the camera's rays (far.comp) and for what water, glass and mirrors show (shade.comp).
// The including shader has farwalk.glsl and skylookup.glsl before this, and the table of the air as "air" (far_air.comp, airgrid.glsl).
const float SHADOWS = 0.25 / 1.5;   // a quarter of the land's reach (bend.w is 1.5 times it): beyond it only the sides' own shade (user's decision, 2026-12-23)
// Matched to the loaded chunks by drawing both ways (debug/far-terrain/profile.md, T1).
const vec3 FAR_WATER_SIGMA = vec3(100.0, 20.0, 8.0) / 255.0;   // as in shade.comp
const float LAMP_POWER = 14.0;                        // LightList.POWER
const float FAR_EMIT = 4.0;                           // as in shade.comp
const float LEAF_TOP = 0.85, LEAF_THROUGH = 0.35, LEAF_OPEN = 0.7;
const vec3 GRASS_COVER = vec3(0.56, 0.48, 0.3);   // plants on it shade it

vec3 farSrgb(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), greaterThan(c, vec3(0.04045))); }

// d: the ray's direction, uv: its place in the picture. The table's distances begin where the ray comes into thicker air (airStart).
vec4 airTo(vec3 d, vec2 uv, float t) {
    float t0 = airStart(d), s = pow(clamp((t - t0) / max(fp.bend.w - t0, 1.0), 0.0, 1.0), 1.0 / 3.0) * float(AIR_GRID.z);
    vec4 a = textureLod(air, vec3(uv, clamp(s - 0.5, 0.5, float(AIR_GRID.z) - 0.5) / float(AIR_LAYERS)), 0.0);
    return mix(vec4(0, 0, 0, 1), a, min(s, 1.0));       // nearer than the first slice: less of it
}
// What to do with the sky's own colour at a place in the picture: times a, plus rgb (may be below nothing: shadow).
vec4 airSky(vec2 uv) { return textureLod(air, vec3(uv, 1.0), 0.0); }

float farLit(vec3 x, vec3 l) { FarHit h; return farWalk(x, l, 0.0, fp.bend.w, h) ? 0.0 : 1.0; }

// The air on t blocks along any direction: from the picture's table where it lies in the picture (last frame's: near enough), beside it the sky's own colour.
vec4 airAlong(vec3 d, float t) {
    vec4 q = fp.prevViewProj * vec4(d * 1e4, 1.0);
    vec2 uv = q.xy / max(q.w, 1e-3) * vec2(0.5, -0.5) + 0.5, in_ = clamp(uv, 0.0, 1.0);
    vec4 a = airTo(d, in_, t);
    if (q.w <= 0.0 || any(notEqual(uv, in_))) a.rgb = skyRadiance(normalize(vec3(d.x, max(d.y, 0.0), d.z))) * (1.0 - a.a);
    return a;
}
// How much air counts at t blocks from the eye: little close by, so what is around you stays clear. The same for loaded chunks and far land.
float hazed(float t) { return t * t / (t + float(fp.near.z) * 16.0); }
// The air between a and b blocks along a way that began at the eye: far.comp puts that up to a over the surface itself.
vec4 airFrom(vec3 d, float a, float b) {
    vec4 x = airAlong(d, hazed(a) * fp.lens.z), y = airAlong(d, hazed(b));
    float k = 1.0 / max(x.a, 1e-3);
    return vec4(max(y.rgb - x.rgb, 0.0) * k, min(y.a * k, 1.0));
}

struct FarLamp { vec3 dir, full; };
FarLamp farSky() {
    bool day = sky.sunDir.y > -0.02;
    return FarLamp(day ? sky.sunDir.xyz : sky.moonDir.xyz, day ? sunLight() : moonLight());
}
vec3 farColour(uint i) { uint w = fp.colours.v[i]; return farSrgb(vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) / 255.0); }
// Plants take the colour of the season (docs/plans/M7/far-seasons.md). The numbers are those of Geoforge's PlantSeason.mix (FarSeasonsTest).
const uint FAR_PLANTS = 65536u, FAR_SEASONS = 131072u;
const float TREE_STRAW = 0.25, GRASS_STRAW = 0.55, AUTUMN_MOST = 0.85, GREY_MOST = 0.45, EVERGREEN_GREY = 0.2;
const vec3 FAR_STRAW = vec3(194.0, 176.0, 74.0) / 255.0, FAR_BRIGHT = vec3(0.30, 0.59, 0.11);
// Yellow, orange, grey at a place: x and z from the eye, y world height.
vec3 farSeason(vec3 x) {
    float step_ = uintBitsToFloat(fp.colours.v[FAR_SEASONS + 3u]), low = uintBitsToFloat(fp.colours.v[FAR_SEASONS + 4u]), rise = uintBitsToFloat(fp.colours.v[FAR_SEASONS + 5u]);
    vec2 at = (vec2(fp.origin[0].xy - ivec2(int(fp.colours.v[FAR_SEASONS + 1u]), int(fp.colours.v[FAR_SEASONS + 2u]))) + fp.level[0].xy + x.xz) / step_;
    vec3 p = clamp(vec3(at, (x.y - low) / rise), vec3(0.0), vec3(62.999, 62.999, 6.999)), sum = vec3(0.0);
    uvec3 c = uvec3(p);
    vec3 f = p - vec3(c);
    for (uint i = 0u; i < 8u; i++) {
        uvec3 o = uvec3(i & 1u, i >> 1u & 1u, i >> 2u), q = c + o;
        uint w = fp.colours.v[FAR_SEASONS + 8u + (q.z * 64u + q.y) * 64u + q.x];
        vec3 s = mix(1.0 - f, f, vec3(o));
        sum += vec3(w & 255u, w >> 8 & 255u, w >> 16 & 255u) * (s.x * s.y * s.z / 255.0);
    }
    return sum;
}
// c in sRGB; plant: 1 autumn, 2 evergreen, 3 grass, its autumn colour from bit 8 on.
vec3 farTurned(vec3 c, uint plant, vec3 s) {
    uint kind = plant & 255u;
    float light = dot(c, FAR_BRIGHT);
    vec3 own = vec3(plant >> 24 & 255u, plant >> 16 & 255u, plant >> 8 & 255u) / 255.0;
    float straw = kind == 1u ? s.x * TREE_STRAW : kind == 3u ? max(s.x, 0.8 * s.y) * GRASS_STRAW : 0.0;
    c = mix(c, FAR_STRAW * (light / dot(FAR_STRAW, FAR_BRIGHT)), straw);
    c = mix(c, own * (light / max(1.0 / 255.0, dot(own, FAR_BRIGHT))), kind == 1u ? s.y * AUTUMN_MOST : 0.0);
    return clamp(mix(c, vec3(light), s.z * (kind == 2u ? EVERGREEN_GREY : GREY_MOST)), 0.0, 1.0);
}
// A block's colour where it stands. Plants only read the season, and only where there is one.
vec3 farColourAt(uint i, vec3 x) {
    uint plant = fp.colours.v[FAR_PLANTS + i];
    if (plant == 0u || fp.colours.v[FAR_SEASONS] == 0u) return farColour(i);
    uint w = fp.colours.v[i];
    return farSrgb(farTurned(vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) / 255.0, plant, farSeason(x)));
}
const uint FAR_WATER = 1u, FAR_SHINY = 2u, FAR_LEAF = 4u, FAR_GRASS = 8u;      // the colours' highest byte (FarColours.java)

// The sky's light on a side of a block, at a height: the open one's, or that under the clouds.
vec3 farAround(uint side, float y) {
    vec3 open = texelFetch(air, ivec3(side, 0, AIR_SIDES), 0).rgb;
    return fp.cloudLife.w > 0.0 ? mix(open, texelFetch(air, ivec3(side + 8u, 0, AIR_SIDES), 0).rgb, skyUnder(y)) : open;
}
// What falls on the side of a block: from the sun if nothing stands before it, and from all around.
void farFalls(vec3 n, uint side, uint kind, vec3 c, float y, FarLamp s, out vec3 sun, out vec3 open) {
    float cosL = max(0.0, dot(n, s.dir));
    if ((kind & FAR_LEAF) != 0u) cosL = cosL * LEAF_TOP + LEAF_THROUGH * s.dir.y;      // light comes through a crown and out on every side
    sun = s.full * cosL;
    // what the land around throws back: taken to look like this block, half of what a wall sees and little of what lies open
    vec3 land = mix(c, vec3(0.2), 0.5) * (farAround(0u, y) + s.full * max(s.dir.y, 0.0)), above = farAround(side, y);
    open = above + land * (side == 0u ? 0.1 : side == 1u ? 0.7 : 0.45);
    if ((kind & FAR_LEAF) != 0u) open *= LEAF_OPEN;                     // twigs shade each other
}
const float FAR_ROOFED = 0.5;
// What lamps throw on a column (FarLamps.java). y: height above the land's floor.
vec3 farLamps(uint at, float wide, float y, uint side) {
    uint light = fp.runBase.v[2u * (at >> 12u) + 1u];
    if (light == 0u) return vec3(0.0);
    uint i = light * 8192u + 2u * (at & 4095u), w = fp.lights.v[i], v = fp.lights.v[i + 1u];
    if (w == 0u) return vec3(0.0);
    float up = (float(v & 4095u) - 0.5 - y) / wide, d2 = float(v >> 12u) / 8.0, slant = inversesqrt(1.0 + up * up / d2);      // d2: across, up: to the lamp's height
    float facing = side == 0u ? max(0.3, up * inversesqrt(d2) * slant) : side == 1u ? max(0.3, -up * inversesqrt(d2) * slant) : 0.6 * slant;
    float falls = slant * slant * facing;
    if (space() && sunLight().g <= 0.0) falls = max(falls, FAR_ROOFED * (side == 1u ? 1.0 : side == 0u ? 0.6 : 0.8) * slant);      // no sky: a sea of lava lights a roof far above it, and what it lights lights the rest
    return vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) * (exp2(float(w >> 24) / 8.0 - 20.0) / 255.0 * LAMP_POWER / 3.1415927 * falls);
}
// The light in a cave (CaveSpace.java) at a place in the tile: x and z in columns, y in blocks above the floor. Places in rock have none and do not count.
vec3 farCaveLit(uint tile, vec3 p) {
    uint light = fp.runBase.v[2u * tile + 1u];
    if (light == 0u) return vec3(0.0);
    p = clamp(p * vec3(0.125, 0.05, 0.125), vec3(0.0), vec3(7.999, 99.999, 7.999));
    uvec3 c = uvec3(p);
    vec3 f = p - vec3(c), sum = vec3(0.0);
    float all_ = 1e-4;
    for (uint i = 0u; i < 8u; i++) {
        uvec3 o = uvec3(i & 1u, i >> 1u & 1u, i >> 2u);
        uint w = fp.lights.v[light * 8192u + ((c.y + o.y) * 9u + c.z + o.z) * 9u + c.x + o.x];
        if (w == 0u) continue;
        vec3 q = mix(1.0 - f, f, vec3(o));
        float share = q.x * q.y * q.z;
        sum += vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) * (exp2(float(w >> 24) / 8.0 - 20.0) / 255.0 * share);
        all_ += share;
    }
    return sum * (LAMP_POWER / 3.1415927 / all_);
}
// How much of it a side gets: more where most lamps hang, and never two sides the same, or blocks lose their edges.
const float FAR_CAVE_SIDE[6] = float[](1.0, 0.7, 0.8, 0.8, 0.6, 0.6);
const float FAR_CAVE_BOUNCE = 1.5;

// Steps of a slope that lie closer together than pixels: how much of a pixel shows their mean instead of the one that was hit (0 to 1), and what
// share of that mean are tops, sides across x, sides across z. The slope comes from the columns two to each side.
uint farTop(uint tile, uvec2 c) { uint m = farMorton(c), pair = fp.heights.v[tile * 2730u + (m >> 1)]; return (m & 1u) != 0u ? pair >> 16 : pair & 0xFFFFu; }
uint farEven(uint v) { v &= 0x5555u; v = (v | v >> 1) & 0x3333u; v = (v | v >> 2) & 0x0F0Fu; return (v | v >> 4) & 0xFFu; }
float farSteps(uint at, float wide, vec3 d, float slope, FarHit h, out vec3 share) {
    share = vec3(1.0, 0.0, 0.0);
    float pixel = h.t * fp.lens.x;
    if (h.side == 1u || h.deep > 2.0 * wide + 1.0 || pixel < 0.02) return 0.0;
    uint tile = at >> 12u, code = at & 4095u;
    uvec2 c = uvec2(farEven(code), farEven(code >> 1u)), lo = max(c, uvec2(2u)) - 2u, hi = min(c + 2u, uvec2(63u));
    vec2 g = vec2(float(farTop(tile, uvec2(hi.x, c.y))) - float(farTop(tile, uvec2(lo.x, c.y))), float(farTop(tile, uvec2(c.x, hi.y))) - float(farTop(tile, uvec2(c.x, lo.y))))
        / (vec2(hi - lo) * wide);
    float steep = length(g);
    if (steep < 1e-3 || steep > 2.0) return 0.0;           // flat, or no slope but a tree or a wall
    vec3 seen = vec3(max(-slope, 0.0), max(d.xz * g, 0.0));
    float all_ = seen.x + seen.y + seen.z, along = dot(d.xz, g) / (steep * max(length(d.xz), 1e-4));
    if (all_ < 1e-5) return 0.0;
    share = seen / all_;
    return smoothstep(0.35, 0.8, pixel / (max(wide, 1.0 / steep) * mix(1.0, all_, along * along)));
}
float farMirror(float down) { return 0.02 + 0.98 * pow(1.0 - max(down, 0.08), 5.0); }

// o, d, h, from as in farSee; what h left in farUnder is needed, too.
vec3 farLight(vec3 o, vec3 d, FarHit h, float from) {
    if (farCave) {      // no sky down here: lamps, lava and what glows
        if (h.colour == 0u) return vec3(0.0);
        float y = o.y + h.t * (d.y + fp.bend.x * dot(d.xz, d.xz) * h.t) - fp.bend.z, shine = float(fp.colours.v[h.colour] >> 28) / 15.0;
        return farColour(h.colour) * (farCaveLit(farAt >> 12u, vec3(float(farEven(farAt & 4095u)) + 0.5, y, float(farEven((farAt & 4095u) >> 1u)) + 0.5) + FAR_NORMAL[h.side] * vec3(4.0 / farWide + 0.5, 6.0, 4.0 / farWide + 0.5)) * (FAR_CAVE_SIDE[h.side] * FAR_CAVE_BOUNCE) + FAR_EMIT * shine * shine);
    }
    if (!farInWater && from > 0.0 && h.t <= from + 1e-3 && h.deep > 8.0) { farCave = fp.origin[0].z > 0; return vec3(0.0); }       // land cut open where the loaded chunks end: inside it is dark
    vec3 n = FAR_NORMAL[h.side], x = o + d * h.t, sun, open;
    x.y += fp.bend.x * dot(d.xz, d.xz) * h.t * h.t;
    x += n * max(0.02, h.t * 2e-5);
    uint kind = fp.colours.v[h.colour] >> 24, under = farUnder, at = farAt;
    float wide = farWide;
    vec3 c = farColourAt(h.colour, x);
    FarLamp s = farSky();
    bool top = h.side == 0u, water = (kind & FAR_WATER) != 0u && top;
    if ((kind & FAR_GRASS) != 0u && top) c *= GRASS_COVER;
    farFalls(n, h.side, kind, c, x.y, s, sun, open);
    float glow = float(kind >> 4) / 15.0, slope = d.y + 2.0 * fp.bend.x * dot(d.xz, d.xz) * h.t;        // the ray has bent on its way: the land there lies flat
    vec3 share;
    float steps = farInWater || glow > 0.0 || (kind & FAR_WATER) != 0u ? 0.0 : farSteps(at, wide, d, slope, h, share);
    float lit = 1.0;        // one ray to the sun for the side that was hit and for the slope it is part of
    if (h.t < fp.bend.w * SHADOWS && (dot(n, s.dir) > 0.0 && steps < 1.0 || steps > 0.0) && s.dir.y > 0.0 && max(s.full.r, s.full.g) > 1e-7) lit = farLit(x, s.dir);
    lit *= cloudShade(x) * fogOnLand(x);
    sun *= lit;
    open += farLamps(at, wide, x.y - fp.bend.z, h.side);
    if (farInWater) {       // the bed under loaded water that ends here: light comes down to it through the water
        float down = h.deep / sqrt(1.0 - (1.0 - s.dir.y * s.dir.y) / 1.777);
        return c * (open * exp(-FAR_WATER_SIGMA * h.deep * 1.2) + sun * exp(-FAR_WATER_SIGMA * down));
    }
    vec3 sum = c * (open + sun + FAR_EMIT * glow * glow);
    if (steps > 0.0) {
        uint first = fp.runs.v[fp.runBase.v[2u * (at >> 12u)] + (fp.columns.v[at] & 0xFFFFFu)] >> 12;
        vec3 ground = farColourAt(first, x), mean = vec3(0.0), s1, o1, lamps = farLamps(at, wide, x.y - fp.bend.z, 0u);
        uint k1 = fp.colours.v[first] >> 24;
        for (uint i = 0u; i < 3u; i++) {
            if (share[i] <= 0.0) continue;
            uint side = i == 0u ? 0u : i == 1u ? (d.x > 0.0 ? 2u : 3u) : (d.z > 0.0 ? 4u : 5u);
            farFalls(FAR_NORMAL[side], side, k1, ground, x.y, s, s1, o1);
            mean += share[i] * (s1 * lit + o1 + lamps) * (i == 0u && (k1 & FAR_GRASS) != 0u ? GRASS_COVER : vec3(1.0));
        }
        sum = mix(sum, ground * mean, steps);
    }
    if (water) {            // the bed of its own column through as much water as lies on it
        float depth = max(0.0, x.y - (float(under & 4095u) + fp.bend.z));
        float seen = depth / sqrt(1.0 - (1.0 - d.y * d.y) / 1.777), down = depth / sqrt(1.0 - (1.0 - s.dir.y * s.dir.y) / 1.777);
        vec3 bed = under >> 12 == 0u ? vec3(0.0) : farColour(under >> 12);
        sum = bed * exp(-FAR_WATER_SIGMA * seen) * (open * exp(-FAR_WATER_SIGMA * depth * 1.2) + sun * exp(-FAR_WATER_SIGMA * down));
    }
    if (water || (kind & FAR_SHINY) != 0u && top) {
        vec3 r = normalize(vec3(d.x, max(-slope, 0.004), d.z)), seen = skyOver(normalize(vec3(d.x, max(-d.y, 0.02), d.z)), x.y, texelFetch(air, ivec3(6, 0, AIR_SIDES), 0).rgb, skyPicture).rgb;
#ifndef FAR_SKY_MIRROR
        FarHit m;
        if (water && farWalk(x, r, 0.0, fp.bend.w, m)) {
            uint mk = fp.colours.v[m.colour] >> 24;
            vec3 mc = farColourAt(m.colour, x + r * m.t), msun, mopen;
            farFalls(FAR_NORMAL[m.side], m.side, mk, mc, x.y, s, msun, mopen);
            msun *= cloudShade(x + r * m.t);
            mopen += farLamps(farAt, farWide, x.y + r.y * m.t - fp.bend.z, m.side);
            float mg = float(mk >> 4) / 15.0, passes = airTo(vec3(r.x, max(r.y, 0.0), r.z), vec2(0.5), m.t).a;
            seen = (mk & FAR_WATER) != 0u ? seen : mix(seen, mc * (mopen + msun + FAR_EMIT * mg * mg), passes);
        }
#endif
        sum = mix(sum, seen, farMirror(-slope));
    }
    return sum;
}
