// The grid of the haze (far_air.comp), as FarPass.java makes it.
const ivec3 AIR_GRID = ivec3(160, 90, 64);      // the first two with haze quality High (SkyQuality.java): the image's own size counts
// The same air by direction in the world, all around the eye (airRound): for rays that are not the picture's, as in mirrors and behind water. Which way a spot looks, and back.
const int AIR_ROUND = 64;      // FarPass.java
vec2 airRoundAt(vec3 d) {
    d /= abs(d.x) + abs(d.y) + abs(d.z);
    vec2 e = d.y >= 0.0 ? d.xz : (1.0 - abs(d.zx)) * vec2(d.x >= 0.0 ? 1.0 : -1.0, d.z >= 0.0 ? 1.0 : -1.0);
    return e * (0.5 - 0.5 / float(AIR_ROUND)) + 0.5;      // the middles of the outer spots are the edge: nothing to filter across it
}
vec3 airRoundWay(ivec2 at) {
    vec2 e = vec2(at) / float(AIR_ROUND - 1) * 2.0 - 1.0;
    vec3 d = vec3(e.x, 1.0 - abs(e.x) - abs(e.y), e.y);
    if (d.y < 0.0) d.xz = (1.0 - abs(d.zx)) * vec2(d.x >= 0.0 ? 1.0 : -1.0, d.z >= 0.0 ? 1.0 : -1.0);
    return normalize(d);
}
const int AIR_ROUND_LAYERS = 65;       // FarPass.java: as many slices, and behind them what the place's haze and the shadows change in the sky's own colour, as AIR_SKY
const int AIR_SIDES = 64, AIR_SKY = 65, AIR_LAYERS = 66;
