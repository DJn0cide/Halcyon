// The light far land sends back (docs/plans/M7/far-land.md): for the camera's rays (far.comp) and for what water, glass and mirrors show (shade.comp).
// The including shader has farwalk.glsl and skylookup.glsl before this, and the two tables of the air as "air" and "airRound" (far_air.comp, airgrid.glsl, airslices.glsl).
const float SHADOWS = 0.25 / 1.5;   // a quarter of the land's reach (bend.w is 1.5 times it): beyond it only the sides' own shade (user's decision, 2026-12-23)
// Matched to the loaded chunks by drawing both ways (debug/far-terrain/profile.md, T1).
const float LAMP_POWER = 14.0;                        // LightList.POWER
const float FAR_EMIT = 4.0;                           // as in shade.comp
const float LEAF_TOP = 0.85, LEAF_THROUGH = 0.35, LEAF_OPEN = 0.7;
const float GRASS_FILL = 0.25;     // land that is guessed: how much grass is taken to stand on it, as in FAR_FACES word 7

vec3 farSrgb(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), greaterThan(c, vec3(0.04045))); }

// d: the ray's direction, uv: its place in the picture. The table's distances begin where the ray comes into thicker air (airStart).
vec4 airTo(vec3 d, vec2 uv, float t) {
    float s = airSlice(d, t) * float(AIR_GRID.z);
    vec4 a = textureLod(air, vec3(uv, clamp(s - 0.5, 0.5, float(AIR_GRID.z) - 0.5) / float(AIR_LAYERS)), 0.0);
    return mix(vec4(0, 0, 0, 1), a, min(s, 1.0));       // nearer than the first slice: less of it
}
// What to do with the sky's own colour at a place in the picture: times a, plus rgb (may be below nothing: shadow).
vec4 airSky(vec2 uv) { return textureLod(air, vec3(uv, 1.0), 0.0); }

float farLit(vec3 x, vec3 l) { FarHit h; return farWalk(x, l, 0.0, fp.bend.w, h) ? 0.0 : 1.0; }

