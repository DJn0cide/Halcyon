// Light in 32 bits: 9 bits a channel and a shared 5 bit exponent (steps of 0.2 to 0.4% of the brightest channel). For what a frame hands on: the signals of the
// shading pass and the denoiser's filter; the history keeps half floats. Noise: three variances, 10 bits each (6 exponent, 4 mantissa: 3%), bits 30 and 31 free.
uint packLight(vec3 c) {
    float m = clamp(max(c.r, max(c.g, c.b)), 1e-7, 60000.0);
    int e = clamp(int(floatBitsToUint(m * 1.001) >> 23u) - 126 + 15, 0, 31);   // m < 2^(e - 15); the margin: rounding up must not overflow 9 bits
    uvec3 v = min(uvec3(clamp(c, 0.0, 60000.0) * uintBitsToFloat(uint(24 - e + 127) << 23u) + 0.5), uvec3(511u));
    return v.r | v.g << 9u | v.b << 18u | uint(e) << 27u;
}
vec3 unpackLight(uint p) { return vec3(p & 511u, (p >> 9u) & 511u, (p >> 18u) & 511u) * uintBitsToFloat(((p >> 27u) + 103u) << 23u); }
uint packNoise(vec3 v) {
    uvec3 b = uvec3(clamp(ivec3((floatBitsToUint(max(v, vec3(0.0))) + (1u << 18u)) >> 19u) - (87 << 4), ivec3(0), ivec3(1023)));   // from 2^-40
    return b.x | b.y << 10u | b.z << 20u;
}
vec3 unpackNoise(uint p) { return uintBitsToFloat((uvec3(p & 1023u, (p >> 10u) & 1023u, (p >> 20u) & 1023u) + (87u << 4u)) << 19u); }
// A lobe's colour (0 to 2): square root, 11 + 11 + 10 bits. Not packLight: next to a strong green its dark red would be a few steps off.
uint packColour(vec3 c) {
    uvec3 v = uvec3(sqrt(clamp(c * 0.5, 0.0, 1.0)) * vec3(2047.0, 2047.0, 1023.0) + 0.5);
    return v.r | v.g << 11u | v.b << 22u;
}
vec3 unpackColour(uint p) { vec3 c = vec3(p & 2047u, (p >> 11u) & 2047u, p >> 22u) / vec3(2047.0, 2047.0, 1023.0); return 2.0 * c * c; }
