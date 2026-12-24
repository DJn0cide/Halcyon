// Shared by the denoiser's passes (docs/plans/M5/denoiser.md). UBO: HalcyonDenoiser.record.
layout(std140, set = 0, binding = UBO_BINDING) uniform Frame {
    vec4 a, b, c;            // camera-relative position of pixel (x, y) at view depth z: eye + (a + b x + c y) z
    vec4 pa, pb, pc;         // the same for last frame
    vec4 eye, prevEye;
    vec4 moved;              // camera position minus last frame's; w: 1 = the history can be used
    mat4 prevViewProj;
    ivec4 size;              // width, height, 1 = jittered (an upscaler averages the frames after us)
} D;

// What a pixel is, for the filter: surfaces of different classes never mix.
const uint NONE = 0u;        // sky: nothing to denoise
const uint SOLID = 1u, FOLIAGE = 2u, ENTITY = 3u;   // mobs and the held item
const uint CLEAR = 4u;       // water and glass: what is seen through (indirect) and what is reflected (specular) are two pictures with their own guides

const uint HOLLOW = 5u;      // SOLID where its own relief keeps the sun off (parallax): direct light stays apart, the rest is shared
uint family(uint cls) { return cls == HOLLOW ? SOLID : cls; }

float lum(vec3 v) { return dot(v, vec3(0.2126, 0.7152, 0.0722)); }
vec3 ray(ivec2 p) { return D.a.xyz + D.b.xyz * float(p.x) + D.c.xyz * float(p.y); }
vec3 prevRay(ivec2 p) { return D.pa.xyz + D.pb.xyz * float(p.x) + D.pc.xyz * float(p.y); }

vec3 octDecode(vec2 e) {
    vec3 n = vec3(e.x, e.y, 1.0 - abs(e.x) - abs(e.y));
    if (n.z < 0.0) n.xy = (1.0 - abs(n.yx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.y >= 0.0 ? 1.0 : -1.0);
    return normalize(n);
}

// Guide texel: x = octahedral normal 11 + 11 bits, roughness 5, frames averaged 3 (AGE), reflection blur 2 (largest filter step 0, 1, 4, 16); y = view depth, its low 3 bits the class
const float AGE[8] = float[8](1.0, 2.0, 3.0, 4.5, 7.0, 12.0, 19.0, 24.0);
uvec2 packGuide(vec2 oct, float rough, float frames, uint blur, float z, uint cls) {
    uint age = frames < 1.5 ? 0u : frames < 2.5 ? 1u : frames < 3.5 ? 2u : frames < 5.5 ? 3u : frames < 9.0 ? 4u : frames < 16.0 ? 5u : frames < 24.0 ? 6u : 7u;
    uvec2 o = uvec2(round(clamp(oct * 0.5 + 0.5, 0.0, 1.0) * 2046.0));   // even count of steps: 0 (an axis-aligned normal) is exact
    return uvec2(o.x | o.y << 11u | uint(round(clamp(rough, 0.0, 1.0) * 31.0)) << 22u | age << 27u | blur << 30u, (floatBitsToUint(z) & ~7u) | cls);
}
vec3 guideNormal(uvec2 g) { return octDecode(vec2(g.x & 2047u, (g.x >> 11u) & 2047u) / 1023.0 - 1.0); }
float guideRough(uvec2 g) { return float((g.x >> 22u) & 31u) / 31.0; }
float guideAge(uvec2 g) { return AGE[(g.x >> 27u) & 7u]; }   // 24: that or more
uint guideBlur(uvec2 g) { return g.x >> 30u; }
float guideDepth(uvec2 g) { return uintBitsToFloat(g.y & ~7u); }
uint guideClass(uvec2 g) { return g.y & 7u; }

// CLEAR pixels keep their guides in the direct image: normal and virtual distance behind the surface of what is seen through (r, a) and of what is
// reflected (b, g); normals as shade.comp's packNormal wrote them.
const float NO_SURFACE = 2047.0;
vec3 codeNormal(float c) { return octDecode((vec2(mod(c, 45.0), floor(c / 45.0)) - 22.0) / 22.0); }
