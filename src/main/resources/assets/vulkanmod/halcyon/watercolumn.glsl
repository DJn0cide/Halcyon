// The water over a place (WaterColumn.java, kept by GroundMap; docs/plans/V2/water.md, "How deep"): all of it, through rooms and other air on the way up, not only up to the next air.
// Before it: uint waterWord(vec3 p), the number of the column of blocks p lies in; COLUMN_Y, what is added to p.y to make it the world's.
const float NO_WATER = -1e9;
// x the surface of the highest water in p's column, y where it ends below, z where the next begins; as p.y is measured. NO_WATER: none, or nobody has looked.
vec3 waterColumn(vec3 p) {
    uint w = waterWord(p);
    if (w == 0u || w == 0xFFFFFFFFu) return vec3(NO_WATER);
    float top = float(w & 0x7FFFu) / 8.0 - 1024.0, bottom = ceil(top) - float(w >> 15u & 1023u);
    uint gap = w >> 25u;
    return vec3(top, bottom, gap == 127u ? -1e8 : bottom - float(gap)) - COLUMN_Y;
}
// Blocks of water straight over p, -1: none. Under a room deep down light comes from beside it: it counts as water; under a bridge with water on it there is only that much.
float waterOver(vec3 p, vec3 c) {
    if (p.y >= c.x) return -1.0;
    if (p.y >= c.y) return c.x - p.y;
    if (p.y >= c.z) return c.x - c.y;
    return c.x - p.y - (c.y - c.z > c.x - c.y ? c.y - c.z : 0.0);
}
float waterOver(vec3 p) { return waterOver(p, waterColumn(p)); }
// Does water stand at the height top where a way from o gets to it? At the edge of the loaded chunks nobody may have looked yet: then a bit nearer, tries times. unknown: what it is if nobody knows.
bool waterMet(vec3 o, vec2 way, float top, int tries, bool unknown) {
    for (int i = 0; i < tries; i++) {
        vec3 e = vec3(o.xz + way, top).xzy;
        if (waterWord(e) != 0xFFFFFFFFu) return waterColumn(e).x > top - 1.5;
        way *= 0.7;
    }
    return unknown;
}
// The surface over a place just behind p, where a ray came into water through a face with the normal n: p itself on open water, whose waves lie lower and higher than the blocks.
float waterTop(vec3 p, vec3 n) {
    vec3 q = p - n * 0.3, c = waterColumn(q);
    float over = waterOver(q, c);
    if (over < 0.0) return n.y > 0.5 ? p.y : p.y + 0.5;
    return n.y > 0.5 && q.y >= c.y ? p.y : q.y + over;
}
