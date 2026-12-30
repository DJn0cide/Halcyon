// Shared by the ray tracing compute shaders (primary.comp, shade.comp); included by ShaderSource, so the file never
// compiles alone. The including shader declares, before the include: tlas, Frame F (dims.w = table entry base, atlas.xy,
// camPos.w), table, atlasTex, mats, areas. Surface kinds, instance masks, vertex access through the shading table (SceneAccel)
// and the cheap secondary rays of M3 3.0 (docs/plans/M3/rays.md) live here.
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer Words { uint w[]; };

const uint KIND_SKY = 0u, KIND_TERRAIN = 1u, KIND_WATER = 2u, KIND_GLASS = 3u, KIND_ENTITY = 4u, KIND_HAND = 5u, KIND_FAR = 6u;
const uint MASK_SOLID = 1u, MASK_WATER = 2u, MASK_FAR = 4u, MASK_ENTITY = 8u, MASK_HAND = 16u, MASK_PARTICLE = 32u;       // particles: only for rays that have been through water or a mirror (EntityCapture.PARTICLE)
const uint MASK_OPAQUE = MASK_SOLID | MASK_FAR | MASK_ENTITY | MASK_HAND;

// Index pattern of the shared quad index buffer: (0,1,2) and (0,2,3) of each quad.
void quadCorners(uint prim, out uint v0, out uint v1, out uint v2) {
    uint q = prim >> 1u;
    v0 = q * 4u;
    v1 = q * 4u + 1u + (prim & 1u);
    v2 = q * 4u + 2u + (prim & 1u);
}

// A mob's or held item's vertex (EntityCapture): 7 words = position (3 floats), colour, UV (2 x 16 bits), 
// texture number (8 bits) | 256 when hurt | how much it glows << 9 (4 bits: the number of a material row) | the pack's material map << 16 | its normal map << 24, last frame's vertex.
layout(set = 0, binding = ENTITY_TEXTURES) uniform sampler2D entityTex[256];   // EntityCapture.TEXTURES; 0: no texture
vec2 entityUv(uint w) { return vec2(float(w & 0xFFFFu), float(w >> 16)) / 65535.0; }
// Its texture there (sRGB, alpha); lod 0: these textures have no mips worth reading.
vec4 entityTexel(Words wd, uint v0, uint v1, uint v2, vec2 b) {
    uint info = wd.w[v0 * 7u + 5u];
    if ((info & 255u) == 0u) return vec4(vec3(0.6), 1.0);
    float w0 = 1.0 - b.x - b.y;
    vec4 c = textureLod(entityTex[nonuniformEXT(info & 255u)], entityUv(wd.w[v0 * 7u + 4u]) * w0 + entityUv(wd.w[v1 * 7u + 4u]) * b.x + entityUv(wd.w[v2 * 7u + 4u]) * b.y, 0.0);
    c *= unpackUnorm4x8(wd.w[v0 * 7u + 3u]);
    if ((info & 256u) != 0u) c.rgb = mix(c.rgb, vec3(1.0, 0.0, 0.0), 0.3);
    return c;
}

// The pack's maps there: which = 16 material (0: none), 24 normal.
vec4 entityMap(Words wd, uint v0, uint v1, uint v2, vec2 b, uint which) {
    uint map = (wd.w[v0 * 7u + 5u] >> which) & 255u;
    if (map == 0u) return vec4(0.0);
    return textureLod(entityTex[nonuniformEXT(map)], entityUv(wd.w[v0 * 7u + 4u]) * (1.0 - b.x - b.y) + entityUv(wd.w[v1 * 7u + 4u]) * b.x + entityUv(wd.w[v2 * 7u + 4u]) * b.y, 0.0);
}
uint entityRow(Words wd, uint v0) { return (wd.w[v0 * 7u + 5u] >> 9) & 15u; }   // Materials: rows 0 to 15 are the plain material with that much light

// Where a geometry's vertices are, through the shading table; false when the instance or its area is gone.
bool geometryBase(uint instId, uint geom, out uvec2 addr, out uint stride, out uint mask) {
    uint start = table.words[instId];
    if (start == 0xFFFFFFFFu) return false;
    uint e = F.dims.w + (start + geom) * 4u;
    uint lo = table.words[e], hi = table.words[e + 1u];
    // chunk geometry: (area, byte offset) so a reallocated area buffer is followed; entities: the address itself
    addr = uvec2(lo, hi);
    if ((hi & 0x80000000u) != 0u) {
        uvec2 base = areas.base[hi & 0x7FFFFFFFu];
        if ((base.x | base.y) == 0u) return false;   // the area was freed while an older top level still points at it
        uint sum = base.x + lo;
        addr = uvec2(sum, base.y + (sum < base.x ? 1u : 0u));
    }
    stride = table.words[e + 2u];
    mask = table.words[e + 3u];
    return true;
}

