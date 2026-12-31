// The small waves at a place (docs/plans/V2/water.md, "Waves"): as strong as the wind there, not at the eye. The including shader has gusts.glsl and declares smallMap.
// How wide a pixel lies on the water, its length counted in: the long waves blur by that
float smallLong(float down) { return pow(max(abs(down), 0.02), -0.75); }

// Slopes out of a tile without its repeating: the plane is cut into triangles, each corner takes the tile from somewhere else and turned a little, for the same few directions everywhere weave
// a mesh one sees from high up. Between the corners they blend so that the waves stay as steep. rel: from the corner, in tiles
vec4 smallPatch(int i, ivec2 c, vec2 rel) {
    uint h = smallHash(c & 127);
    float a = 0.9 * (float(h >> 8 & 255u) / 255.0 - 0.5), si = sin(a), co = cos(a);
    vec4 g = textureLod(smallMap, vec3(vec2(co * rel.x - si * rel.y, si * rel.x + co * rel.y) + smallPart(h), float(i)), 0.0);
    if (i > 2) return g;             // heights
    return vec4(co * g.x + si * g.y, co * g.y - si * g.x, co * g.z + si * g.w, co * g.w - si * g.z);
}
vec4 smallTileAt(int i, vec2 v) {
    vec2 s = vec2(v.x - 0.5 * v.y, v.y), f = fract(s), r = vec2(f.x + 0.5 * f.y, f.y);
    ivec2 c = ivec2(floor(s));
    bool upper = f.x + f.y >= 1.0;
    vec3 w = upper ? vec3(f.x + f.y - 1.0, 1.0 - f.x, 1.0 - f.y) : vec3(1.0 - f.x - f.y, f.y, f.x);
    w = max(w * w - 0.01, 0.0);          // a corner that gives next to nothing is not looked at: every fifth
    vec4 sum = vec4(0.0);
    if (w.x > 0.0) sum += w.x * smallPatch(i, upper ? c + 1 : c, upper ? r - vec2(1.5, 1.0) : r);
    if (w.y > 0.0) sum += w.y * smallPatch(i, c + ivec2(0, 1), r - vec2(0.5, 1.0));
    if (w.z > 0.0) sum += w.z * smallPatch(i, c + ivec2(1, 0), r - vec2(1.0, 0.0));
    return sum / length(w);
}
vec4 smallTile(int i, vec2 p) { int t = i % 3; return smallTileAt(i, wp.smallAt[t].xy + p * wp.smallAt[t].z); }

// How much of the wind reaches water at p, y blocks over the eye, and log2 of the blocks it came over water. sea: far out where nobody has looked it is wide.
vec2 shelterAt(vec2 p, float y, bool sea) {
    vec2 open_ = vec2(1.0, sea ? 11.5 : 8.0), q = wp.shelterAt.xy + p * wp.shelterAt.z, f = fract(q), e = min(q, float(SHELTER - 1) - q);
    float in_ = clamp(min(e.x, e.y) / 6.0, 0.0, 1.0);
    if (in_ <= 0.0) return open_;
    int at = int(q.y) * SHELTER + int(q.x);
    vec2 sum = vec2(0.0);
    float known = 0.0;
    for (int k = 0; k < 4; k++) {
        uint c = wp.shelter[at + (k & 1) + (k >> 1) * SHELTER], level = c >> 16;
        float w = ((k & 1) != 0 ? f.x : 1.0 - f.x) * ((k >> 1) != 0 ? f.y : 1.0 - f.y);
        if (level == 65535u) { sum += w * open_; known += w; continue; }
        if (level == 0u || abs(float(level) - 1024.0 - 0.11 - wp.shelterAt.w - y) > 1.2) continue;          // land, or other water above this
        sum += w * vec2(float(c & 255u) / 255.0, float(c >> 8 & 255u) / 21.0);
        known += w;
    }
    sum.y /= max(known, 1e-3);
    return mix(open_, sum, in_);
}

