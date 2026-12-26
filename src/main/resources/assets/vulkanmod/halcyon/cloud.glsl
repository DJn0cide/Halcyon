// What cloud there is at a place (docs/plans/V2/clouds.md). The including shader has farparams.glsl, and declares cloudMapA, cloudMapB, cloudTable and cloudNoise (CloudPass.java), and cloudshade.glsl before this.
// A place is xz from the eye along the flat map, y the world's height.
const float CLOUD_THICKEST = 0.1, BILLOWS = 1024.0, WIDE = 3520.0, DETAIL = 256.0;      // CloudShapes.THICKEST; blocks after which the noise repeats (CloudPass.java)

const float BILLOW_BLOCKS = 170.0, TALL_BLOCKS = 420.0, DETAIL_BLOCKS = 50.0, SMALL_BLOCKS = 60.0;
float cloudHead = 0.0;       // of the place asked last: above 0 on a head, below in a hollow

// joins: blocks by which the heads of a tower grow at the height of the middle layer, where there is one: so the two are one cloud
struct CloudPlace { float s, base, thick, inst, lid, wet, column, steep, joins; };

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
    vec4 a = cloudRead(cloudMapA, p, l);
    if (a.x < 0.12 || at.y <= a.y || at.y >= a.y + a.z) return CloudPlace(0.0, a.y, a.z, 0.0, 0.0, 0.0, a.w, 0.0, 0.0);       // no cloud here: the rest is not needed
    vec4 b = cloudRead(cloudMapB, p, l);
    float joins = 0.0;
    float bell = fp.veilOn.x * (1.0 - smoothstep(0.0, 150.0, abs(at.y - 1050.0)));
    if (a.y + a.z > 1040.0 && bell > 0.0) joins = 130.0 * bell * smoothstep(-1.2, 1.8, cloudRead(cloudMapC, at.xz, l).x);         // heights: veil.glsl
    return CloudPlace(a.x, a.y, a.z, b.x, b.y, smoothstep(0.0, 0.35, b.z), a.w, b.w, joins);          // the map holds the rain itself: a cloud is as wet as it gets from 0.35
}
// The table of shapes: density, fray, billow. All 0 to 1.
vec3 cloudShape(float s, float h, float inst, float lid) {
    float l = clamp(lid, 0.0, 1.0) * 15.0, f = floor(l), x = (clamp(s, 0.0, 1.0) * 31.0 + 0.5) / 32.0, y = clamp(h, 0.0, 1.0) * 63.0 + 0.5, z = (clamp(inst, 0.0, 1.0) * 15.0 + 0.5) / 16.0;
    vec3 a = textureLod(cloudTable, vec3(x, (f * 64.0 + y) / 1024.0, z), 0.0).rgb;
    return l - f < 0.01 ? a : mix(a, textureLod(cloudTable, vec3(x, ((f + 1.0) * 64.0 + y) / 1024.0, z), 0.0).rgb, l - f);
}
// How thick the cloud is at a place, 1 / block. fine: how much of the small detail at its edges.
float cloudDensity(vec3 at, CloudPlace c, float fine) {
    float h = (at.y - c.base) / c.thick;
    if (h <= 0.0 || h >= 1.0 || c.s < 0.12) return 0.0;
    vec3 t = cloudShape(c.s, h, c.inst, c.lid);
    vec3 n = vec3(fp.cloudDrift.xy + at.xz / BILLOWS, at.y / BILLOWS).xzy;
    // they move the edge itself, by blocks, however steeply the strength falls there: thinning the cloud would only blur it
    float head = textureLod(cloudNoise, n, 0.0).r, out_ = head * t.b * BILLOW_BLOCKS, tall = smoothstep(350.0, 1000.0, c.thick);
    if (tall > 0.0) {            // a tower has heads of its own size, and the small ones on them
        float large = textureLod(cloudNoise, vec3(fp.cloudDrift.zw + at.xz / WIDE, at.y / WIDE).xzy + vec3(0.37, 0.0, 0.61), 0.0).r;     // its own offset: the other one wraps every 1,024 blocks
        out_ += large * t.b * TALL_BLOCKS * tall;
        head = mix(head, 0.5 * head + 0.8 * large, tall);
    }
    if (fine > 0.0) {            // near the eye: small heads on the large ones, and what frays their edges
        vec2 small = textureLod(cloudNoise, n * (BILLOWS / DETAIL), 0.0).rg;
        out_ += (small.r * t.b * SMALL_BLOCKS - (small.g - 0.4) * t.g * DETAIL_BLOCKS) * fine;
        head += 0.45 * small.r * fine;
    }
    cloudHead = head;
    out_ += c.joins * clamp(0.5 + head, 0.0, 1.2);
    // sideways and up; the foot of a heap stays flat, a deck hangs down unevenly; the top is lowered by what a head may rise, or the height of the cloud would cut it off flat
    float foot = mix(1.0, smoothstep(0.0, 0.2, h), smoothstep(0.05, 0.3, c.inst)), room = 0.45 * t.b * (BILLOW_BLOCKS + TALL_BLOCKS * tall), up = h + (h * room - out_ * foot) / c.thick;
    if (out_ != 0.0) t = cloudShape(c.s + out_ * c.steep, max(up, 0.001), c.inst, c.lid);
    return min(t.r * mix(1.4, 2.4, smoothstep(0.05, 0.4, c.inst)), 1.0) * CLOUD_THICKEST * (1.0 + c.wet);     // a heap has a firm outline, a layer thins out
}