// A terrain vertex's position (words 0 and 1) and texture coordinate (word 2), unpacked; shared by the streamed fetches of primary.comp and shade.comp.
vec3 unpackPos(uint a, uint z) { return vec3(float(int(a << 16) >> 16), float(int(a) >> 16), float(int(z << 16) >> 16)) / 2048.0 + 4.0; }
vec2 unpackUv(uint w) { return vec2(float(w & 0xFFFFu), float(w >> 16)) / 32768.0; }

// Calibrated against the raster pass (docs/plans/M2/gbuffer.md): -1 gave the fewest depth mismatches (the sampler adds its own -0.5).
const float LOD_BIAS = -1.0;

// Mip level for a hit at distance t: the pixel footprint against the texel density of this triangle (a ray cone).
float coneLodOf(float worldArea, float texArea, float t) {
    float texelsPerBlock = sqrt(texArea / max(worldArea, 1e-6));
    float foot = F.camPos.w * t * texelsPerBlock;
    return max(0.0, log2(max(1e-4, foot)) + LOD_BIAS);
}

// Set by the water/glass walk while it traces a camera ray: the distance that ray has already travelled (through glass, water, reflections).
// The textures it meets then get the mip level the primary pass would give a pixel at that total distance (ray cone), instead of the
// bounce rays' footprint guess. -1 for every other ray.
float gConeDist = -1.0;
// A pack's material texel (PbrAtlas.java): roughness, metal, emission, F0; a = 0: the pack says nothing about this texture.
float packF0(float a) { return a <= 0.0 ? 0.04 : pow((a * 255.0 - 1.0) / 254.0, 2.0); }
// A texel of a pack's normal map (PbrAtlas.java) as a tilt along the texture's two directions in the world: d1, d2 are two edges of the triangle, e1, e2 the same in
// texels. To be added to the normal on the outside of the block times sqrt(1 - its length squared).
vec3 packTilt(vec2 texel, float strength, vec3 d1, vec3 d2, vec2 e1, vec2 e2) {
    vec3 u = d1 * e2.y - d2 * e1.y, v = d2 * e1.x - d1 * e2.x;   // along +u and +v, both times the same factor
    if (dot(u, u) == 0.0 || dot(v, v) == 0.0) return vec3(0.0);
    vec2 xy = texel * 2.0 - 1.0;
    xy *= vec2(greaterThan(abs(xy), vec2(0.006))) * strength;   // 8 bits have no exact middle
    xy *= min(1.0, 0.95 / max(length(xy), 1e-4));
    float turn = e1.x * e2.y - e1.y * e2.x < 0.0 ? -1.0 : 1.0;
    return normalize(u) * (xy.x * turn) + normalize(v) * (xy.y * turn);
}
// How much a texel glows (0..1, squared later): level is the block's own light. A texture without glowing texels glows as a whole, as without a pack.
float packGlow(float b, float level) { return b <= 0.0 ? level : (level > 0.0 ? level : 0.4) * sqrt((b * 255.0 - 1.0) / 254.0); }
const uint FROST_BITS = 28u;   // of a row's second word: frosted ice (Material.FROST_SHIFT)

