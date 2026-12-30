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

uint farShade = 0u;   // how much of the sky is hidden from the run that was hit, 0 to 14
const uint FAR_FACES = 196608u;
#ifdef FAR_ATLAS
const float FAR_BIAS = -1.0;     // rtcommon.glsl's LOD_BIAS
#endif
#if defined(FAR_CROSS) || defined(FAR_DRAWN)
vec2 farPlantUv, farPlantN;   // the plant that was hit: the place in its picture, which way it faces
vec2 farFaces(uint way, vec3 d) { vec2 n = way == 0u ? vec2(0.7071, -0.7071) : vec2(0.7071); return dot(n, d.xz) > 0.0 ? -n : n; }
#endif
#ifdef FAR_CROSS       // plants stand on the ground: two crossed pictures in a block (FarLayout.PLANT). Without it a ray goes through them and their block is tinted instead
uint farSkip = ~0u;       // the column whose plant the ray went through
float farPlantT = -1.0;   // it met one there
uint farPlantWay;         // in which of the two pictures
// Is the plant's picture there no hole? at: across it, down from its top, the ray's way.
bool farPlant(uint colour, vec3 at) {
    if (at.z >= floor(fp.lens.w) || at.x < 0.0 || at.x > 1.0) return false;
    uint f = FAR_FACES + 8u * colour + 1u, size = fp.colours.v[f + 1u], place = fp.colours.v[f];
    if (size == 0u) return false;
    vec2 texels = vec2(size & 0xFFFFu, size >> 16), uv = fract(at.xy);
    float lod = max(max(log2(at.z * fp.lens.x * texels.x) + FAR_BIAS, 0.0), fract(fp.lens.w) * 4.0);
    if (textureLod(FAR_ATLAS, (vec2(place & 0xFFFFu, place >> 16) + clamp(uv * texels, vec2(0.01), texels - 0.01)) / vec2(textureSize(FAR_ATLAS, 0)), lod).a <= 0.1) return false;
    farPlantUv = uv;
    return true;
}
// The walk stopped at a block with a plant (side 6, deep: the height of its top): does the ray meet it, or go through? Not in the walk itself: what it needs would be kept
// for every step (119 registers instead of 92, 0.5 ms).
bool farCross(vec3 o, vec3 d, inout FarHit h) {
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), p = o.xz + d.xz * h.t + fp.jitter.zw, cell = floor(p + sign(dh) * 1e-3);
    p -= cell;
    vec2 out_ = (step(0.0, dh) - p) / dh;
    float q1 = min(out_.x, out_.y), k = fp.bend.x * dot(d.xz, d.xz), bottom = float(farUnder & 4095u) + fp.bend.z;
    p += (fract(vec2(ivec2(cell) + fp.near.xy * 16 & 4095) * mat2(0.7549, 0.5698, 0.4301, 0.8192)) - 0.5) * 0.3;     // each a little beside the middle, as in the game, or a meadow shows a grid
    vec2 s = vec2((p.y - p.x) / (dh.x - dh.y), (1.0 - p.x - p.y) / (dh.x + dh.y));   // the two diagonals
    int near = s.x > s.y ? 1 : 0;
    for (int i = 0; i < 2; i++) {
        int one = i ^ near;
        float q = s[one], t = h.t + q, y = o.y + t * (d.y + k * t);
        if (!(q >= 0.0 && q <= q1) || y < bottom || y >= h.deep || !farPlant(h.colour, vec3(p.x + dh.x * q, h.deep - y, t))) continue;
        farPlantT = h.t = t;
        farPlantWay = uint(one);
        h.side = 0u;
        h.deep = 0.0;
        return true;
    }
    return false;
}
#endif

