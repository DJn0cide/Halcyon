// The radiance cache (docs/plans/M5/radiance-cache.md, RadianceCache.java): light that arrives on the faces of blocks, kept in a hash table between frames.
// A cell is a cube of 1, 2 or 4 blocks (by distance) and one of six directions. Where a bounce lands the shading pass reads the cell instead of casting a
// lamp's and the sun's ray, and by that asks for it: cells asked for get new samples before the next frame is shaded (CACHE_UPDATE in shade.comp).
// Kept: radiance a white matte surface there would send out, so what is seen of it is albedo x light. Never 0 once known (0: not known yet).
// view: which lamps (and groups of them) an area of 8, 16 or 32 blocks can see: check (16 bits), rays sent there (8), rays that arrived (8)
struct RcHot { uint key; uint show; uint asked; uint at; };   // check of the full key, light (packLight), last frame asked (16 bits) + normal (7 + 7) + RC_SETTLED, place
struct RcCold { float r, g, b; uint n; float fr, fg, fb; float m2; uint at; float lr, lg, lb; };   // mean, samples (8 bits), pairs of samples of far lamps (8), frame of the last (16), short mean, mean of squared luminance, place, light of far lamps
const uint RC_CELLS = 1u << 18u, RC_LIST = 1u << 17u, RC_EVENTS = 16u, RC_NONE = 0xFFFFFFFFu, RC_VIEWS = 1u << 19u;
layout(set = 0, binding = 26, std430) buffer Cache {
    uint count[2]; uint now; uint budget; uint settled[2]; uint sunJumped; uint pad; vec4 event[RC_EVENTS]; uvec4 eventInfo[RC_EVENTS]; uvec4 stats;   // xyz (wrapped), radius (0: a lamp of level z); frame, samples left after it
    RcHot hot[RC_CELLS]; RcCold cold[RC_CELLS]; uint list[2u * RC_LIST]; uint far[RC_CELLS]; uint view[RC_VIEWS];   // list: cells asked for, those with much to learn from the front (count), settled ones from the back (settled). far: light of lamps beyond their reach (packLight; also part of show)
} rc;

#ifdef RC_STATS
void rcStat(uint i) { if (((gl_GlobalInvocationID.x | gl_GlobalInvocationID.y) & 7u) == 0u) atomicAdd(rc.stats[i], 1u); }   // one pixel of 64
#else
void rcStat(uint i) {}
#endif
const uint RC_SETTLED = 1u << 30u;
// Size of the cells (0, 1, 2: 1, 2, 4 blocks) at a distance. Around a change of size both are used, more and more the new one (random: 0 to 1):
// a whole ring of new cells at once would show as a circle around the camera
uint rcSize(float dist, float random) { dist *= 0.88 + 0.24 * random; return dist < 32.0 ? 0u : dist < 80.0 ? 1u : 2u; }

