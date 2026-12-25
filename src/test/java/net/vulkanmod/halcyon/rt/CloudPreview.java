package net.vulkanmod.halcyon.rt;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.stream.IntStream;
/**
 * The clouds of cloud.glsl and cloud_march.comp drawn by the processor, without the game, in 2 to 4 seconds: to tune shapes. A copy by hand: carry over what is changed there.
 * ./gradlew cloudPreview -q -Pscenes="fair row tower towerback stormw land grey" writes debug/clouds/preview.png (-Pold=1: the first shapes of 2026-12-25).
 */
class CloudPreview {
    static float[] table, noise; static CloudNoise.Flat flat;
    static int variant;
    static float cl(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
    static float ss(float a, float b, float x) { float t = cl((x - a) / (b - a)); return t * t * (3 - 2 * t); }
    static float mix(float a, float b, float w) { return a + (b - a) * w; }
    static float exp(float x) { return x < -60 ? 0 : (float) Math.exp(x); }
    // ---- noise volume
    static int hash(int x, int y, int z, int seed) { int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ z * 0x9e3779b9 ^ seed * 0x85ebca6b; h = (h ^ h >>> 15) * 0x85ebca6b; h = (h ^ h >>> 13) * 0xc2b2ae35; return h ^ h >>> 16; }
    static float perlin(float ux, float uy, float uz, int n, int seed) {
        float x = ux * n, y = uy * n, z = uz * n; int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        float fx = x - i, fy = y - j, fz = z - k, sum = 0;
        float wx = fx * fx * fx * (fx * (fx * 6 - 15) + 10), wy = fy * fy * fy * (fy * (fy * 6 - 15) + 10), wz = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        for (int c = 0; c < 8; c++) {
            int a = c & 1, b = c >> 1 & 1, d = c >> 2, h = hash(Math.floorMod(i + a, n), Math.floorMod(j + b, n), Math.floorMod(k + d, n), seed);
            float sz = (h & 0xFFFF) / 32767.5f - 1, an = (h >>> 16) / 65536f * 6.2831853f, r = (float) Math.sqrt(Math.max(0, 1 - sz * sz));
            sum += (a == 1 ? wx : 1 - wx) * (b == 1 ? wy : 1 - wy) * (d == 1 ? wz : 1 - wz) * (r * (float) Math.cos(an) * (fx - a) + r * (float) Math.sin(an) * (fy - b) + sz * (fz - d));
        }
        return sum * 1.5f;
    }
    static float near(float ux, float uy, float uz, int n, int seed) {
        float x = ux * n, y = uy * n, z = uz * n, near = 1; int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        for (int c = 0; c < 27; c++) {
            int a = i + c % 3 - 1, b = j + c / 3 % 3 - 1, d = k + c / 9 - 1, h = hash(Math.floorMod(a, n), Math.floorMod(b, n), Math.floorMod(d, n), seed);
            float px = a + (h & 1023) / 1023f - x, py = b + (h >>> 10 & 1023) / 1023f - y, pz = d + (h >>> 20 & 1023) / 1023f - z;
            near = Math.min(near, px * px + py * py + pz * pz);
        }
        return near;
    }
    static float heads(float x, float y, float z, int n, int seed) { return 1 - (float) Math.sqrt(near(x, y, z, n, seed)); }
    static float round(float x, float y, float z, int n, int seed) { return 1 - near(x, y, z, n, seed); }
    static void makeNoise() {
        noise = new float[128 * 128 * 128 * 2];
        IntStream.range(0, 128).parallel().forEach(k -> { for (int j = 0; j < 128; j++) for (int i = 0; i < 128; i++) {
            float x = (i + .5f) / 128, y = (j + .5f) / 128, z = (k + .5f) / 128; int at = ((k * 128 + j) * 128 + i) * 2;
            float b, d;
            if (variant == 0) {
                b = .8f * perlin(x, y, z, 3, 1) + 1.1f * (heads(x, y, z, 5, 3) - .45f) + .8f * (heads(x, y, z, 11, 4) - .45f) + .5f * (heads(x, y, z, 24, 5) - .45f);
                d = cl(1.35f * (1 - (.55f * heads(x, y, z, 6, 6) + .3f * heads(x, y, z, 13, 7) + .15f * heads(x, y, z, 28, 8))) - .25f);
            } else {
                b = .5f * perlin(x, y, z, 3, 1) + 1.0f * (round(x, y, z, 4, 3) - .72f) + .55f * (round(x, y, z, 9, 4) - .72f) + .27f * (round(x, y, z, 20, 5) - .72f);
                d = cl(1.6f * (.55f * near(x, y, z, 6, 6) + .3f * near(x, y, z, 13, 7) + .15f * near(x, y, z, 28, 8)));
            }
            noise[at] = b; noise[at + 1] = d;
        } });
    }
    static float noise(float x, float y, float z, int c) {       // 0..1 is once around
        x = x * 128 - .5f; y = y * 128 - .5f; z = z * 128 - .5f;
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z); float fx = x - i, fy = y - j, fz = z - k;
        int i0 = i & 127, i1 = i + 1 & 127, j0 = (j & 127) * 128, j1 = (j + 1 & 127) * 128, k0 = (k & 127) * 16384, k1 = (k + 1 & 127) * 16384;
        float a = mix(mix(n(k0 + j0 + i0, c), n(k0 + j0 + i1, c), fx), mix(n(k0 + j1 + i0, c), n(k0 + j1 + i1, c), fx), fy);
        float b = mix(mix(n(k1 + j0 + i0, c), n(k1 + j0 + i1, c), fx), mix(n(k1 + j1 + i0, c), n(k1 + j1 + i1, c), fx), fy);
        return mix(a, b, fz);
    }
    static float n(int at, int c) { return noise[at * 2 + c]; }
    // ---- table: [inst][lid][h][s]
    static void shape(float s, float h, float inst, float lid, float[] o) {
        float x = cl(s) * 31, y = cl(h) * 63, z = cl(inst) * 15; int l = Math.round(cl(lid) * 15);
        int xi = Math.min((int) x, 30), yi = Math.min((int) y, 62), zi = Math.min((int) z, 14); float fx = x - xi, fy = y - yi, fz = z - zi;
        int b0 = ((zi * 16 + l) * 64 + yi) * 128 + xi * 4, b1 = b0 + 16 * 64 * 128;
        for (int k = 0; k < 3; k++) o[k] = mix(mix(mix(table[b0 + k], table[b0 + 4 + k], fx), mix(table[b0 + 128 + k], table[b0 + 132 + k], fx), fy),
                mix(mix(table[b1 + k], table[b1 + 4 + k], fx), mix(table[b1 + 128 + k], table[b1 + 132 + k], fx), fy), fz);
    }
    // ---- maps: s, base, thick, column, inst, lid, wet, steep; two levels
    static final int MAP = 512; static final float[] STEP = {32, 128}; static float[][] maps = new float[2][];
    static float ex, ey, ez, leanX, leanZ, leanY, low, high;
    static float flatAt(double u, double v, int c) {
        double x = u * CloudNoise.SIZE - .5, y = v * CloudNoise.SIZE - .5; int i = (int) Math.floor(x), j = (int) Math.floor(y), m = CloudNoise.SIZE; float fx = (float) (x - i), fy = (float) (y - j);
        int i0 = Math.floorMod(i, m), i1 = Math.floorMod(i + 1, m), j0 = Math.floorMod(j, m), j1 = Math.floorMod(j + 1, m);
        return mix(mix(flat.at(i0, j0, c), flat.at(i1, j0, c), fx), mix(flat.at(i0, j1, c), flat.at(i1, j1, c), fx), fy);
    }
    static float blend(float a, float b, float w) { return (a * (1 - w) + b * w) / (float) Math.sqrt((1 - w) * (1 - w) + w * w); }
    static float strength(double x, double z, float cover, float inst, float[] thin) {
        float small = variant == 0 ? .75f - .5f * ss(.4f, .9f, inst) : .75f - .25f * ss(.4f, .9f, inst);
        float b = blend(flatAt(z / 65536 + .31, x / 65536 + .77, 1), flatAt(x / 16384 + .13, z / 16384 + .57, 0), small);
        thin[0] = cl(.5f - .35f * b);
        return cover <= .001f ? 0 : Math.clamp(.5f + .24f * (b - (float) CloudNoise.cut(cover)), -.5f, 2f);
    }
    static float[] parsed; static WeatherGrid.Ask ask;
    static void maps(float[] v) {
        low = 1e9f; high = 0;
        for (int l = 0; l < 2; l++) {
            float st = STEP[l]; int lv = l; float[] m = maps[l] = new float[MAP * MAP * 8];
            float[] w = new float[MAP * MAP * net.vulkanmod.halcyon.api.WeatherSource.VALUES];
            ask.fill(0, ex - 256 * st, ez - 256 * st, st, MAP, w);
            IntStream.range(0, MAP).parallel().forEach(j -> { float[] c = new float[CloudModel.VALUES], t = new float[3], thin = new float[1];
                for (int i = 0; i < MAP; i++) {
                    CloudModel.cloud(w, (j * MAP + i) * net.vulkanmod.halcyon.api.WeatherSource.VALUES, c, 0);
                    double x = ex + (i - 256) * st, z = ez + (j - 256) * st;
                    float cover = c[0], inst = c[3], s = strength(x, z, cover, inst, thin), dx = strength(x + st, z, cover, inst, t) - s, dz = strength(x, z + st, cover, inst, t) - s;
                    float steep = Math.clamp((float) Math.hypot(dx, dz) / st, 1 / 900f, 1 / 80f), thick = c[2] * (1 - .4f * thin[0] * (1 - ss(.3f, .7f, inst))), sum = 0;
                    s = cl(s);
                    if (s > .2f) for (int h = 0; h < 12; h++) { shape(s, (h + .5f) / 12, inst, c[4], t); sum += t[0]; }
                    int a = (j * MAP + i) * 8; m[a] = s; m[a + 1] = c[1]; m[a + 2] = thick; m[a + 3] = sum / 12 * thick * .1f * (1 + c[5]); m[a + 4] = inst; m[a + 5] = c[4]; m[a + 6] = c[5]; m[a + 7] = steep;
                } });
            for (int a = 0; a < m.length; a += 8) if (m[a] > .1f) { low = Math.min(low, m[a + 1]); high = Math.max(high, m[a + 1] + m[a + 2]); }
        }
    }
    static final class P { float[] m = new float[8], t = new float[3], q = new float[8]; float bill; }
    static void read(float x, float z, float[] o, int n) {
        float far = Math.max(Math.abs(x), Math.abs(z)); int l = far < 7400 ? 0 : 1; float st = STEP[l]; float[] m = maps[l];
        float u = Math.clamp(x / st + 256, 0f, 510.9f), v = Math.clamp(z / st + 256, 0f, 510.9f); int i = (int) u, j = (int) v, a = (j * MAP + i) * 8; float fx = u - i, fz = v - j;
        for (int k = 0; k < n; k++) o[k] = mix(mix(m[a + k], m[a + 8 + k], fx), mix(m[a + MAP * 8 + k], m[a + MAP * 8 + 8 + k], fx), fz);
    }
    static final boolean SMOOTH = !Boolean.getBoolean("streaks");
    static void read1(float x, float z, float[] o) {
        float st = STEP[1]; float[] m = maps[1]; float u = Math.clamp(x / st + 256, 0f, 510.9f), v = Math.clamp(z / st + 256, 0f, 510.9f); int i = (int) u, j = (int) v, a = (j * MAP + i) * 8; float fx = u - i, fz = v - j;
        o[3] = mix(mix(m[a + 3], m[a + 11], fx), mix(m[a + MAP * 8 + 3], m[a + MAP * 8 + 11], fx), fz);
    }
    static float density(float x, float y, float z, P p, boolean fine) { return density(x, y, z, p, fine, null); }
    static float density(float x, float y, float z, P p, boolean fine, float[] of) {        // xz from the eye, y the world's height
        float px = x - leanX * (y - leanY), pz = z - leanZ * (y - leanY); float[] m = p.m, t = p.t;
        read(px, pz, m, 8);
        if (of != null) { int k = LIGHT.equals("new") ? 3 : 1; System.arraycopy(of, k, m, k, 8 - k); };
        float h = (y - m[1]) / m[2];
        if (h <= 0 || h >= 1 || m[0] < .12f) return 0;
        shape(m[0], h, m[4], m[5], t);
        float wx = (x + ex) / 1024, wy = y / 1024, wz = (z + ez) / 1024;
        if (variant == 0) {
            float out = noise(wx, wy, wz, 0) * t[2] * 130; if (fine) out -= (noise(wx * 4, wy * 4, wz * 4, 1) - .4f) * t[1] * 60;
            shape(m[0] + out * m[7], h, m[4], m[5], t);
            p.bill = 0;
            return t[0] * .1f * (1 + m[6]);
        }
        float b = noise(wx, wy, wz, 0), out = b * t[2] * BILL, tall = ss(350, 1000, m[2]);
        if (tall > 0) { float g = noise((x + ex) / 3520 + .37f, y / 3520, (z + ez) / 3520 + .61f, 0); out += g * t[2] * BIG * tall; b = mix(b, b * .5f + g * .8f, tall); } if (fine) { float sm = noise(wx * 4, wy * 4, wz * 4, 0); out += sm * t[2] * SMALL - (noise(wx * 4, wy * 4, wz * 4, 1) - .4f) * t[1] * FRAY; b += .45f * sm; }
        p.bill = b;
        shape(m[0] + out * m[7], Math.clamp(h + (h * ROOM * t[2] * (BILL + BIG * tall) - out * mix(1, ss(0, .2f, h), ss(.05f, .3f, m[4]))) / m[2], .001f, 1f), m[4], m[5], t);
        return Math.min(t[0] * mix(1.4f, 2.4f, ss(.05f, .4f, m[4])), 1) * .1f * (1 + m[6]);
    }
    /** The light's way: "true" to the end of the cloud, or as the game does it: "old" up to the next height of the volume of light, "new" up to the next two, blended. */
    static final String LIGHT = System.getProperty("light", "true");
    static final int HEIGHTS = 32, COLUMNS = 256;
    static final float[][] volume = new float[2][];
    static float slantX, slantZ, slantW, from;
    /** cloud_light.comp */
    static void volume(float lx, float ly, float lz) {
        slantX = lx / ly; slantZ = lz / ly; slantW = 1 / ly; from = Math.min(low + 200, high);
        if (LIGHT.equals("true")) return;
        float layer = (high - low) / HEIGHTS;
        for (int l = 0; l < 2; l++) {
            float wide = STEP[l] * MAP / COLUMNS; float[] v = volume[l] = new float[COLUMNS * COLUMNS * HEIGHTS];
            int looks = 2 * Math.clamp((int) Math.ceil(.5 * layer * slantW / wide), 1, 6);
            IntStream.range(0, COLUMNS).parallel().forEach(j -> { P p = new P(); for (int i = 0; i < COLUMNS; i++) {
                float x = (i + .5f - COLUMNS / 2) * wide, z = (j + .5f - COLUMNS / 2) * wide, y = high, dy = layer / looks, sum = 0;
                for (int k = HEIGHTS - 1; k >= 0; k--, y -= layer) for (int n = 0; n < looks; n++) {
                    float h = y - (n + .5f) * dy;
                    sum += density(x + slantX * (h - from), h, z + slantZ * (h - from), p, false) * dy * slantW;
                    if (n == looks / 2 - 1) v[(k * COLUMNS + j) * COLUMNS + i] = Math.min(sum, 200);
                }
            } });
        }
    }
    static float above(float x, float y, float z) {
        if (y >= high) return 0;
        x -= slantX * (y - from); z -= slantZ * (y - from);
        int l = Math.max(Math.abs(x), Math.abs(z)) < 7400 ? 0 : 1; float wide = STEP[l] * MAP / COLUMNS, k = Math.clamp((y - low) / (high - low) * HEIGHTS, .5f, HEIGHTS - .5f) - .5f;
        float u = Math.clamp(x / wide + COLUMNS / 2 - .5f, 0f, COLUMNS - 1.001f), w = Math.clamp(z / wide + COLUMNS / 2 - .5f, 0f, COLUMNS - 1.001f); int k0 = Math.min((int) k, HEIGHTS - 2), i = (int) u, j = (int) w; float[] v = volume[l];
        float[] at = new float[2];
        for (int n = 0; n < 2; n++) { int a = ((k0 + n) * COLUMNS + j) * COLUMNS + i; at[n] = mix(mix(v[a], v[a + 1], u - i), mix(v[a + COLUMNS], v[a + COLUMNS + 1], u - i), w - j); }
        return mix(at[0], at[1], k - k0);
    }
    static float before(float x, float y, float z, P p, P q, float lx, float ly, float lz, float spot) {
        if (LIGHT.equals("true")) {
            float sum = 0;
            for (float e = 0, d = 12; e < 9000 && y + ly * e < high; e += d, d = Math.min(d * 1.12f, 60)) { float g = e + d * spot; sum += density(x + lx * g, y + ly * g, z + lz * g, q, false) * d; }
            return sum;
        }
        float layer = (high - low) / HEIGHTS, apart = layer * slantW, next = (float) Math.ceil((y + 52 / slantW - low) / layer - .5), way = (Math.min(low + (next + .5f) * layer, high) - y) * slantW;
        int looks = apart < 70 ? 2 : apart < 250 ? 3 : apart < 600 ? 4 : 5; if (LIGHT.endsWith("8")) looks = 8;
        float sum = 0, done = 0;
        if (LIGHT.startsWith("old")) {
            for (int j = 1; j <= looks; j++) { float to = (float) (j * j) / (looks * looks), g = way * mix(done, to, spot); sum += density(x + lx * g, y + ly * g, z + lz * g, q, false, LIGHT.equals("old") ? p.m : null) * way * (to - done); done = to; }
            return sum + above(x + lx * way, y + ly * way, z + lz * way);
        }
        float[] of = LIGHT.equals("new") ? p.m : null;        // "whole": every look reads its own place's numbers
        // the first height counts less and less as it comes near, so nothing jumps when the next one takes its place
        float share = Math.clamp((way - 52) / apart, 0f, 1f), way2 = Math.min(way + apart, (high - y) * slantW), first = 0; way2 = Math.max(way2, way);
        for (int j = 1; j <= looks; j++) { float to = (float) (j * j) / (looks * looks), g = way * mix(done, to, spot); first += density(x + lx * g, y + ly * g, z + lz * g, q, false, of) * way * (to - done); done = to; }
        if (share >= .999f) return first + above(x + lx * way, y + ly * way, z + lz * way);
        int more = apart < 250 ? 1 : apart < 600 ? 2 : 3;
        for (int j = 0; j < more; j++) { float g = mix(way, way2, (j + spot) / more); sum += density(x + lx * g, y + ly * g, z + lz * g, q, false, of) * (way2 - way) / more; }
        return first + mix(sum + above(x + lx * way2, y + ly * way2, z + lz * way2), above(x + lx * way, y + ly * way, z + lz * way), share);
    }
    static float ROOM = Float.parseFloat(System.getProperty("room", ".5")), BIG = 420, BILL = 170, FRAY = 50, SMALL = 60;
    static float hg(float c, float g) { float k = Math.max(1 + g * g - 2 * g * c, 1e-4f); return (1 - g * g) / (4 * (float) Math.PI * k * (float) Math.sqrt(k)); }
    static float height(float t, float dy, float f) { return ey + t * (dy + f * t / 796000f); }