// Slopes of the small waves at p (from the eye; y blocks over it), z: the variance of those no pixel shows, w: of all. Every wave keeps its true size however far it is: longer ones in place of
// those too fine to see looked like another lake from high up (user, 2026-12-30). d: the ray, wide: a pixel across it. On the water a pixel is long and narrow, so its length is looked at in
// up to LOOKS places: the waves that lie along it stay sharp LOOKS times as far as with one look as wide as the pixel is long.
// smallFine: how far the normal turns within the pixel. Only the sun's glow knows it: it spreads the disc by that much and no more, so close by the sun is as sharp as in a mirror (user, 2026-12-30).
// Ripples shorter than the finest tile has, a hand's width and less, count only where a pixel is as wide as they are
float smallFine;
vec2 smallRide;         // how far they have moved the water sideways there, blocks: what lies on it goes along (foam)
float smallHigh;        // how high they stand there, blocks: shadows lie on that (waterLies)
const float LOOKS = 4.0;
const float MIDDLE[3] = float[](0.4, 1.7, 6.5), NEEDS[3] = float[](5.0, 8.0, 11.0), SHORTEST[3] = float[](0.17, 0.75, 3.2);         // blocks from crest to crest; log2 of the way over water they need to grow
float smallAll;         // variance of all slopes there
vec3 smallHalf;         // that of half a tile's
// How strong they are at p; false: there are none. First of all
bool smallWind(vec2 p, float y, float wide, bool sea) {
    smallFine = smallHigh = smallAll = 0.0;
    smallRide = vec2(0.0);
    smallHalf = vec3(0.0);
    vec2 there = shelterAt(p, y, sea);
    vec3 wind = windAt(p);
    float u = length(wind.xy) * there.x;
    if (u < 0.3) return false;
    u *= max(1.0 + clamp(1.1 * (wind.z - 0.25), 0.0, 0.8) * gustAt(p, wide), 0.1);
    u *= patchAt(p, u, wide);
    float longest = 0.8 * u * u;          // the longest waves this wind can raise
    smallAll = (0.003 + 0.00512 * u) * smoothstep(0.7, 2.5, u);        // Cox and Munk 1954
    for (int i = 0; i < 3; i++) {
        float grown = MIDDLE[i] / max(longest, 1e-3);
        smallHalf[i] = 0.5 * smallAll * wp.smallAt[i].w / (1.0 + grown * grown) * exp2(min(there.y - NEEDS[i], 0.0));
    }
    return true;
}
vec4 smallSeen(vec2 p, vec3 d, float wide) {
    float all_ = smallAll, whole = wp.wind.w * all_, long_ = wide / max(abs(d.y), 0.02), over = whole * smoothstep(0.02, 0.2, long_);
    smallFine = 0.06 * all_ * smoothstep(0.02, 0.2, long_);
    vec2 slope = vec2(0.0), way = d.xz / max(length(d.xz), 1e-4);
    for (int i = 0; i < 3; i++) {
        float half_ = smallHalf[i];
        whole += 2.0 * half_;
        float looks = clamp(ceil(long_ / (0.3 * SHORTEST[i])), 1.0, LOOKS);
        vec2 size = SHORTEST[i] * vec2(1.0, 2.1), shown = 1.0 - smoothstep(vec2(0.2), vec2(0.75), max(wide, long_ / looks) / size);      // two pixels a wave are the least that show it: more of them weave patterns
        if (looks > 1.0) { vec2 l = 1.6 * long_ / size; over += dot(half_ * shown * shown, 1.0 - inversesqrt(1.0 + l * l)); }       // the waves across the pixel's length cancel out in it (middle ones: twice the shortest)
        over += dot(vec2(half_), 1.0 - shown * shown);
        vec2 turns = shown * (4.2 * long_ / looks) / size;        // 2 pi over the half's middle wave
        smallFine += half_ * dot(turns, turns) / 12.0;
        if (shown.y <= 0.0 || half_ < 1e-6) continue;
        vec4 g = vec4(0.0);
        for (float k = 0.5; k < looks; k++) g += smallTile(i, p + way * (long_ * (k / looks - 0.5)));
        g *= sqrt(2.0 * half_) / looks;
        if (i > 0) smallHigh += sqrt(2.0 * half_) * dot(smallTile(i + 3, p).xy, shown);          // the finest stand a hair high
        slope += g.xy * shown.x + g.zw * shown.y;
        smallRide += (g.xy * shown.x + 2.1 * g.zw * shown.y) * (0.22 * SHORTEST[i]);         // deep water's circles: slope / 2 pi times the wave's length
    }
    return vec4(slope, over, whole);
}
vec4 smallAt(vec2 p, float y, vec3 d, float wide, bool sea) { return smallWind(p, y, wide, sea) ? smallSeen(p, d, wide) : vec4(0.0); }