// The air on t blocks along any direction in the world. Never read from the picture's table: what a mirror shows may lie behind the eye.
vec4 airAlong(vec3 d, float t) {
    float s = airSlice(d, t) * float(AIR_GRID.z);
    vec4 a = textureLod(airRound, vec3(airRoundAt(d), clamp(s - 0.5, 0.5, float(AIR_GRID.z) - 0.5) / float(AIR_ROUND_LAYERS)), 0.0);
    return mix(vec4(0, 0, 0, 1), a, min(s, 1.0));
}
// The same as airSky for any direction: a mirrored sky lies behind the same haze as the one above it (user, 2026-12-31: only mirrored land had any).
vec4 airSkyRound(vec3 d) { return textureLod(airRound, vec3(airRoundAt(d), 1.0), 0.0); }
// How much air counts at t blocks from the eye: little close by, so what is around you stays clear. The same for loaded chunks and far land.
float hazed(float t) { return t * t / (t + float(fp.near.z) * 16.0); }
// The air between a and b blocks along a way that began at the eye: far.comp puts that up to a over the surface itself.
vec4 airFrom(vec3 d, float a, float b, float near) {        // near: how much of it lies over loaded land that far on, too (lens.z), 1 over far land
    vec4 x = airAlong(d, hazed(a) * fp.lens.z), y = airAlong(d, hazed(b) * near);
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
// The colour of a side of a block where it stands. Plants only read the season, and only where there is one.
vec3 farColourAt(uint i, uint side, vec3 x) {
    uint w = fp.colours.v[side < 2u ? i : FAR_FACES + 8u * i], plant = side >= 2u && w >> 24 == 0u ? 0u : fp.colours.v[FAR_PLANTS + i];
    vec3 c = vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) / 255.0;
    return farSrgb(plant == 0u || fp.colours.v[FAR_SEASONS] == 0u ? c : farTurned(c, plant, farSeason(x)));
}
#ifdef FAR_ATLAS
const float FAR_HOLE = 0.12;     // a hole in a leaf's picture shows the dark inside of the crown instead
// The block's own picture as what to multiply its mean colour with: over a whole block that is 1, so nothing changes where the pictures end.
// x: x and z from the eye, y world height; from_: how far the eye is.
float farGone(float away) { float reach = floor(fp.lens.w); return reach > 0.0 ? smoothstep(0.8 * reach, reach, away) : 1.0; }
vec3 farSkin(uint i, uint side, vec2 uv, float away, bool whole) {       // whole: no holes, they were seen through
    float gone = farGone(away);
    uint f = FAR_FACES + 8u * i + (side < 2u ? 1u : 4u), size = fp.colours.v[f + 1u];
    if (gone >= 1.0 || size == 0u) return vec3(1.0);
    vec2 texels = vec2(size & 0xFFFFu, size >> 16);
    float lod = max(max(log2(away * fp.lens.x * texels.x) + FAR_BIAS, 0.0), fract(fp.lens.w) * 4.0), most = float(textureQueryLevels(FAR_ATLAS) - 1);
    gone = max(gone, smoothstep(most, most + 1.0, lod));
    if (gone >= 1.0) return vec3(1.0);
    uint at = fp.colours.v[f], m = fp.colours.v[f + 2u];
    vec4 t = textureLod(FAR_ATLAS, (vec2(at & 0xFFFFu, at >> 16) + clamp(uv * texels, vec2(0.01), texels - 0.01)) / vec2(textureSize(FAR_ATLAS, 0)), lod);
    vec3 mean = max(farSrgb(vec3(m >> 16 & 255u, m >> 8 & 255u, m & 255u) / 255.0), vec3(0.002));
    float filled = max(float(m >> 24) / 255.0, 0.05);
    vec3 k = farSrgb(t.rgb) / mean;
    if (!whole && filled <= 0.99) k = t.a > 0.5 ? k * ((1.0 - (1.0 - filled) * FAR_HOLE) / filled) : vec3(FAR_HOLE);         // as sharp as on the loaded chunks, whose holes are cut hard, too
    return mix(min(k, vec3(4.0)), vec3(1.0), gone);
}
// A place on a side of a block, x and z from the eye.
vec2 farPlace(uint side, vec3 x) { vec3 p = vec3(x.x + fp.jitter.z, x.y, x.z + fp.jitter.w); return fract(side < 2u ? p.xz : vec2(side < 4u ? p.z : p.x, -p.y)); }
#endif
const uint FAR_WATER = 1u, FAR_SHINY = 2u, FAR_LEAF = 4u, FAR_GRASS = 8u, FAR_PLANT = 12u;      // the colours' highest byte (FarColours.java)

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
    open = above + land * (space() ? 0.1 : side == 0u ? 0.1 : side == 1u ? 0.7 : 0.45);        // in the End no land lies below: what comes from there is the planet's, and in above
    if ((kind & FAR_LEAF) != 0u) open *= LEAF_OPEN;                     // twigs shade each other
}
// Plants on the ground, too far off to be drawn: crossed pictures, of which fill is no hole. How much of the ground they hide from a ray along d.
float farCover(float fill, vec3 d) { return 1.0 - exp(-1.2 * fill * min(length(d.xz) / max(abs(d.y), 1e-3), 3.0)); }
// What falls on them: they stand upright and, as on the loaded chunks from 48 blocks on, let no light through; n: which way the one faces that is seen, 0: both, as they are seen along d.
void farStands(vec2 n, float fill, vec3 d, vec3 c, float y, FarLamp s, out vec3 sun, out vec3 open) {
    float facing;
    if (n != vec2(0.0)) facing = max(dot(n, s.dir.xz), 0.0);
    else {
        vec2 v = vec2(d.x - d.z, d.x + d.z), l = vec2(s.dir.x - s.dir.z, s.dir.x + s.dir.z) * 0.7071;
        facing = dot(abs(v), max(-sign(v) * l, 0.0)) / max(abs(v.x) + abs(v.y), 1e-4);
    }
    sun = s.full * facing * (1.0 - 0.35 * farCover(fill, s.dir));                 // they stand in each other's light
    open = (farAround(d.x > 0.0 ? 2u : 3u, y) + farAround(d.z > 0.0 ? 4u : 5u, y)) * 0.5 + mix(c, vec3(0.2), 0.5) * (farAround(0u, y) + s.full * max(s.dir.y, 0.0)) * 0.45;
}
// The top of block i with the plants on it: colour and light of both together. drawn: how many of them were looked for themselves, 0 to 1.
void farMeadow(uint i, uint kind, vec3 x, vec3 d, FarLamp s, float drawn, inout vec3 c, inout vec3 sun, inout vec3 open) {
    uint w = fp.colours.v[FAR_FACES + 8u * i + 7u];
    bool guess = (kind & FAR_PLANT) == FAR_GRASS;
    if (w >> 24 == 0u && !guess) return;
    float fill = guess ? GRASS_FILL : float(w >> 24) / 255.0;
    vec3 b = c, p = c, psun, popen;
    if (!guess) {
        b = vec3(w >> 16 & 255u, w >> 8 & 255u, w & 255u) / 255.0;
        uint plant = fp.colours.v[FAR_PLANTS + i];
        b = farSrgb(plant == 0u || fp.colours.v[FAR_SEASONS] == 0u ? b : farTurned(b, plant, farSeason(x)));
        p = max((c - b * (1.0 - fill)) / fill, vec3(0.0));
    }
    farStands(vec2(0.0), fill, d, p, x.y, s, psun, popen);
    float k = farCover(fill, d) * (1.0 - drawn);
    sun *= 1.0 - 0.6 * farCover(fill, s.dir);
    vec3 both = max(mix(b, p, k), vec3(1e-4));
    sun = mix(b * sun, p * psun, k) / both;
    open = mix(b * open, p * popen, k) / both;
    c = both;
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
uint farTop(uint tile, uvec2 c) { uint m = farMorton(c), pair = fp.heights.v[tile * 2730u + (m >> 1)]; pair = (m & 1u) != 0u ? pair >> 16 : pair & 0xFFFFu; return farCave ? pair : pair & 4095u; }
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
// How much of the sky the land around leaves a block (FarLayout.shade): little between the crowns of a wood, all of it on open land.
const float FAR_HIDDEN = 0.12;    // what still comes in where it sees none
float farOpen(uint shade) { return mix(1.0, FAR_HIDDEN, float(shade) / 14.0); }
float farMirror(float down) { return 0.02 + 0.98 * pow(1.0 - max(down, 0.08), 5.0); }

// The sea of far land with its waves (sea.comp), t blocks along d. n: of the wave; rough: the variance of the slopes not in it; bed: blocks of water over the ground (below 0: nobody knows, deep), ground: its colour; foam: its share, and how much is left of it.
vec3 farSea(vec3 d, float t, vec3 n, float rough, float fine, float bed, uint ground, vec2 foam, float high) {
    vec3 x = d * t, in_ = refract(d, n, 1.0 / 1.333), r = waterMirrored(d, n, rough);
    x.y = fp.eye.w + t * (d.y + fp.bend.x * dot(d.xz, d.xz) * t);
    FarLamp s = farSky();
    vec3 over = fp.sea.w > 0.0 && abs(x.y - fp.eye.w - fp.sea.x) < fp.sea.y + 1.0 ? vec3(x.x, max(x.y, fp.eye.w + fp.sea.x), x.z) : x;       // the land's own sea is flat: a trough lies below it, as if buried
    Water w = waterOf(waterWhat(x.xz));
    vec2 aside = waterLies(d, s.dir, high) + (over.y - x.y) * s.dir.xz / max(s.dir.y, 0.12);
    float lit = s.dir.y > 0.0 && t < fp.bend.w * SHADOWS && max(s.full.r, s.full.g) > 1e-7 ? farLit(over + vec3(aside.x, 1.0, aside.y), s.dir) : 1.0;
    lit *= cloudShade(x) * fogOnLand(x);
    vec3 up = farAround(0u, x.y), sum = waterGlow(w, in_, s.dir, s.full * lit * waterThrough(d, n, s.dir, w, t * fp.lens.x, rough) * smoothstep(-0.02, 0.05, s.dir.y), up, 0.0, bed < 0.0 ? 1e4 : bed / max(-in_.y, 0.05)) * WATER_OUT;
    if (bed >= 0.0 && ground != 0u) sum += farColour(ground) * exp(-w.see * (bed / max(-in_.y, 0.05)))
        * (up * exp(-w.lit * (bed * WATER_SKY)) + s.full * (lit * max(s.dir.y, 0.0)) * exp(-w.lit * (bed * waterSlant(s.dir.y))));
    vec3 seen = skyOver(r, x.y, texelFetch(air, ivec3(6, 0, AIR_SIDES), 0).rgb, skyPicture, airSkyRound(r)).rgb;
    float clear = 1e5;
#ifndef FAR_SKY_MIRROR
    FarHit m;
    if (farWalk(over + vec3(0.0, 0.5, 0.0), r, 0.0, fp.bend.w, m) && (fp.colours.v[m.colour] >> 24 & FAR_WATER) == 0u) {
        uint mk = fp.colours.v[m.colour] >> 24;
        vec3 mc = farColourAt(m.colour, m.side, x + r * m.t), msun, mopen;
        farFalls(FAR_NORMAL[m.side], m.side, mk, mc, x.y, s, msun, mopen);
        float glow = float(mk >> 4) / 15.0;
        seen = mix(seen, mc * (mopen + msun * cloudShade(x + r * m.t) + farLamps(farAt, farWide, x.y + r.y * m.t - fp.bend.z, m.side) + FAR_EMIT * glow * glow), airAlong(r, m.t).a);
        clear = m.t;
    }
#endif
    vec4 fog = fogAlong(x, r, clear, s.dir, s.full);
    seen = seen * fog.a + fog.rgb;
    vec3 full = s.full * (lit * smoothstep(-0.02, 0.05, s.dir.y));
    if (foam.y > 0.0) sum += foamUnder(foam.y, s.dir, full, up);
    sum = mix(sum, seen, waterMirrorRough(max(-dot(d, n), 0.0), rough)) + s.full * (lit * waterGlitter(d, n, s.dir, rough, fine, t));
    return foam.x > 0.0 ? mix(sum, foamLit(n, s.dir, full, up), FOAM_HIDES * foam.x) : sum;
}

// o, d, h, from as in farSee; what h left in farUnder is needed, too.
vec3 farLight(vec3 o, vec3 d, FarHit h, float from) {
    if (farCave) {      // no sky down here: lamps, lava and what glows
        if (h.colour == 0u) return vec3(0.0);
        float y = o.y + h.t * (d.y + fp.bend.x * dot(d.xz, d.xz) * h.t) - fp.bend.z, shine = float(fp.colours.v[h.colour] >> 28) / 15.0;
        return farColourAt(h.colour, h.side, o + d * h.t) * (farCaveLit(farAt >> 12u, vec3(float(farEven(farAt & 4095u)) + 0.5, y, float(farEven((farAt & 4095u) >> 1u)) + 0.5) + FAR_NORMAL[h.side] * vec3(4.0 / farWide + 0.5, 6.0, 4.0 / farWide + 0.5)) * (FAR_CAVE_SIDE[h.side] * FAR_CAVE_BOUNCE) + FAR_EMIT * shine * shine);
    }
    if (!farInWater && from > 0.0 && h.t <= from + 1e-3 && h.deep > 8.0) { farCave = fp.origin[0].z > 0; return vec3(0.0); }       // land cut open where the loaded chunks end: inside it is dark
    if (h.side >= 2u && h.deep < 1.0 && (fp.colours.v[h.colour] >> 24 & 1u) != 0u) h.side = 0u;       // loaded water ends a ninth of a block lower: no edge there
    vec3 n = FAR_NORMAL[h.side], x = o + d * h.t, sun, open;
    x.y += fp.bend.x * dot(d.xz, d.xz) * h.t * h.t;
    x += n * max(0.02, h.t * 2e-5);
    uint kind = fp.colours.v[h.colour] >> 24, under = farUnder, at = farAt, hidden = farShade;
    float wide = farWide;
    vec3 c = farColourAt(h.colour, h.side, x);
#ifdef FAR_ATLAS
    float away = length(vec3(x.x, x.y - fp.eye.w, x.z));
    vec2 place = farPlace(h.side, x);
    bool plant = (kind & FAR_PLANT) == FAR_PLANT;
#ifdef FAR_DRAWN
    if (plant) place = farPlantUv;
#endif
    vec3 skin = fp.lens.w > 0.0 && (kind & (FAR_WATER | FAR_SHINY)) == 0u ? farSkin(h.colour, h.side, place, away, plant) : vec3(1.0);
#else
    const vec3 skin = vec3(1.0);
#endif
    FarLamp s = farSky();
    bool top = h.side == 0u, water = (kind & FAR_WATER) != 0u && top;
#ifdef FAR_DRAWN
    float drawn = fp.lens.w > 0.0 && wide <= 1.0 ? 1.0 - farGone(away) : 0.0;
    if (plant) farStands(farPlantN, float(fp.colours.v[FAR_FACES + 8u * h.colour + 3u] >> 24) / 255.0, d, c, x.y, s, sun, open);
    else {
#else
    const float drawn = 0.0;
    {
#endif
        farFalls(n, h.side, kind, c, x.y, s, sun, open);
        if (top) farMeadow(h.colour, kind, x, d, s, drawn, c, sun, open);
    }
    float glow = float(kind >> 4) / 15.0, slope = d.y + 2.0 * fp.bend.x * dot(d.xz, d.xz) * h.t;        // the ray has bent on its way: the land there lies flat
    vec3 share;
    float steps = farInWater || glow > 0.0 || (kind & FAR_WATER) != 0u || (kind & FAR_PLANT) == FAR_PLANT ? 0.0 : farSteps(at, wide, d, slope, h, share);
    float lit = 1.0;        // one ray to the sun for the side that was hit and for the slope it is part of
    float sees = farInWater || water ? 1.0 : farOpen(hidden);
    open *= sees;
    if (h.t >= fp.bend.w * SHADOWS) lit = smoothstep(FAR_HIDDEN, 0.5, sees);       // no ray there: at least the ground of a wood stays dark
    else if ((dot(n, s.dir) > 0.0 && steps < 1.0 || steps > 0.0) && s.dir.y > 0.0 && max(s.full.r, s.full.g) > 1e-7) lit = farLit(x, s.dir);
    lit *= cloudShade(x) * fogOnLand(x);
    sun *= lit;
    open += farLamps(at, wide, x.y - fp.bend.z, h.side);
    c *= skin;             // only now: what the land around throws back is no single texel
    if (farInWater) {       // the bed under loaded water that ends here: light comes down to it through the water
        Water w = waterOf(waterWhat(x.xz));
        return c * (open * exp(-w.lit * (h.deep * WATER_SKY)) + sun * exp(-w.lit * (h.deep * waterSlant(s.dir.y))));
    }
    vec3 sum = c * (open + sun + FAR_EMIT * glow * glow);
    if (steps > 0.0) {
        uint first = fp.runs.v[fp.runBase.v[2u * (at >> 12u)] + (fp.columns.v[at] & 0xFFFFFu)];
        if (first >> 28 == 15u) { uint q = fp.runBase.v[2u * (at >> 12u)] + (fp.columns.v[at] & 0xFFFFFu) + 1u; first = fp.runs.v[q]; if (first >> 28 == 15u) first = fp.runs.v[q + 1u]; }
        first = first >> 12 & 0xFFFFu;
        vec3 mean = vec3(0.0), s1, o1, lamps = farLamps(at, wide, x.y - fp.bend.z, 0u);
        uint k1 = fp.colours.v[first] >> 24;
        for (uint i = 0u; i < 3u; i++) {
            if (share[i] <= 0.0) continue;
            uint side = i == 0u ? 0u : i == 1u ? (d.x > 0.0 ? 2u : 3u) : (d.z > 0.0 ? 4u : 5u);
            vec3 ground = farColourAt(first, side, x);
            farFalls(FAR_NORMAL[side], side, k1, ground, x.y, s, s1, o1);
            if (i == 0u) farMeadow(first, k1, x, d, s, drawn, ground, s1, o1);
            mean += share[i] * ground * (s1 * lit + o1 * sees + lamps);
        }
        sum = mix(sum, mean, steps);
    }
    if (water) {            // the bed of its own column through as much water as lies on it
        float depth = max(0.0, x.y - (float(under & 4095u) + fp.bend.z));
        float seen = depth * waterSlant(d.y), slant = waterSlant(s.dir.y);
        Water w = waterOf(waterWhat(x.xz));
        vec3 bed = (under >> 12 & 0xFFFFu) == 0u ? vec3(0.0) : farColour(under >> 12 & 0xFFFFu);
        sum = bed * exp(-w.see * seen) * (open * exp(-w.lit * (depth * WATER_SKY)) + sun * exp(-w.lit * (depth * slant)))
            + waterGlow(w, waterBent(d), s.dir, s.full * lit * smoothstep(-0.02, 0.05, s.dir.y), farAround(0u, x.y), 0.0, seen);       // as water_glow.comp, or the edge shows
    }
    if (water || (kind & FAR_SHINY) != 0u && top) {
        vec3 r = normalize(vec3(d.x, max(-slope, 0.004), d.z)), up_ = normalize(vec3(d.x, max(-d.y, 0.02), d.z)), seen = skyOver(up_, x.y, texelFetch(air, ivec3(6, 0, AIR_SIDES), 0).rgb, skyPicture, airSkyRound(up_)).rgb;
#ifndef FAR_SKY_MIRROR
        FarHit m;
        if (water && farWalk(x, r, 0.0, fp.bend.w, m)) {
            uint mk = fp.colours.v[m.colour] >> 24;
            vec3 mc = farColourAt(m.colour, m.side, x + r * m.t), msun, mopen;
            farFalls(FAR_NORMAL[m.side], m.side, mk, mc, x.y, s, msun, mopen);
            msun *= cloudShade(x + r * m.t);
            mopen += farLamps(farAt, farWide, x.y + r.y * m.t - fp.bend.z, m.side);
            float mg = float(mk >> 4) / 15.0, passes = airAlong(r, m.t).a;
            seen = (mk & FAR_WATER) != 0u ? seen : mix(seen, mc * (mopen + msun + FAR_EMIT * mg * mg), passes);
        }
#endif
        sum = mix(sum, seen, water ? waterMirror(max(-slope, 0.02)) : farMirror(-slope));
    }
    return sum;
}
