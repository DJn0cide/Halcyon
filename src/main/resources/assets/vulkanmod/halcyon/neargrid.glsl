// The grid of the first blocks before the eye (docs/plans/V2/fog.md, NearAir.java). s: 0 at the eye to 1 at NEAR_END; slices are a block deep at first and seven at the end.
const float NEAR_END = 256.0;
const ivec3 NEAR_RAYS = ivec3(80, 45, 64);     // cells that cast rays; the air's own grid has twice as many each way across
float nearDist(float s) { return s * (64.0 + 192.0 * s); }
float nearSlice(float t) { return (sqrt(4096.0 + 768.0 * max(t, 0.0)) - 64.0) / 384.0; }
