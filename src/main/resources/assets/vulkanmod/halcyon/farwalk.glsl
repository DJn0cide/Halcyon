// Far land as columns of blocks, walked by the ray (Farfield's docs/drawing-test.md says why not triangles; the arrays: FarLayout.java, FarLand.java).
// Every level is a square of tiles with columns twice as wide as the one inside it. A ray walks cells as large as the empty air allows: above every
// 1, 2, 4 .. 128 columns stands their highest block. The land stays flat and rays bend instead: y = o.y + t * (d.y + k * t), k = |d.xz|^2 / 2R.
// The including shader enables GL_EXT_buffer_reference first.
layout(buffer_reference, std430, buffer_reference_align = 8) readonly buffer FarWords { uint v[]; };
layout(buffer_reference, std430) readonly buffer FarParams {
    mat4 invViewProj, prevViewProj;
    vec4 eye;         // xyz the eye from the camera (view bobbing), w the eye's world height
    vec4 camDelta;    // xyz camera - previous camera, w 1 when a previous frame exists
    vec4 jitter;      // xy as in primary.comp, zw the camera within its chunk
    ivec4 dims;       // width, height, levels, tiles along a square
    vec4 bend;        // x 1 / 2R, y highest block, z floor, w how far the land reaches
    ivec4 near;       // xy the camera's chunk, z chunks around it that can be in the scene, w FarPass.mode
    vec4 level[8];    // xy: eye minus the square's corner in blocks, z: blocks a column, w: 1 / z
    ivec4 origin[8];  // xy: the square's corner in columns of the level, zw: corner of the finer square inside it
    FarWords tables;  // tile numbers [level][tile] (0: an empty one), highest blocks [level][tile], [level][2 x 2 tiles], then the chunks in the scene
    FarWords heights; // [tile] 2730 words, two numbers each: highest block of 1, 2, 4 .. 32 columns, each size in Morton order
    FarWords columns; // [tile] 4096 in Morton order: first run (20 bits, from the tile's own) and number of runs
    FarWords runBase;
    FarWords runs;    // top above the floor (12 bits), colour (20 bits, 0 = air); from the top down, the last goes on to the floor
    FarWords colours; // sRGB, what it is in the highest byte
};
layout(push_constant) uniform FarPush { FarParams p; };

struct FarHit { float t; uint side; uint colour; float deep; };   // side: 0 up, 1 down, 2 -x, 3 +x, 4 -z, 5 +z; deep: blocks below the column's top
const vec3 FAR_NORMAL[6] = vec3[](vec3(0, 1, 0), vec3(0, -1, 0), vec3(-1, 0, 0), vec3(1, 0, 0), vec3(0, 0, -1), vec3(0, 0, 1));
const uint FAR_BASE[6] = uint[](0u, 4096u, 5120u, 5376u, 5440u, 5456u);

uint farMorton(uvec2 c) {
    c = (c | c << 4) & 0x0F0Fu; c = (c | c << 2) & 0x3333u; c = (c | c << 1) & 0x5555u;
    return c.x | c.y << 1;
}

uint farUnder = 0u;   // the run under the one that was hit, for water: as in runs

// Where a ray that is at height y0 when it comes into the column and y1 when it leaves meets it.
bool farColumn(uint tile, uint code, float y0, float y1, uint entered, out float y, out uint side, out uint colour) {
    uint w = p.columns.v[tile * 4096u + code], n = w >> 20;
    uint r = p.runBase.v[tile] + (w & 0xFFFFFu);
    bool found = false;
    uint a = p.runs.v[r];
    for (uint i = 0u; i < n; i++) {
        uint b = i + 1u < n ? p.runs.v[r + i + 1u] : 0u;
        float top = float(a & 4095u) + p.bend.z, bottom = float(b & 4095u) + p.bend.z;
        uint col = a >> 12;
        a = b;
        if (top <= y0) {
            if (y1 >= y0) break;
            if (col == 0u) continue;
            if (top > y1) { y = top; side = 0u; colour = col; farUnder = b; return true; }
            break;
        }
        if (col == 0u) continue;
        if (bottom <= y0) { y = y0; side = entered; colour = col; farUnder = b; return true; }
        if (bottom < y1) { y = bottom; side = 1u; colour = col; found = true; }
    }
    return found;
}

