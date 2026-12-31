// The pattern waves give to the sun's light in water (docs/plans/V2/water.md, "Light through the waves"; the map is made by water_light.comp). The including shader has farparams.glsl and
// water.glsl and declares shineMap.
const int SHINE_POINTS = 512;
const float SHINE_NEAR = 64.0, SHINE_WIDE = 256.0;      // blocks across the map's two layers
// The map stays where it is in the world and goes on at its other side: what was made a frame or two ago still lies right
float shineLook(vec2 p, float wide, vec2 much, float layer) {
    return dot(textureLod(shineMap, vec3(fract((p + fp.shine.xy) / wide), layer), 0.0).xy, much);
}
// v: from the eye, deep: blocks of water over it, lit: what light loses there, l: to the sun or the moon over the water, wide: blocks a pixel or a cell takes in. 1 on average, never 0.
float shineAt(vec3 v, float deep, vec3 lit, vec3 l, float wide) {
    if (fp.shine.z <= 0.0 || deep <= 0.0) return 1.0;
    vec3 b = waterBent(vec3(l.x, max(l.y, 0.05), l.z));
    vec2 p = v.xz + b.xz * (deep / b.y);                 // where this light came in
    float r = max(abs(p.x), abs(p.y)), murk = max(lit.g - 0.07, 0.0);
    // Fine waves gather light close under the surface, long ones farther down; what floats in the water washes it out
    vec2 much = vec2(smoothstep(0.0, 0.5, deep) * exp(-deep * (0.09 + 0.7 * murk)) * (1.0 - smoothstep(0.15, 0.6, wide)),
                     smoothstep(0.2, 3.0, deep) * exp(-deep * (0.018 + 0.35 * murk)) * (1.0 - smoothstep(0.8, 3.0, wide))) * (1.0 - smoothstep(100.0, 126.0, r));
    if (much.x + much.y < 0.01) return 1.0;
    float far = smoothstep(22.0, 31.0, r), e = 0.0;
    if (far < 1.0) e += (1.0 - far) * shineLook(p, SHINE_NEAR, much, 0.25);
    if (far > 0.0) e += far * shineLook(p, SHINE_WIDE, much, 0.75);
    return 0.2 + 0.8 * exp(e);
}
