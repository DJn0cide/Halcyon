// Parallax (docs/plans/M5/pbr.md, 5b.2): a block face with a height map is a field of columns, one per texel, their tops up to a quarter block below the face.
// A ray is followed from texel to texel, so nothing is stepped over and edges are as sharp as the texture. Included after rtcommon.glsl; the including shader
// defines RELIEF_MAP, the packs' normal maps: height in alpha (1: at the face), in the low 3 bits of blue the size of the texture (0: no relief, else 8 << code).
// F.histInfo.z: bit 1 parallax on, bit 2 silhouettes.
const float RELIEF_DEPTH = 0.25;   // blocks, LabPBR

uint reliefCode(ivec2 texel) { return uint(texelFetch(RELIEF_MAP, texel, 0).b * 255.0 + 0.5) & 7u; }
// How many texels deep a height of 0 is, t blocks from the camera: fades to nothing before a texel is as small as a pixel.
float reliefScale(float size, float t) {
    return RELIEF_DEPTH * size * uintBitsToFloat(F.histInfo.w) * clamp((0.9 - F.camPos.w * t * size) * 2.5, 0.0, 1.0);
}
// Depth of the column at a cell.
float reliefTop(ivec2 cell, float scale) { return (1.0 - texelFetch(RELIEF_MAP, cell, 0).a) * scale; }
// The next cell, one texel on; the texture repeats beyond its edge (it sits at a multiple of its size, PbrAtlas).
int reliefStep(int at, float dir, int size) { return (at & -size) | ((dir < 0.0 ? at - 1 : at + 1) & (size - 1)); }

// What the light of the first surface needs, two words: place in texels of the atlas (13 + 7 bits each), direction of +u (3 bits), +v = n x u or its opposite, 1: there
// is relief | depth as a share of half the texture's size.
uvec2 reliefPack(vec3 at, vec3 u, vec3 v, vec3 n, float size) {
    vec3 a = abs(u);
    uint axis = a.x > 0.5 ? 0u : a.y > 0.5 ? 1u : 2u;
    uvec2 p = uvec2(at.xy * 128.0) & 0xFFFFFu;
    return uvec2(p.x | axis << 20 | uint(u[axis] < 0.0) << 22 | uint(dot(cross(n, u), v) < 0.0) << 23 | 1u << 24,
                 p.y | uint(clamp(at.z / (0.5 * size), 0.0, 1.0) * 4095.0) << 20);
}

// Whether the relief around the point itself keeps light from direction L off it. n: the face's normal, t: its distance from the camera.
// Written for few registers: it runs in the middle of the shading pass. No count of steps: d is limited, so the ray soon leaves at the top (or is no number, and stops).
bool reliefBlocks(uvec2 r, vec3 n, float t, vec3 L) {
    if ((r.x & 0x1000000u) == 0u) return false;
    float up = dot(L, n);
    if (up <= 0.0) return true;
    ivec2 cell = ivec2(r & 0xFFFFFu) >> 7;
    int size = 8 << reliefCode(cell);
    uint axis = (r.x >> 20) & 3u;
    // texels sideways per texel up; v is n x u, which for u along one axis is n turned
    vec2 d = vec2(L[axis], axis == 0u ? L.y * n.z - L.z * n.y : axis == 1u ? L.z * n.x - L.x * n.z : L.x * n.y - L.y * n.x);
    if ((r.x & 0x400000u) != 0u) d = -d;
    if ((r.x & 0x800000u) != 0u) d.y = -d.y;
    d = clamp(d / up, vec2(-12.0), vec2(12.0));
    d = 1.0 / mix(d, vec2(1e-5), lessThan(abs(d), vec2(1e-5)));   // from here on: texels up per texel sideways
    vec2 next = vec2(r & 127u) / 128.0;
    next = mix(1.0 - next, -next, lessThan(d, vec2(0.0))) * d;   // height gained when the ray meets the next column that way
    float z = float(r.y >> 20) * (0.5 / 4095.0) * float(size), scale = reliefScale(float(size), t);
    for (;;) {
        bool alongU = next.x < next.y;
        float rise = min(next.x, next.y);
        if (!(rise < z)) return false;   // above the face
        if (alongU) { cell.x = reliefStep(cell.x, d.x, size); next.x += abs(d.x); } else { cell.y = reliefStep(cell.y, d.y, size); next.y += abs(d.y); }
        if (z - rise > reliefTop(cell, scale) + 0.06) return true;
    }
}