// o: from the eye in x and z, world height in y. Looks between t and tmax.
bool farWalk(vec3 o, vec3 d, float t, float tmax, out FarHit h) {
    float k = p.bend.x * dot(d.xz, d.xz);
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), id = 1.0 / dh;
    ivec2 up = ivec2(greaterThan(dh, vec2(0.0)));
    int L = 0, m = 4, levels = p.dims.z, wide = p.dims.w, S = wide * 64;
    ivec2 c;
    for (;; L++) {
        if (L == levels) return false;
        c = ivec2(floor((o.xz + d.xz * t + p.level[L].xy) * p.level[L].w));
        if (all(greaterThanEqual(c, ivec2(0))) && all(lessThan(c, ivec2(S)))) break;
    }
    uint entered = 0u;
    if (t > 0.0) {        // it comes in from land in the scene, through a chunk's side: which one
        vec2 e = abs(fract((o.xz + d.xz * t + p.jitter.zw) / 16.0 + 0.5) - 0.5);
        entered = e.x < e.y ? (up.x == 1 ? 2u : 3u) : (up.y == 1 ? 4u : 5u);
    }
    float y0 = o.y + t * (d.y + k * t);
    for (int i = 0; i < 2048; i++) {
        if (((c.x | c.y) & ~(S - 1)) != 0) {      // out of this square: go on in the next coarser one
            if (++L >= levels) return false;
            c = (c + p.origin[L - 1].xy >> 1) - p.origin[L].xy;
            m = max(m - 1, 0);
            continue;
        }
        vec4 lv = p.level[L];
        ivec2 q = c - p.origin[L].zw;
        bool finer = L > 0 && ((q.x | q.y) & ~(S / 2 - 1)) == 0;
        if (finer && m < 6) {
            ivec2 lo = 2 * (c + p.origin[L].xy) - p.origin[L - 1].xy;
            L--;
            c = clamp(ivec2(floor((o.xz + d.xz * t + p.level[L].xy) * p.level[L].w)), lo, lo + 1);
            if (entered == 2u) c.x = lo.x; else if (entered == 3u) c.x = lo.x + 1; else if (entered == 4u) c.y = lo.y; else if (entered == 5u) c.y = lo.y + 1;
            continue;
        }
        ivec2 cm = c >> m;
        vec2 tb = (vec2(cm + up << m) * lv.z - lv.xy - o.xz) * id;
        bool alongX = tb.x < tb.y;
        float t1 = max(alongX ? tb.x : tb.y, t), te = min(t1, tmax), y1 = o.y + te * (d.y + k * te);
        uint tile = 0u, code = 0u, top;
        if (m >= 6) {
            int at = m == 6 ? (levels + L) * wide * wide + cm.y * wide + cm.x : (2 * levels * wide * wide) + (L * wide / 2 + cm.y) * wide / 2 + cm.x;
            top = p.tables.v[at];
        } else {
            tile = p.tables.v[(L * wide + (c.y >> 6)) * wide + (c.x >> 6)];
            code = farMorton(uvec2(c & 63));
            uint e = FAR_BASE[m] + (code >> 2 * m), pair = p.heights.v[tile * 2730u + (e >> 1)];
            top = (e & 1u) != 0u ? pair >> 16 : pair & 0xFFFFu;
        }
        float H = float(top) + p.bend.z;
        if (min(y0, y1) - k * (te - t) * (te - t) * 0.25 < H) {
            if (m > 0) {
                float slope = d.y + 2.0 * k * t;
                if (y0 > H && slope < 0.0) {      // it can only meet something below H: go straight to where it gets there
                    float tj = t + (H - y0) / slope;
                    if (tj < te && tj > t) {
                        t = tj;
                        y0 = o.y + t * (d.y + k * t);
                        c = clamp(ivec2(floor((o.xz + d.xz * t + lv.xy) * lv.w)), cm << m, (cm + 1 << m) - 1);
                        entered = 0u;
                    }
                }
                if (finer) { m = m == 6 ? 5 : 6; continue; }   // 6 or 7 here; the same cell is one higher in the finer square
                m--;
                continue;
            }
            float y;
            if (farColumn(tile, code, y0, y1, entered, y, h.side, h.colour)) {
                h.t = y == y0 || y0 == y1 ? t : t + (te - t) * (y - y0) / (y1 - y0);
                h.deep = H - y;
                return true;
            }
        }
        if (t1 >= tmax) return false;
        t = t1; y0 = y1;
        if (y0 > p.bend.y && d.y + 2.0 * k * t >= 0.0) return false;
        if (y0 < p.bend.z) return false;          // fell off where no tile is loaded
        ivec2 lo = cm << m, n = clamp(ivec2(floor((o.xz + d.xz * t + lv.xy) * lv.w)), lo, lo + (1 << m) - 1);
        if (alongX) { n.x = up.x == 1 ? lo.x + (1 << m) : lo.x - 1; entered = up.x == 1 ? 2u : 3u; }
        else { n.y = up.y == 1 ? lo.y + (1 << m) : lo.y - 1; entered = up.y == 1 ? 4u : 5u; }
        ivec2 parent = n >> m + 1;
        c = n;
        if (m < 7 && any(notEqual(parent, cm >> 1))) m++;
    }
    return false;
}

bool farChunkShown(ivec2 c) {
    uint i = uint(c.y & 127) << 7 | uint(c.x & 127);
    return (p.tables.v[p.dims.z * p.dims.w * p.dims.w * 9 / 4 + (i >> 5)] >> (i & 31u) & 1u) != 0u;
}

// The camera's ray through far land: only where no chunk stands in the scene (NearMask.java). from: where the stretch began in which it hit.
bool farSee(vec3 o, vec3 d, out FarHit h, out float from) {
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), id = 16.0 / abs(dh);
    ivec2 step_ = ivec2(sign(dh)), c = ivec2(floor(p.jitter.zw / 16.0));
    vec2 f = p.jitter.zw / 16.0 - vec2(c), next = mix(1.0 - f, f, lessThan(dh, vec2(0.0))) * id;
    float t = 0.0;
    from = 0.0;
    if (p.near.w == 2) return farWalk(o, d, 0.0, p.bend.w, h);
    bool open = false;
    for (int i = 0; i < 160; i++) {
        bool outside = max(abs(c.x), abs(c.y)) > p.near.z, shown = !outside && farChunkShown(p.near.xy + c);
        if (!open && !shown) { open = true; from = t; }
        if (outside) return farWalk(o, d, from, p.bend.w, h);
        if (open && shown) {
            if (farWalk(o, d, from, t, h)) return true;
            open = false;
        }
        t = min(next.x, next.y);
        if (next.x < next.y) { next.x += id.x; c.x += step_.x; } else { next.y += id.y; c.y += step_.y; }
    }
    return false;
}