uint rcAsk(uint now, vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    ivec2 o = ivec2(round((n.z >= 0.0 ? n.xy : (1.0 - abs(n.yx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.y >= 0.0 ? 1.0 : -1.0)) * 63.0));
    return now | uint(o.x & 127) << 16u | uint(o.y & 127) << 23u;
}
vec3 rcNormal(uint asked) { return octDecode(vec2(float(int(asked << 9u) >> 25), float(int(asked << 2u) >> 25)) / 63.0); }

// Where the cell of the point w (wrapped) with normal n is kept: first of its four places, check of its full key
uint rcPlace(vec3 w, vec3 n, uint level, out uint key) {
    vec3 a = abs(n);
    uvec3 b = (uvec3(ivec3(floor(w - n * 0.02))) & 4095u) >> level;
    uint axis = a.y >= max(a.x, a.z) ? 1u : a.x > a.z - 0.05 ? 0u : 2u;   // the margin: a plant's diagonal must not fall to either side
    uint k1 = b.x | b.y << 12u | b.z << 24u, k2 = b.z >> 8u | axis << 4u | (n[axis] < 0.0 ? 64u : 0u) | level << 7u;
    key = pcg(k2 + pcg(k1 ^ 0x9E3779B9u)) | 1u;
    return pcg(k1 + pcg(k2)) & (RC_CELLS - 4u);
}
// The cell of that size at the place w, if there is one with light to show
uint rcFind(vec3 w, vec3 n, uint level) {
    uint key, first = rcPlace(w, n, level, key);
    for (uint i = first; i < first + 4u; i++) if (rc.hot[i].key == key) return rc.hot[i].show != 0u ? i : RC_NONE;
    return RC_NONE;
}
uint gCell = RC_NONE;   // the cell the last rcRead found or made

// The light known for the surface point p (TLAS space) with normal n, and asks for its cell. False: nothing known yet.
// p stands RC_OFF off the surface, back toward where it was seen from: exactly on it, at the foot of a wall, rounding took it for a place inside the block beside.
const float RC_OFF = 0.008;
bool rcRead(vec3 p, vec3 n, uint level, out vec3 light) {
    light = vec3(0.0);
    vec3 w = p + lights.origin.xyz;
    gCell = RC_NONE;
    uint key, first = rcPlace(w, n, level, key), settled = 0u;
    uint now = rc.now & 0xFFFFu, c = RC_NONE, old = RC_NONE, age = 0u;
    for (uint i = first; i < first + 4u; i++) {
        uint k = rc.hot[i].key;
        if (k == key) { c = i; break; }
        uint since = k == 0u ? 0x10000u : (now - rc.hot[i].asked) & 0xFFFFu;
        if (since > age) { age = since; old = i; }
    }
    if (c == RC_NONE) {   // a new cell takes an empty place or the one nobody asked for the longest
        if (age < 20u) return false;
        uint had = rc.hot[old].key;
        rc.hot[old].show = 0u;
        rc.far[old] = 0u;
        rc.cold[old].n = 0u;
        if (atomicCompSwap(rc.hot[old].key, had, key) != had) return false;
        rc.hot[old].asked = rcAsk(now, n);
        c = gCell = old;
    } else {
        gCell = c;
        uint s = rc.hot[c].show;
        light = unpackLight(s);
        uint was = rc.hot[c].asked;
        settled = was & RC_SETTLED;
        if ((was & 0xFFFFu) == now) return s != 0u;
        if ((atomicExchange(rc.hot[c].asked, rcAsk(now, n) | settled) & 0xFFFFu) == now) return s != 0u;
    }
    uint f = now & 1u, at = settled == 0u ? atomicAdd(rc.count[f], 1u) : atomicAdd(rc.settled[f], 1u);
    if (at + (settled == 0u ? rc.settled[f] : rc.count[f]) < RC_LIST) {
        uvec3 q = uvec3(ivec3(floor(w * 512.0))) & 0x1FFFFFu;
        rc.hot[c].at = q.x | q.z << 21u;
        rc.cold[c].at = q.y | (q.z >> 11u) << 21u;
        rc.list[f * RC_LIST + (settled == 0u ? at : RC_LIST - 1u - at)] = c;
    }
    return rc.hot[c].show != 0u;
}

// Light of far lamps on a surface seen: its own cell is asked for, one a random step of up to half a cell away along the surface is read (it blends the cells)
uint rcFar(vec3 p, vec3 n, vec3 u) {
    vec3 known;
    uint level = rcSize(distance(p, F.camPos.xyz), u.z);
    rcRead(p, n, level, known);
    uint c = gCell;
    vec3 an = abs(n);
    if (max(an.x, max(an.y, an.z)) < 0.99) return c == RC_NONE ? 0u : rc.far[c];   // a plant: next to it stands another with a light of its own
    vec3 t, b;
    basis(n, t, b);
    vec3 w = p + lights.origin.xyz + (t * (u.x - 0.5) + b * (u.y - 0.5)) * float(1u << level);
    uint beside = rcFind(w, n, level);
    if (beside != RC_NONE) c = beside;
    return c == RC_NONE ? 0u : rc.far[c];
}
