// Far land as columns of blocks, walked by the ray (Farfield's docs/drawing-test.md says why not triangles; the arrays: FarLayout.java, FarLand.java).
// Every level is a square of tiles with columns twice as wide as the one inside it. A ray walks cells as large as the empty air allows: above every
// 1, 2, 4 .. 128 columns stands their highest block. The land stays flat and rays bend instead: y = o.y + t * (d.y + k * t), k = |d.xz|^2 / 2R.
// The including shader has farparams.glsl before this, and says what fp (FarParams) is.
struct FarHit { float t; uint side; uint colour; float deep; };   // side: 0 up, 1 down, 2 -x, 3 +x, 4 -z, 5 +z; deep: blocks below the column's top
const vec3 FAR_NORMAL[6] = vec3[](vec3(0, 1, 0), vec3(0, -1, 0), vec3(-1, 0, 0), vec3(1, 0, 0), vec3(0, 0, -1), vec3(0, 0, 1));
const uint FAR_BASE[6] = uint[](0u, 4096u, 5120u, 5376u, 5440u, 5456u);

uint farMorton(uvec2 c) {
    c = (c | c << 4) & 0x0F0Fu; c = (c | c << 2) & 0x3333u; c = (c | c << 1) & 0x5555u;
    return c.x | c.y << 1;
}

float farFrom = 0.0;       // nearer than that there is no far land above ground for farSee's ray (far_beam.comp)
float farMost = 1e9;       // blocks farSee looks at most. In water the ray is below the sea's top everywhere, so farWalk can skip nothing: 2,048 steps a ray to see what no light comes back from
bool farInWater = false;   // the ray is in water: water columns do not stop it
bool farCave = false;     // the ray is in the caves deep under the land: tiles of their own, rock all the way up, with open space in place of the highest blocks (CaveSpace.java)
uint farAt = 0u;      // the column that was hit: 4096 * tile + its Morton number, and how wide it is
float farWide = 1.0;
uint farUnder = 0u;   // the run under the one that was hit, for water: as in runs

