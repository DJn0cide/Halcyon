// The radiance cache (docs/plans/M5/radiance-cache.md, RadianceCache.java): light that arrives on the faces of blocks, kept in a hash table between frames.
// A cell is a cube of 1, 2 or 4 blocks (by distance) and one of six directions. Where a bounce lands the shading pass reads the cell instead of casting a
// lamp's and the sun's ray, and by that asks for it: cells asked for get new samples before the next frame is shaded (CACHE_UPDATE in shade.comp).
// Kept: radiance a white matte surface there would send out, so what is seen of it is albedo x light. Never 0 once known (0: not known yet).
struct RcHot { uint key; uint show; uint asked; uint at; };   // check of the full key, light (packLight), last frame asked (16 bits) + normal (8 + 8), place
struct RcCold { float r, g, b; uint n; float fr, fg, fb; float m2; uint at; float lr, lg, lb; };   // mean, samples (8 bits), pairs of samples of far lamps (8), frame of the last (16), short mean, mean of squared luminance, place, light of far lamps
const uint RC_CELLS = 1u << 18u, RC_LIST = 1u << 17u, RC_EVENTS = 16u, RC_NONE = 0xFFFFFFFFu;
layout(set = 0, binding = 26, std430) buffer Cache {
    uint count[2]; uint now; uint budget; vec4 event[RC_EVENTS]; uvec4 eventInfo[RC_EVENTS]; uvec4 stats;   // xyz (wrapped), radius (0: a lamp of level z); frame, samples left after it
    RcHot hot[RC_CELLS]; RcCold cold[RC_CELLS]; uint list[2u * RC_LIST]; uint far[RC_CELLS];   // far: light of lamps beyond their reach (packLight; also part of show)
} rc;

#ifdef RC_STATS
void rcStat(uint i) { if (((gl_GlobalInvocationID.x | gl_GlobalInvocationID.y) & 7u) == 0u) atomicAdd(rc.stats[i], 1u); }   // one pixel of 64
#else
void rcStat(uint i) {}
#endif
float rcSize(float dist) { return dist < 32.0 ? 0.0 : dist < 80.0 ? 1.0 : 2.0; }

uint rcAsk(uint now, vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    ivec2 o = ivec2(round((n.z >= 0.0 ? n.xy : (1.0 - abs(n.yx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.y >= 0.0 ? 1.0 : -1.0)) * 127.0));
    return now | uint(o.x & 255) << 16u | uint(o.y & 255) << 24u;
}

// Where the cell of the point w (wrapped) with normal n is kept: first of its four places, check of its full key
uint rcPlace(vec3 w, vec3 n, uint level, out uint key) {
    vec3 a = abs(n);
    uvec3 b = (uvec3(ivec3(floor(w - n * 0.02))) & 4095u) >> level;
    uint axis = a.y >= max(a.x, a.z) ? 1u : a.x > a.z - 0.05 ? 0u : 2u;   // the margin: a plant's diagonal must not fall to either side
    uint k1 = b.x | b.y << 12u | b.z << 24u, k2 = b.z >> 8u | axis << 4u | (n[axis] < 0.0 ? 64u : 0u) | level << 7u;
    key = pcg(k2 + pcg(k1 ^ 0x9E3779B9u)) | 1u;
    return pcg(k1 + pcg(k2)) & (RC_CELLS - 4u);
}
uint gCell = RC_NONE;   // the cell the last rcRead found or made

// The light known for the surface point p (TLAS space) with normal n, and asks for its cell. False: nothing known yet.
bool rcRead(vec3 p, vec3 n, out vec3 light) {
    light = vec3(0.0);
    vec3 w = p + lights.origin.xyz;
    gCell = RC_NONE;
    uint level = uint(rcSize(distance(p, F.camPos.xyz)));
    uint key, first = rcPlace(w, n, level, key);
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
        if ((rc.hot[c].asked & 0xFFFFu) == now) return s != 0u;
        if ((atomicExchange(rc.hot[c].asked, rcAsk(now, n)) & 0xFFFFu) == now) return s != 0u;
    }
    uint at = atomicAdd(rc.count[now & 1u], 1u);
    if (at < RC_LIST) {
        uvec3 q = uvec3(ivec3(floor(w * 512.0))) & 0x1FFFFFu;
        rc.hot[c].at = q.x | q.z << 21u;
        rc.cold[c].at = q.y | (q.z >> 11u) << 21u;
        rc.list[(now & 1u) * RC_LIST + at] = c;
    }
    return rc.hot[c].show != 0u;
}

// Light of far lamps on a surface seen: its own cell is asked for, one a random step of up to half a cell away along the surface is read (it blends the cells)
uint rcFar(vec3 p, vec3 n, vec2 u) {
    vec3 known;
    rcRead(p, n, known);
    uint c = gCell, level = uint(rcSize(distance(p, F.camPos.xyz))), key;
    vec3 an = abs(n);
    if (max(an.x, max(an.y, an.z)) < 0.99) return c == RC_NONE ? 0u : rc.far[c];   // a plant: next to it stands another with a light of its own
    vec3 t, b;
    basis(n, t, b);
    vec3 w = p + lights.origin.xyz + (t * (u.x - 0.5) + b * (u.y - 0.5)) * float(1u << level);
    uint first = rcPlace(w, n, level, key);
    for (uint i = first; i < first + 4u; i++) if (rc.hot[i].key == key) { if (rc.hot[i].show != 0u) c = i; break; }
    return c == RC_NONE ? 0u : rc.far[c];
}