    static void scene(String text, float x, float y, float z, float yaw, float pitch, float sunUp, float sunYaw, int W, int H, float[] img) {
        ex = x; ey = y; ez = z;
        parsed = HazeAir.parse(text); ask = HazeAir.ask(null, parsed);
        float[] one = new float[net.vulkanmod.halcyon.api.WeatherSource.VALUES], c1 = new float[CloudModel.VALUES]; ask.fill(0, x, z, 1, 1, one); CloudModel.cloud(one, 0, c1, 0);
        leanX = c1[10]; leanZ = c1[11]; leanY = c1[1];
        maps(parsed);
        float cu = (float) Math.sqrt(1 - sunUp * sunUp), lx = -(float) Math.sin(Math.toRadians(sunYaw)) * cu, lz = (float) Math.cos(Math.toRadians(sunYaw)) * cu, ly = sunUp;
        volume(lx, ly, lz);
        double yw = Math.toRadians(yaw), pt = Math.toRadians(pitch);
        double[] f = {-Math.sin(yw) * Math.cos(pt), -Math.sin(pt), Math.cos(yw) * Math.cos(pt)}, r = {-Math.cos(yw), 0, -Math.sin(yw)}, u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        double tan = Math.tan(Math.toRadians(35));
        float warm = ss(.45f, .02f, sunUp); float[] sun = {20, 20 * mix(.97f, .62f, warm), 20 * mix(.93f, .32f, warm)}, up = {.9f * mix(1, .7f, warm), 1.4f * mix(1, .7f, warm), 2.5f * mix(1, .7f, warm)};
        for (int k = 0; k < 3; k++) up[k] *= sunUp > .07f ? 1.1f : .08f;          // dusk: the sun alone lights them
        IntStream.range(0, H).parallel().forEach(j -> { P p = new P(), q = new P(); for (int i = 0; i < W; i++) {
            double a = (2 * (i + .5) / W - 1) * tan * W / H, b = (1 - 2 * (j + .5) / H) * tan;
            double dx = f[0] + r[0] * a + u[0] * b, dy = f[1] + r[1] * a + u[1] * b, dz = f[2] + r[2] * a + u[2] * b, le = Math.sqrt(dx * dx + dy * dy + dz * dz);
            float x1 = (float) (dx / le), y1 = (float) (dy / le), z1 = (float) (dz / le), fl = x1 * x1 + z1 * z1;
            float[] o = new float[3];
            float t0 = -1, t1 = 60000, land = 60000;
            // land: a flat sea at 70
            if (y1 < 0) { double A = fl / 796000, B = y1, C = ey - 70, D = B * B - 4 * A * C; if (D > 0) land = (float) ((-B - Math.sqrt(D)) / (2 * A)); }
            float st = 40; for (float t = 0; t < Math.min(land, 60000); t += st) { st = Math.max(20, t * .01f); float Y = height(t, y1, fl); if (Y > low && Y < high) { if (t0 < 0) t0 = Math.max(0, t - st); t1 = t + st; } }
            t1 = Math.min(t1, land);
            float light = 1, fs = 0, fw = 0;
            float mu = x1 * lx + y1 * ly + z1 * lz, ph0 = mix(hg(mu, .8f), hg(mu, -.25f), .3f), ph1 = mix(hg(mu, .35f), hg(mu, -.1f), .4f);
            if (t0 >= 0 && t1 > t0) {
                float grow = (float) Math.log(Math.max(t1, 64) / Math.max(t0, 64)) / 90, least = Math.max(16, (t1 - t0) / 400), t = t0; int empty = 9;
                float jit = (float) (52.9829189 * ((i * .06711056 + j * .00583715) % 1)) % 1; t += Math.max(t * grow, least) * jit;
                for (int n = 0; n < 220 && t < t1; n++) {
                    float lo = Math.max(t * grow, least), dt = empty > 5 ? lo : lo * .3f, X = x1 * t, Y = height(t, y1, fl), Z = z1 * t, dens = density(X, Y, Z, p, lo < 160);
                    if (dens <= 0) { empty++; t += dt; continue; }
                    if (empty > 5) { empty = 0; t = Math.max(t0, t - lo * .8f); continue; }
                    empty = 0;
                    float bill = p.bill, base = p.m[1], thick = p.m[2], col = p.m[3], before = before(X, Y, Z, p, q, lx, ly, lz, (jit + .618034f * n) % 1);
                    read1(X - leanX * (Y - leanY), Z - leanZ * (Y - leanY), q.q); if (SMOOTH) col = q.q[3];
                    float in = cl((Y - base) / thick), direct = ph0 * exp(-before) + ph1 * .55f * exp(-before * .22f), white = 1 - 1 / (1 + .11f * col);
                    direct += (.25f + .75f * Math.max(ly, 0)) / 3.14159f * white / (1 + .11f * before);
                    float open = .5f * (.5f + .5f * in) / (1 + .11f * col * (1 - in));
                    if (variant > 0) { float hol = .6f + .4f * ss(-.45f, .35f, bill); open = hol * (.8f / (1 + .11f * col * (1 - in)) + .3f + .3f * in); direct *= .4f + .6f * hol; }
                    float pass = exp(-dens * dt), w = light * (1 - pass);
                    for (int k = 0; k < 3; k++) o[k] += w * (sun[k] * direct + up[k] * open + .085f * (sun[k] * ly / 3.14159f + up[k]) * new float[]{1, .9f, .6f}[k]);
                    fs += w * t; fw += w; light *= pass; if (light < .01f) { light = 0; break; } t += dt;
                }
            }
            float e = Math.max(y1, 0), blue = (float) Math.exp(-3.5 * e);
            float[] sky = {mix(.35f, 1.6f, blue), mix(.8f, 2.2f, blue), mix(2.2f, 3.2f, blue)};
            if (y1 < 0 && land < 60000) { float hz = exp(-land / 9000); for (int k = 0; k < 3; k++) sky[k] = mix(sky[k], new float[]{.8f, .7f, .25f}[k], hz); }
            float far = fw > 0 ? fs / fw : 0, air = exp(-far / 16000);
            for (int k = 0; k < 3; k++) { float cloud = o[k] * air + (1 - light) * (1 - air) * new float[]{1.6f, 2.2f, 3.2f}[k]; float v = (sky[k] * light + cloud) * .34f; v = v * (2.51f * v * .6f + .03f) / (v * .6f * (2.43f * v * .6f + .59f) / .6f + .14f); img[(j * W + i) * 3 + k] = cl(v); }
        } });
    }
    public static void main(String[] a) throws Exception {
        variant = Integer.parseInt(a[1]); if (System.getProperty("bill") != null) BILL = Float.parseFloat(System.getProperty("bill")); if (System.getProperty("fray") != null) FRAY = Float.parseFloat(System.getProperty("fray"));
        long t0 = System.nanoTime();
        try (var in = new FileInputStream(a[2])) { table = CloudShapes.load(in).v; }
        flat = CloudNoise.make(); makeNoise();
        int W = 760, H = 428, n = a.length - 3; var out = new BufferedImage(W * 2, H * ((n + 1) / 2), BufferedImage.TYPE_INT_RGB);
        for (int s = 0; s < n; s++) {
            float[] img = new float[W * H * 3];
            switch (a[3 + s]) {
                case "fair" -> scene("temp:20;damp:0.55;low:0.55;rising:0.35;inst:0.45;wind:3", 0, 220, -900, 0, -12, .8f, 90, W, H, img);
                case "row" -> scene("temp:24;damp:0.42;low:0.4;rising:0.45;inst:0.35;lid:2.2;wind:4", 0, 220, -900, 90, -8, .7f, 120, W, H, img);
                case "tower" -> scene("temp:26;damp:0.7;low:0.62;rising:0.8;inst:1;storm:1;wind:5;sx:-5000;sz:-900;spot:3000", 0, 220, -900, 90, -10, .25f, 40, W, H, img);
                case "towerback" -> scene("temp:26;damp:0.7;low:0.62;rising:0.8;inst:1;storm:1;wind:5;sx:-5000;sz:-900;spot:3000", 0, 220, -900, 90, -10, .25f, 100, W, H, img);
                case "stormw" -> scene("temp:26;damp:0.7;low:0.62;rising:0.8;inst:1;storm:1;wind:5;sx:-5000;sz:-900;spot:3000", 1500, 220, 2600, 120, -14, .25f, 90, W, H, img);
                case "heads" -> scene("temp:26;damp:0.6;low:0.5;rising:0.8;inst:1;storm:0.3;wind:3;sx:-3500;sz:-900;spot:2000", 0, 220, -900, 90, -14, .3f, 20, W, H, img);
                case "headsback" -> scene("temp:26;damp:0.6;low:0.5;rising:0.8;inst:1;storm:0.3;wind:3;sx:-3500;sz:-900;spot:2000", 0, 220, -900, 90, -14, .2f, 120, W, H, img);
                case "dusk" -> scene("temp:20;damp:0.7;low:0.7;rising:0.8;inst:1;storm:1;wind:5;sx:-7000;sz:-900;spot:3000", 0, 900, -900, 90, 0, .07f, 0, W, H, img);
                case "duskside" -> scene("temp:20;damp:0.7;low:0.7;rising:0.8;inst:1;storm:1;wind:5;sx:-7000;sz:-900;spot:3000", 0, 1100, -900, 100, 0, .07f, -40, W, H, img);
                case "land" -> scene("temp:20;damp:0.55;low:0.62;rising:0.35;inst:0.45;wind:3", 0, 560, -900, 0, 12, .7f, 120, W, H, img);
                case "grey" -> scene("temp:12;damp:0.85;low:1;rising:0.3;inst:0.05;lid:1.5;rain:0.1;wind:4", 0, 150, -900, 0, -12, .8f, 90, W, H, img);
            }
            for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) { int q = (j * W + i) * 3, rgb = 0; for (int k = 0; k < 3; k++) rgb = rgb << 8 | (int) (255 * Math.pow(img[q + k], 1 / 2.2)); out.setRGB(s % 2 * W + i, s / 2 * H + j, rgb); }
            System.out.printf("%s %.1f s, %.0f to %.0f%n", a[3 + s], (System.nanoTime() - t0) * 1e-9, low, high);
        }
        javax.imageio.ImageIO.write(out, "png", new File(a[0]));
    }
}