// Where a ray that is at height y0 when it comes into the column and y1 when it leaves meets it.
bool farColumn(bool plants, uint tile, uint code, float y0, float y1, uint entered, out float y, out uint side, out uint colour) {
    uint w = fp.columns.v[tile * 4096u + code], n = w >> 20;
    uint r = fp.runBase.v[2u * tile] + (w & 0xFFFFFu);
    bool found = false;
    uint a = fp.runs.v[r];
    for (uint i = 0u; i < n; i++) {
        uint b = i + 1u < n ? fp.runs.v[r + i + 1u] : 0u;
        float top = float(a & 4095u) + fp.bend.z, bottom = float(b & 4095u) + fp.bend.z;
        uint col = a >> 12 & 0xFFFFu, hidden = a >> 28;
        a = b;
        if (hidden == 15u) {
#ifdef FAR_CROSS
            if (plants && y0 >= bottom && y1 < top && tile * 4096u + code != farSkip) { y = top; side = 6u; colour = col; farUnder = b; farShade = min(b >> 28, 14u); return true; }
#endif
            continue;
        }
        if (farInWater && (fp.colours.v[col] >> 24 & 1u) != 0u) col = 0u;
        if (top <= y0) {
            if (y1 >= y0) break;
            if (col == 0u) continue;
            if (top > y1) { y = top; side = 0u; colour = col; farUnder = b; farShade = hidden; return true; }
            break;
        }
        if (col == 0u) continue;
        if (bottom <= y0) { y = y0; side = entered; colour = col; farUnder = b; farShade = hidden; return true; }
        if (bottom < y1) { y = bottom; side = 1u; colour = col; farShade = hidden; found = true; }
    }
    return found;
}

// Blocks of water before a ray that is in it where the loaded chunks end: 0 when the column it comes into has none at its height. v, d as o, d below.
float farWaterWay(vec3 v, vec3 d) {
    vec2 p = v.xz + d.xz / max(length(d.xz), 1e-4) * 0.75;
    int S = fp.dims.w * 64;
    for (int L = 0; L < fp.dims.z; L++) {
        ivec2 c = ivec2(floor((p + fp.level[L].xy) * fp.level[L].w));
        if (((c.x | c.y) & ~(S - 1)) != 0) continue;
        uint tile = fp.tables.v[(L * fp.dims.w + (c.y >> 6)) * fp.dims.w + (c.x >> 6)];
        if (tile == 0u) continue;
        uint w = fp.columns.v[tile * 4096u + farMorton(uvec2(c & 63))], n = w >> 20, r = fp.runBase.v[2u * tile] + (w & 0xFFFFFu);
        for (uint i = 0u; i < n; i++) {
            uint a = fp.runs.v[r + i];
            if ((fp.colours.v[a >> 12u & 0xFFFFu] >> 24 & 1u) == 0u || a >> 28 == 15u) continue;
            float top = float(a & 4095u) + fp.bend.z, bottom = i + 1u < n ? float(fp.runs.v[r + i + 1u] & 4095u) + fp.bend.z : -1e9;
            if (v.y > top || v.y < bottom) continue;
            return d.y > 1e-3 ? (top - v.y) / d.y : 1e4;
        }
        return 0.0;
    }
    return 1e4;       // no land known there: as before, the sea goes on
}