// Alpha test of a visibility ray (docs/plans/M3, 3.0): only what the test needs, four words instead of fifteen
// (three uv words and the material row), at a fixed mip level instead of the ray cone's.
// Set by the water/glass walk around its own rays: plain glass is a cutout block in the game (frame opaque, middle clear), but for the walk it
// is a refracting surface everywhere, so the alpha test lets all of it through (material medium 2 = glass).
bool gDielectric = false;
bool gPlant = false;   // the last candidate alphaPassSlim looked at is a plant or leaves (material flags 1, 2)
bool gWantFrost = false, gFrost = false;   // the sun ray asks whether a clear face it met is frosted ice
bool gWantTint = false;        // the sun ray also wants that plant's hue:
vec3 gPlantTint = vec3(1.0);   // the hue light picks up there: white, LEAF_BLEED of the way to its colour (brightness 1, no channel above 2)
const float LEAF_BLEED = 0.3;
const uint LEAF_FACES = 6u;   // three layers when back faces count, too; the next one blocks
bool gFlatLeaf = false;    // this sun ray skips the second ray: a leaf in the way gives one flat layer (indirect and far off)
bool gNoCull = false;      // the path goes through water, whose surface a sun ray meets from behind
uint gCandMask = 0u;       // the last candidate's geometry mask
bool alphaPassSlim(rayQueryEXT rq) {
    gPlant = false;
    gCandMask = 0u;
    uvec2 addr; uint stride, mask;
    if (!geometryBase(uint(rayQueryGetIntersectionInstanceIdEXT(rq, false)),
                      uint(rayQueryGetIntersectionGeometryIndexEXT(rq, false)), addr, stride, mask)) return true;
    gCandMask = mask;
    if (stride != 28u && (mask != MASK_SOLID || stride != 20u)) {
        if (gWantFrost && stride == 20u) {
            uint v = uint(rayQueryGetIntersectionPrimitiveIndexEXT(rq, false)) >> 1u;
            gFrost = (mats.rows[Words(addr).w[v * 20u + 4u] & 0xFFFFu].y & FROST_BITS) != 0u;
        }
        return true;
    }
    Words wd = Words(addr);
    uint v0, v1, v2;
    quadCorners(uint(rayQueryGetIntersectionPrimitiveIndexEXT(rq, false)), v0, v1, v2);
    if (stride == 28u) return entityTexel(wd, v0, v1, v2, rayQueryGetIntersectionBarycentricsEXT(rq, false)).a > 0.1;
    uint u0 = wd.w[v0 * 5u + 2u], u1 = wd.w[v1 * 5u + 2u], u2 = wd.w[v2 * 5u + 2u];
    uint mat = wd.w[v0 * 5u + 4u] & 0xFFFFu;
    vec2 b = rayQueryGetIntersectionBarycentricsEXT(rq, false);
    vec2 uv = (vec2(float(u0 & 0xFFFFu), float(u0 >> 16)) * (1.0 - b.x - b.y) + vec2(float(u1 & 0xFFFFu), float(u1 >> 16)) * b.x
             + vec2(float(u2 & 0xFFFFu), float(u2 >> 16)) * b.y) / 32768.0;
    if (gDielectric && ((mats.rows[mat].x >> 24) & 255u) == 2u) return true;
    float threshold = (mats.rows[mat].y & 2u) != 0u ? 0.5 : 0.1;
    gPlant = (mats.rows[mat].y & (3u | FROST_BITS)) != 0u;   // packed ice lets light through as leaves do
    // a camera ray (the walk): the primary pass' mip level for this distance, 16 texels per block as the vanilla atlas has
    float lod = gConeDist < 0.0 ? 0.0   // light rays: the texels themselves. In the half size level the gaps between blades are filled in: grass threw solid shadows and berry caves lost a tenth of their light
        : max(0.0, log2(max(1e-4, F.camPos.w * (gConeDist + rayQueryGetIntersectionTEXT(rq, false)) * 16.0)) + LOD_BIAS);
    vec4 tex = textureLod(atlasTex, uv, lod);
    if (tex.a <= threshold) return false;
    if (gWantTint && gPlant) {
        vec3 c = pow(tex.rgb * unpackUnorm4x8(wd.w[v0 * 5u + 3u]).rgb, vec3(2.2));   // the vertex colour carries the biome tint
        gPlantTint = mix(vec3(1.0), min(c / max(dot(c, vec3(0.2126, 0.7152, 0.0722)), 1e-4), vec3(2.0)), LEAF_BLEED);
    }
    return true;
}

