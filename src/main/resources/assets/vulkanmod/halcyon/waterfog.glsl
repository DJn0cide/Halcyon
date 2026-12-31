// The grid of what the water around the eye sends to it (water_fog.comp): 64 blocks deep, slices under half a block at the eye, two at the end.
const float WATER_FOG = 64.0;
float waterFogDist(float s) { return s * (20.0 + 44.0 * s); }
float waterFogSlice(float t) { return (sqrt(400.0 + 176.0 * max(t, 0.0)) - 20.0) / 88.0; }
#ifdef WATER_LIGHT
// What arrives at a place v from an eye in water, deep blocks under the surface, at to look it up in the near grid (needs: rays, open, cloudLight, air, watershine.glsl, neargrid.glsl, cloudshade.glsl)
struct WaterSun { vec3 dir, full, up; float sine, enters; };
WaterSun waterSunNow() {
    vec3 sl = sunLight(), ml = moonLight();
    bool day = dot(sl, vec3(1.0)) >= dot(ml, vec3(1.0));
    WaterSun s;
    s.dir = day ? sky.sunDir.xyz : sky.moonDir.xyz;
    s.full = (day ? sl : ml) * smoothstep(-0.02, 0.05, s.dir.y);
    s.up = texelFetch(air, ivec3(0, 0, AIR_SIDES), 0).rgb;
    if (fp.cloudLife.w > 0.0) s.up = mix(s.up, texelFetch(air, ivec3(8, 0, AIR_SIDES), 0).rgb, skyUnder(fp.eye.w));
    s.sine = max(s.dir.y, 0.0);
    s.enters = 0.98 - 0.98 * pow(1.0 - s.sine, 5.0);
    return s;
}
// straight: what goes on straight sends to the eye of the sun's light, round: of what has gone anywhere
vec3 waterLight(vec3 v, vec3 at, float deep, Water w, WaterSun s, vec3 straight, float wide) {
    float cloud = cloudShade(vec3(v.x, v.y + fp.eye.w, v.z)), sun = textureLod(rays, at, 0.0).a, seen = min(1.3 * textureLod(open, at, 0.0).x, 1.0);
    if (fp.fogWaves.z > 1.5) sun *= cloud;
    vec2 e = 0.8 / vec2(NEAR_RAYS.xy);           // lamps come by random rays: a little wider, as in near_air.comp
    vec3 lamps = 0.125 * (textureLod(rays, at + vec3(e.x, e.y, 0.0), 0.0).rgb + textureLod(rays, at + vec3(-e.x, e.y, 0.0), 0.0).rgb
                        + textureLod(rays, at + vec3(e.x, -e.y, 0.0), 0.0).rgb + textureLod(rays, at - vec3(e.x, e.y, 0.0), 0.0).rgb);
    float shine = mix(1.0, shineAt(v, deep, w.lit, s.dir, wide), clamp(0.6 + 4.0 * (w.lit.g - 0.07), 0.6, 1.0));       // fainter in clear sea
    return sun * (straight * (shine * exp(-w.lit * (waterSlant(s.sine) * deep))) + s.full * (0.05 * s.sine) * exp(-w.lit * (WATER_SKY * deep))) + 0.3 * seen * s.up * exp(-w.lit * (WATER_SKY * deep)) + lamps;
}
#endif