// o: from the eye in x and z, world height in y. Looks between t and tmax. plants: stop at those, too (farCross); near_: it goes on where it stopped.
bool farWalkOf(bool plants, bool near_, vec3 o, vec3 d, float t, float tmax, out FarHit h) {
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
    int L = 0, m = near_ ? 0 : 4, levels = farCave ? fp.origin[0].z : fp.dims.z, wide = fp.dims.w, S = wide * 64;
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
            top = (top & 4095u) + (plants && t < fp.lens.w ? top >> 12 : 0u);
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
            if (farColumn(plants && t < fp.lens.w, tile, code, y0, y1, entered, y, h.side, h.colour)) {
                h.t = y == y0 || y0 == y1 ? t : t + (te - t) * (y - y0) / (y1 - y0);
                h.deep = H - y;
#ifdef FAR_CROSS
                if (h.side == 6u) { h.t = t; h.deep = y; }
#endif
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

bool farWalk(vec3 o, vec3 d, float t, float tmax, out FarHit h) { return farWalkOf(false, false, o, d, t, tmax, h); }
#ifdef FAR_CROSS
const bool FAR_LOOKS = true;
#else
const bool FAR_LOOKS = false;
#endif

bool farChunkShown(ivec2 c) {
    uint i = uint(c.y & 127) << 7 | uint(c.x & 127);
    return (fp.tables.v[fp.dims.z * fp.dims.w * fp.dims.w * 9 / 4 + (i >> 5)] >> (i & 31u) & 1u) != 0u;
}

// A ray through far land: only where no chunk stands in the scene (NearMask.java). o as in farWalk; from: where the stretch began in which it hit.
// Where it leaves the loaded chunks underground it goes on through the caves. One that is no cave there (a narrow tunnel, a cave's mouth) meets rock at once
// and goes the common way. Nothing met: it is dark as far as anybody sees.
// The walk is called in one place only: four of them, one after the other in the code, cost every pixel the registers for it (shade.comp's water and glass: 230 instead of 183).
bool farSee(vec3 o, vec3 d, out FarHit h, out float from) {
    float over = min(d.y > 0.0 ? max(fp.bend.y - o.y, 0.0) / d.y : 1e9, farMost);       // from here on it is above all land (its bend only takes it higher)
    vec2 dh = mix(d.xz, vec2(1e-7), lessThan(abs(d.xz), vec2(1e-7))), id = 16.0 / abs(dh);
    vec2 at = (fp.jitter.zw + o.xz) / 16.0;
    ivec2 step_ = ivec2(sign(dh)), c = ivec2(floor(at));
    vec2 f = at - vec2(c), next = mix(1.0 - f, f, lessThan(dh, vec2(0.0))) * id;
    float t = 0.0;
    from = 0.0;
    bool all_ = fp.near.w == 2, open = false;
    ivec2 left = int(fp.lens.y) - c * step_;
    if (min(left.x, left.y) >= 0) {      // so many chunks to every side of the camera are all in the scene: begin where the ray leaves them
        vec2 out_ = next + vec2(left) * id;
        t = min(out_.x, out_.y);
        ivec2 n = ivec2(max(floor((t - next) / id) + 1.0, 0.0));
        if (out_.x < out_.y) n.x = left.x + 1; else n.y = left.y + 1;
        next += vec2(n) * id;
        c += n * step_;
    }
    int i = 0;
    for (int stretch = 0; stretch < 80; stretch++) {
        float to = -1.0;               // where the next stretch without chunks ends
        bool last = all_;
        if (all_) to = fp.bend.w;
        else {
            for (; i < 160 && t < over && to < 0.0; i++) {
                bool outside = max(abs(c.x), abs(c.y)) > fp.near.z, shown = !outside && farChunkShown(fp.near.xy + c);
                if (!open && !shown) { open = true; from = t; }
                if (outside) { to = min(over, fp.bend.w); last = true; break; }
                if (open && shown) { to = t; open = false; }           // a gap between loaded chunks
                t = min(next.x, next.y);
                if (next.x < next.y) { next.x += id.x; c.x += step_.x; } else { next.y += id.y; c.y += step_.y; }
            }
            if (to < 0.0) {
                if (!open || over >= 1e9) return false;
                to = over;
                last = true;
            }
        }
        bool caves = last && fp.origin[0].z > 0 && (all_ || from > 0.0);
        farCave = caves;
        float begin = caves || all_ ? from : max(from, farFrom);
        for (int n = 0;; n++) {
            bool met = begin < to && farWalkOf(FAR_LOOKS && n < 64, !farCave && n > (caves ? 1 : 0), o, d, begin, to, h);
            if (farCave) {
                if (!met) { if (all_) return false; h.t = min(to, 4000.0); h.side = 0u; h.colour = 0u; h.deep = 0.0; return true; }
                if (all_ || h.t > from + 1e-3) return true;
                farCave = false;
                begin = max(from, farFrom);
                continue;
            }
            if (!met) break;
#ifdef FAR_CROSS
            if (h.side == 6u && !farCross(o, d, h)) { farSkip = farAt; begin = h.t + 2e-3; continue; }       // a hair into the block, or rounding sends it back into the one before, for ever
#endif
            return true;
        }
        if (last) return false;
    }
    return false;
}