// Where a ray that is at height y0 when it comes into the column and y1 when it leaves meets it.
bool farColumn(uint tile, uint code, float y0, float y1, uint entered, out float y, out uint side, out uint colour) {
    uint w = fp.columns.v[tile * 4096u + code], n = w >> 20;
    uint r = fp.runBase.v[2u * tile] + (w & 0xFFFFFu);
    bool found = false;
    uint a = fp.runs.v[r];
    for (uint i = 0u; i < n; i++) {
        uint b = i + 1u < n ? fp.runs.v[r + i + 1u] : 0u;
        float top = float(a & 4095u) + fp.bend.z, bottom = float(b & 4095u) + fp.bend.z;
        uint col = a >> 12;
        a = b;
        if (farInWater && (fp.colours.v[col] >> 24 & 1u) != 0u) col = 0u;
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
    float k = fp.bend.x * dot(d.xz, d.xz);
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), id = 1.0 / dh;
    ivec2 up = ivec2(greaterThan(dh, vec2(0.0)));
    float above = o.y + t * (d.y + k * t) - fp.bend.y;
    bool jumped = above > 0.0;
    if (jumped) {         // it starts above all land: go straight to where it comes down to the highest, if it ever does
        float slope = d.y + 2.0 * k * t, q = slope * slope - 4.0 * k * above;
        if (slope >= 0.0 || q <= 0.0) return false;
        t += 2.0 * above / (sqrt(q) - slope);
        if (t >= tmax) return false;
    }
    int L = 0, m = 4, levels = farCave ? fp.origin[0].z : fp.dims.z, wide = fp.dims.w, S = wide * 64;
    ivec2 c;
    for (;; L++) {
        if (L == levels) return false;
        c = ivec2(floor((o.xz + d.xz * t + fp.level[L].xy) * fp.level[L].w));
        if (all(greaterThanEqual(c, ivec2(0))) && all(lessThan(c, ivec2(S)))) break;
    }
    uint entered = 0u;
    if (t > 0.0 && !jumped) {        // it comes in from land in the scene, through a chunk's side: which one
        vec2 e = abs(fract((o.xz + d.xz * t + fp.jitter.zw) / 16.0 + 0.5) - 0.5);
        entered = e.x < e.y ? (up.x == 1 ? 2u : 3u) : (up.y == 1 ? 4u : 5u);
    }
    float y0 = o.y + t * (d.y + k * t);
    vec4 lv = fp.level[L];             // of the level it is in: read once, not at every step
    ivec4 lies = fp.origin[L];
    for (int i = 0; i < 2048; i++) {
        if (((c.x | c.y) & ~(S - 1)) != 0) {      // out of this square: go on in the next coarser one
            if (++L >= levels) return false;
            c = c + lies.xy >> 1;
            lies = fp.origin[L];
            lv = fp.level[L];
            c -= lies.xy;
            m = max(m - 1, 0);
            continue;
        }
        ivec2 q = c - lies.zw;
        bool finer = L > 0 && ((q.x | q.y) & ~(S / 2 - 1)) == 0;
        if (finer && m < 6) {
            ivec2 lo = 2 * (c + lies.xy);
            L--;
            lies = fp.origin[L];
            lv = fp.level[L];
            lo -= lies.xy;
            c = clamp(ivec2(floor((o.xz + d.xz * t + lv.xy) * lv.w)), lo, lo + 1);
            if (entered == 2u) c.x = lo.x; else if (entered == 3u) c.x = lo.x + 1; else if (entered == 4u) c.y = lo.y; else if (entered == 5u) c.y = lo.y + 1;
            continue;
        }
        ivec2 cm = c >> m;
        vec2 tb = (vec2(cm + up << m) * lv.z - lv.xy - o.xz) * id;
        bool alongX = tb.x < tb.y;
        float t1 = max(alongX ? tb.x : tb.y, t), te = min(t1, tmax), y1 = o.y + te * (d.y + k * te);
        uint tile = 0u, code = 0u, top;
        bool free = false;
        if (m >= 6) {
            int at = m == 6 ? (levels + L) * wide * wide + cm.y * wide + cm.x : (2 * levels * wide * wide) + (L * wide / 2 + cm.y) * wide / 2 + cm.x;
            top = fp.tables.v[at];
        } else {
            tile = fp.tables.v[(farCave ? fp.origin[0].w : 0) + (L * wide + (c.y >> 6)) * wide + (c.x >> 6)];
            code = farMorton(uvec2(c & 63));
            if (farCave && m > 0) {               // is the way through this square inside one of the two slabs in which it is all open?
                uint s = tile * 2730u + 2u * (FAR_BASE[m] - 4096u + (code >> 2 * m)), a = fp.heights.v[s], b = fp.heights.v[s + 1u];
                float lo = min(y0, y1) - fp.bend.z, hi = max(y0, y1) - fp.bend.z;
                free = tile == 0u || lo > float(a & 0xFFFFu) && hi < float(a >> 16) || lo > float(b & 0xFFFFu) && hi < float(b >> 16);      // tile 0: not here yet, nothing to meet
                if (!free) { m--; continue; }
            }
            uint e = FAR_BASE[m] + (code >> 2 * m), pair = fp.heights.v[tile * 2730u + (e >> 1)];
            top = (e & 1u) != 0u ? pair >> 16 : pair & 0xFFFFu;
        }
        float H = float(top) + fp.bend.z;
        if (farCave ? !free : min(y0, y1) - k * (te - t) * (te - t) * 0.25 < H) {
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
                farAt = tile * 4096u + code;
                farWide = lv.z;
                return true;
            }
        }
        if (t1 >= tmax) return false;
        t = t1; y0 = y1;
        if (y0 > fp.bend.y && d.y + 2.0 * k * t >= 0.0) return false;
        if (y0 < fp.bend.z) return false;          // fell off where no tile is loaded
        ivec2 lo = cm << m, n = clamp(ivec2(floor((o.xz + d.xz * t + lv.xy) * lv.w)), lo, lo + (1 << m) - 1);
        if (alongX) { n.x = up.x == 1 ? lo.x + (1 << m) : lo.x - 1; entered = up.x == 1 ? 2u : 3u; }
        else { n.y = up.y == 1 ? lo.y + (1 << m) : lo.y - 1; entered = up.y == 1 ? 4u : 5u; }
        ivec2 parent = n >> m + 1;
        c = n;
        if (m < (farCave ? 5 : 7) && any(notEqual(parent, cm >> 1))) m++;
    }
    return false;
}