// The small waves' height (user, 2026-12-31: as in the photos, where they hide one another), those of the two longer tiles, 0.75 to 12 blocks. much: how strong each tile is, after smallWind;
// long_: a pixel's length on the water: where it holds a whole wave, height does no good
float limitOf(int first, int across, vec2 at) {
    vec2 q = clamp(at, vec2(0.0), vec2(float(across) - 1.001)), f = fract(q);
    int i = first + int(q.y) * across + int(q.x);
    return mix(mix(wp.limits[i], wp.limits[i + 1], f.x), mix(wp.limits[i + across], wp.limits[i + across + 1], f.x), f.y);
}
vec2 chopShown(float long_) { return 1.0 - smoothstep(vec2(0.15), vec2(0.6), long_ / (2.1 * vec2(SHORTEST[1], SHORTEST[2]))); }
vec2 chopMuch(float long_) { return sqrt(2.0 * smallHalf.yz) * chopShown(long_); }
// For real (wave_chop.comp): blocks a point of its two squares, how far they go, and how much of them the depth at p allows: over shallows and around what stands in the sea they only look high
const float CHOP_FAR = 120.0;
float chopStep(int c) { return c == 0 ? 0.25 : 0.5; }
float chopDeep(vec2 p) { return smoothstep(0.1, 1.0, limitOf(0, SEA_NEAR, wp.limitAt[0].xy + p * wp.limitAt[0].z)); }
float chopAt(vec2 p, vec2 much) {
    float h = 0.0;
    if (much.x > 0.002) h += much.x * dot(smallTile(4, p).xy, vec2(1.0));
    if (much.y > 0.002) h += much.y * dot(smallTile(5, p).xy, vec2(1.0));
    return clamp(h, -wp.chop.x, wp.chop.x);
}
// How far along d from p, where the ray meets the surface without them, it meets them (slope: of that surface). Only the look: what is there stays where it is
float chopMeets(vec2 p, vec3 d, vec2 slope, vec2 much) {
    float c = dot(slope, d.xz) - d.y, side = c < 0.0 ? -1.0 : 1.0, flat_ = length(d.xz), high = min(wp.chop.x, 2.0 * much.x * 0.3 + 2.6 * much.y);
    c = max(abs(c), 0.01);
    float reach = min(high / c, 8.0 / max(flat_, 0.01)), low = reach * c / high, before = -reach, gapBefore = high * low;       // low: at flat looks they are held down, so the way stays short
    int n = clamp(int(ceil(2.0 * reach * flat_ / 0.4)), 2, 8);
    for (int i = 1; i <= n; i++) {
        float t = reach * (2.0 * float(i) / float(n) - 1.0), gap = -c * t - side * low * clamp(chopAt(p + d.xz * t, much), -high, high);
        if (gap <= 0.0) return before + (t - before) * gapBefore / max(gapBefore - gap, 1e-5);
        before = t;
        gapBefore = gap;
    }
    return before;
}
// A side that faces away is hidden behind one that does not: what one sees there leans toward the eye as much. all_: how steep the waves are says how flat a look at them can be
vec3 waveLeaned(vec3 n, vec3 d, float rough, float all_) {
    float away = dot(n, d), least = 0.0004 + 0.25 * (rough + all_);
    return normalize(n - d * (away + sqrt(away * away + least)));
}
