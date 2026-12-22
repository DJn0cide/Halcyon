// The radiance cache (docs/plans/M5/radiance-cache.md, RadianceCache.java): light that arrives on the faces of blocks, kept in a hash table between frames.
// A cell is a cube of 1, 2 or 4 blocks (by distance) and one of six directions. Where a bounce lands the shading pass reads the cell instead of casting a
// lamp's and the sun's ray, and by that asks for it: cells asked for get new samples before the next frame is shaded (CACHE_UPDATE in shade.comp).
// Kept: radiance a white matte surface there would send out, so what is seen of it is albedo x light. Never 0 once known (0: not known yet).
struct RcHot { uint key; uint show; uint asked; uint at; };   // check of the full key, light (packLight), last frame asked (16 bits) + normal (8 + 8), place
struct RcCold { float r, g, b; uint n; float fr, fg, fb; float m2; uint at; uint spare; };   // mean, samples (16 bits) + frame of the last (16), short mean, mean of squared luminance, place
const uint RC_CELLS = 1u << 18u, RC_LIST = 1u << 17u, RC_EVENTS = 16u, RC_NONE = 0xFFFFFFFFu;
layout(set = 0, binding = 26, std430) buffer Cache {
    uint count[2]; uint now; uint budget; vec4 event[RC_EVENTS]; uvec4 eventInfo[RC_EVENTS]; uvec4 stats;   // xyz (wrapped), radius; frame, samples left after it
    RcHot hot[RC_CELLS]; RcCold cold[RC_CELLS]; uint list[2u * RC_LIST];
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

// The light known for the surface point p (TLAS space) with normal n, and asks for its cell. False: nothing known yet.
bool rcRead(vec3 p, vec3 n, out vec3 light) {
    light = vec3(0.0);
    vec3 w = p + lights.origin.xyz, a = abs(n);
    uint level = uint(rcSize(distance(p, F.camPos.xyz)));
    uvec3 b = (uvec3(ivec3(floor(w - n * 0.02))) & 4095u) >> level;
    uint axis = a.y >= max(a.x, a.z) ? 1u : a.x >= a.z ? 0u : 2u;
    uint k1 = b.x | b.y << 12u | b.z << 24u, k2 = b.z >> 8u | axis << 4u | (n[axis] < 0.0 ? 64u : 0u) | level << 7u;
    uint first = pcg(k1 + pcg(k2)) & (RC_CELLS - 4u), key = pcg(k2 + pcg(k1 ^ 0x9E3779B9u)) | 1u;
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
        rc.cold[old].n = 0u;
        if (atomicCompSwap(rc.hot[old].key, had, key) != had) return false;
        rc.hot[old].asked = rcAsk(now, n);
        c = old;
    } else {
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