// Where the ray leaves the loaded chunks underground: on through the caves. One that is no cave there (a narrow tunnel, a cave's mouth) meets rock at once
// and goes the common way. Nothing met: it is dark as far as anybody sees.
bool farGo(vec3 o, vec3 d, float t, float tmax, out FarHit h) {
    if (fp.origin[0].z > 0 && t > 0.0) {
        farCave = true;
        if (!farWalk(o, d, t, tmax, h)) { h.t = min(tmax, 4000.0); h.side = 0u; h.colour = 0u; h.deep = 0.0; return true; }
        if (h.t > t + 1e-3) return true;
        farCave = false;
    }
    t = max(t, farFrom);
    return t < tmax && farWalk(o, d, t, tmax, h);
}

bool farChunkShown(ivec2 c) {
    uint i = uint(c.y & 127) << 7 | uint(c.x & 127);
    return (fp.tables.v[fp.dims.z * fp.dims.w * fp.dims.w * 9 / 4 + (i >> 5)] >> (i & 31u) & 1u) != 0u;
}

// A ray through far land: only where no chunk stands in the scene (NearMask.java). o as in farWalk; from: where the stretch began in which it hit.
bool farSee(vec3 o, vec3 d, out FarHit h, out float from) {
    float over = min(d.y > 0.0 ? max(fp.bend.y - o.y, 0.0) / d.y : 1e9, farMost);       // from here on it is above all land (its bend only takes it higher)
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), id = 16.0 / abs(dh);
    vec2 at = (fp.jitter.zw + o.xz) / 16.0;
    ivec2 step_ = ivec2(sign(dh)), c = ivec2(floor(at));
    vec2 f = at - vec2(c), next = mix(1.0 - f, f, lessThan(dh, vec2(0.0))) * id;
    float t = 0.0;
    from = 0.0;
    if (fp.near.w == 2) { farCave = fp.origin[0].z > 0; return farWalk(o, d, 0.0, fp.bend.w, h); }
    ivec2 left = int(fp.lens.y) - c * step_;
    if (min(left.x, left.y) >= 0) {      // so many chunks to every side of the camera are all in the scene: begin where the ray leaves them
        vec2 out_ = next + vec2(left) * id;
        t = min(out_.x, out_.y);
        ivec2 n = ivec2(max(floor((t - next) / id) + 1.0, 0.0));
        if (out_.x < out_.y) n.x = left.x + 1; else n.y = left.y + 1;
        next += vec2(n) * id;
        c += n * step_;
    }
    bool open = false;
    for (int i = 0; i < 160 && t < over; i++) {
        bool outside = max(abs(c.x), abs(c.y)) > fp.near.z, shown = !outside && farChunkShown(fp.near.xy + c);
        if (!open && !shown) { open = true; from = t; }
        if (outside) return farGo(o, d, from, min(over, fp.bend.w), h);
        if (open && shown) {
            if (farFrom < t && farWalk(o, d, max(from, farFrom), t, h)) return true;      // a gap between loaded chunks
            open = false;
        }
        t = min(next.x, next.y);
        if (next.x < next.y) { next.x += id.x; c.x += step_.x; } else { next.y += id.y; c.y += step_.y; }
    }
    return open && over < 1e9 && farGo(o, d, from, over, h);
}
