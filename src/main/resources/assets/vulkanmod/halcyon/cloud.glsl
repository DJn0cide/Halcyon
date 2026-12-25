// What cloud there is at a place (docs/plans/V2/clouds.md). The including shader has farparams.glsl, and declares cloudMapA, cloudMapB, cloudTable and cloudNoise (CloudPass.java), and cloudshade.glsl before this.
// A place is xz from the eye along the flat map, y the world's height.
const float CLOUD_THICKEST = 0.1, BILLOWS = 1024.0, DETAIL = 256.0;      // CloudShapes.THICKEST; blocks after which the noise repeats

const float BILLOW_BLOCKS = 130.0, DETAIL_BLOCKS = 60.0;

struct CloudPlace { float s, base, thick, inst, lid, wet, column, steep; };

vec4 cloudRead(sampler3D of, vec2 p, vec2 l) {
    vec4 q = fp.cloudAt[int(l.x)], a = textureLod(of, vec3(q.xy + p * q.z, (l.x + 0.5) / 3.0), 0.0);
    if (l.y <= 0.0) return a;
    q = fp.cloudAt[int(l.x) + 1];
    return mix(a, textureLod(of, vec3(q.xy + p * q.z, (l.x + 1.5) / 3.0), 0.0), l.y);
}
// Heads are carried further than their feet: by height and the wind alone, or the pattern would tear.
vec2 cloudFoot(vec3 at) { return at.xz - fp.cloudLean.xy * (at.y - fp.cloudLean.z); }

CloudPlace cloudPlace(vec3 at) {
    vec2 p = cloudFoot(at), l = cloudLevel(p);
    vec4 a = cloudRead(cloudMapA, p, l), b = cloudRead(cloudMapB, p, l);
    return CloudPlace(a.x, a.y, a.z, b.x, b.y, b.z, a.w, b.w);
}
// The table of shapes: density, fray, billow. All 0 to 1.
vec3 cloudShape(float s, float h, float inst, float lid) {
    float l = clamp(lid, 0.0, 1.0) * 15.0, f = floor(l), x = (clamp(s, 0.0, 1.0) * 31.0 + 0.5) / 32.0, y = clamp(h, 0.0, 1.0) * 63.0 + 0.5, z = (clamp(inst, 0.0, 1.0) * 15.0 + 0.5) / 16.0;
    vec3 a = textureLod(cloudTable, vec3(x, (f * 64.0 + y) / 1024.0, z), 0.0).rgb;
    return l - f < 0.01 ? a : mix(a, textureLod(cloudTable, vec3(x, ((f + 1.0) * 64.0 + y) / 1024.0, z), 0.0).rgb, l - f);
}
// How thick the cloud is at a place, 1 / block. fine: with the small detail at its edges.
float cloudDensity(vec3 at, CloudPlace c, bool fine) {
    float h = (at.y - c.base) / c.thick;
    if (h <= 0.0 || h >= 1.0 || c.s < 0.12) return 0.0;
    vec3 t = cloudShape(c.s, h, c.inst, c.lid);
    vec3 n = vec3(fp.cloudDrift.xy + at.xz / BILLOWS, at.y / BILLOWS).xzy;
    // both move the edge itself, by blocks, however steeply the strength falls there: thinning the cloud would only blur it
    float out_ = textureLod(cloudNoise, n, 0.0).r * t.b * BILLOW_BLOCKS;
    if (fine) out_ -= (textureLod(cloudNoise, n * (BILLOWS / DETAIL), 0.0).g - 0.4) * t.g * DETAIL_BLOCKS;
    if (out_ != 0.0) t = cloudShape(c.s + out_ * c.steep, h, c.inst, c.lid);
    return t.r * CLOUD_THICKEST * (1.0 + c.wet);
}

