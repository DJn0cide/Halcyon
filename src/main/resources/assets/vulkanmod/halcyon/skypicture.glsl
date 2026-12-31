// The whole sky with its clouds as the land under the camera sees it (docs/plans/V2/whole-sky.md), upper half on a square: light the clouds and the air before them send, w what passes them.
// Made by sky_picture.comp, a part a frame; a small soft copy for light that comes from everywhere. The including shader has skylookup.glsl, farparams.glsl and cloudshade.glsl.
vec2 skyPicAt(vec3 d) {
    d.y = max(d.y, 0.0);
    d /= abs(d.x) + d.y + abs(d.z);
    return vec2(d.x + d.z, d.x - d.z) * 0.5 + 0.5;
}
vec3 skyPicWay(vec2 uv) {
    vec2 p = uv * 2.0 - 1.0, h = vec2(p.x + p.y, p.x - p.y) * 0.5;
    return normalize(vec3(h.x, max(1.0 - abs(h.x) - abs(h.y), 1e-4), h.y));
}
// How much of a place's height (y in the world) lies under the clouds.
float skyUnder(float y) { return 1.0 - smoothstep(0.0, 1.0, (y - fp.cloudGrey.z) * fp.cloudGrey.w); }
// The sky seen from a place on the land or among the clouds; grey: a covered sky's light on level ground, for a place under clouds the picture is seen from above of. a: what passes of the sun, the moon and the stars.
// haze: what the air of the place does to the sky's own colour, before the clouds, as in far.comp (airSkyRound; 0, 0, 0, 1: nothing).
vec4 skyOver(vec3 d, float y, vec3 grey, sampler2D picture, vec4 haze) {
    vec3 l = max(skyLight(d) * haze.a + haze.rgb, 0.0);
    if (fp.cloudLife.w <= 0.0) return vec4(l, 1.0);
    float under = skyUnder(y);
    if (fp.skyAt.y <= 0.0) return vec4(mix(l, grey * cloudFrom(d.y), fp.cloudGrey.x * under), 1.0 - under * fp.cloudGrey.x);
    vec4 p = textureLod(picture, skyPicAt(d), 0.0);
    vec4 seen = vec4(l * p.a + p.rgb, p.a), other = fp.skyAt.z > 0.0 ? vec4(l, 1.0) : vec4(mix(l, grey * cloudFrom(d.y), fp.cloudGrey.x), 1.0 - fp.cloudGrey.x);
    return fp.skyAt.z > 0.0 ? mix(other, seen, under) : mix(seen, other, under);
}