// The sun's visibility ray: how much of the sun gets from o, as a colour. Water and translucent faces never block it; wet says one
// may lie on the way, and only then is the walk that attenuates through them (waterTransmit) worth tracing.
// Plants and leaves (leafLight > 0): the ray along d sees them as they are, so holes give the plain sun. When a solid texel of one
// stops it, a second ray goes along wide, a direction from a wider sun disc (light scattered in the leaf), and passes through such
// texels keeping leafLight per layer in the leaf's hue. A layer is two faces (a leaf block in and out, a plant plane front and
// back), each taking the square root. used is the direction the answer is for. scattered: the light has already come through a leaf,
// so only the second ray is traced, and a clear path needs no further dimming.
// Ice (frosted) scatters light the same way: a ray that met some on its way to the sun is traced again along wide.
vec3 sunVisibility(vec3 o, vec3 d, vec3 wide, float tmax, float leafLight, bool scattered, out bool wet, out vec3 used) {
    vec3 through = vec3(1.0), first = vec3(1.0);
    used = scattered ? wide : d;
    bool second = scattered && leafLight > 0.0;
    rayQueryEXT rq;
    bool cull = !gNoCull;   // one face of a plant plane or a leaf block's side per crossing instead of two: fewer loop exits
    uint flags = gl_RayFlagsTerminateOnFirstHitEXT | (cull ? gl_RayFlagsCullBackFacingTrianglesEXT : 0u);
    bool iced = false;
    uint maxFaces = cull ? LEAF_FACES / 2u : LEAF_FACES;
    for (;;) {
        wet = false;
        uint faces = 0u;
        bool leaf = false, ice = false;
        gWantFrost = !iced && !second; gFrost = false;
        through = vec3(1.0);
        gWantTint = leafLight > 0.0;
        rayQueryInitializeEXT(rq, tlas, flags, MASK_SOLID | MASK_FAR | MASK_ENTITY | MASK_WATER, o, 0.001, used, tmax);
        while (rayQueryProceedEXT(rq)) {
            if (rayQueryGetIntersectionTypeEXT(rq, false) != gl_RayQueryCandidateIntersectionTriangleEXT) continue;
            bool pass = alphaPassSlim(rq);
            if (gCandMask == MASK_WATER) { wet = true; ice = ice || gFrost; continue; }
            if (!pass) continue;
            if (second && gPlant && faces < maxFaces) {
                vec3 share = min(vec3(1.0), leafLight * gPlantTint);
                // a layer is one face when back faces are culled, two otherwise
                if (!cull) share = sqrt(share);
                through *= share;
                faces++;
            } else if (!second && gPlant && leafLight > 0.0) {
                // the first solid leaf texel is noted, not committed: stone behind it blocks the sun all the same, and ending the ray
                // here took a leaf above a cave's roof for the nearest hit (every surface of the cave then paid a second ray)
                if (!leaf) {
                    leaf = true;
                    first = gPlantTint;
                    gWantTint = false;   // one hue is enough; the colour maths ran for every leaf the ray met
                }
            } else {
                leaf = gPlant;
                if (leaf) first = gPlantTint;
                rayQueryConfirmIntersectionEXT(rq);
            }
        }
        gWantTint = gWantFrost = false;
        bool blocked = rayQueryGetIntersectionTypeEXT(rq, true) != gl_RayQueryCommittedIntersectionNoneEXT;
        if (!blocked && !(leaf && !second)) {
            if (ice) { iced = true; used = wide; continue; }
            // the second ray found a gap: the light still came through the leaf that stopped the first one, so the outline stays sharp
            if (second && !scattered && faces == 0u) through = min(vec3(1.0), leafLight * first);
            return through;
        }
        if (blocked || second || !leaf || leafLight <= 0.0) return vec3(0.0);
        if (gFlatLeaf) return min(vec3(1.0), leafLight * first);
        second = true;
        used = wide;
    }
}

// 1 when nothing opaque is between o and o + d * tmax, else 0 (water and glass transmittance come with 3.1).
// Terminates on the first hit; the alpha test runs only for cutout geometry (solid geometry is flagged opaque).
// Faces are met from their front only (a plant's two sides are one stop). Not for the radiance cache: its rays start from a rounded place, and one that lies
// inside a block after all must end at that block's sides. It went through solid rock to any lamp, and rare rays like that made bright spots in dark caves.
#ifdef CACHE_UPDATE
const uint RAY_CULL = 0u;
#else
const uint RAY_CULL = gl_RayFlagsCullBackFacingTrianglesEXT;
#endif
float visibility(vec3 o, vec3 d, float tmax) {
    rayQueryEXT rq;
    rayQueryInitializeEXT(rq, tlas, gl_RayFlagsTerminateOnFirstHitEXT | RAY_CULL,
                          MASK_SOLID | MASK_FAR | MASK_ENTITY, o, 0.001, d, tmax);
    while (rayQueryProceedEXT(rq)) {
        if (rayQueryGetIntersectionTypeEXT(rq, false) == gl_RayQueryCandidateIntersectionTriangleEXT
                && alphaPassSlim(rq)) rayQueryConfirmIntersectionEXT(rq);
    }
    return rayQueryGetIntersectionTypeEXT(rq, true) == gl_RayQueryCommittedIntersectionNoneEXT ? 1.0 : 0.0;
}

