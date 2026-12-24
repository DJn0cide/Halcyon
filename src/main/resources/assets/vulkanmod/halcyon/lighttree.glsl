// The glowing blocks of the loaded world in a tree (LightTree.java): root (address, length), reach; origin of the scene wrapped like the tree, power of a
// level 1 block; 1,024 colours and their red + green + blue; then the lists: entries of 4 words, or a section's place and up to 7 glowing blocks.
// held: glowing items in hands (HeldLights.java), two each: place in the scene and light level, colour.
// Included by shade.comp and lightcells.comp; LIGHT_BINDING says where it is bound.
layout(set = 0, binding = LIGHT_BINDING, std430) readonly buffer Lights { uvec2 root; float reach; uint heldCount; vec4 origin; uint colour[1024]; float glow[1024]; vec4 held[16]; uvec4 d[]; } lights;

// A list as one word: place (22 bits), LIGHT_LEAF, entries left (4 bits), blocks of a leaf already seen (3 bits)
const uint LIGHT_PLACE = (1u << 22u) - 1u, LIGHT_LEAF = 1u << 22u, LIGHT_ONE = 1u << 23u, LIGHT_COUNT = 15u << 23u, LIGHT_SEEN = 1u << 27u, LIGHT_LIST = (1u << 27u) - 1u;
// A list of no entries, marked as a leaf, is one glowing block: its place is the colour. Only lightcells.comp makes them.
vec3 wrapped(vec3 v) { return v - 4096.0 * round(v / 4096.0); }

// An entry: the box its light comes from (centre and half size, whole blocks' centres), highest light level, power
struct LightEntry { vec3 centre; vec3 h; float level; float power; uint list; };
LightEntry lightEntry(uvec4 c) {
    LightEntry e;
    e.h = vec3((c.y >> 4u) & 2047u, (c.y >> 15u) & 2047u, c.y >> 26u | (c.z >> 27u) << 6u) * 0.5;
    e.centre = vec3(c.x & 4095u, (c.x >> 12u) & 4095u, c.x >> 24u | (c.y & 15u) << 8u) + 0.5 + e.h;
    e.level = float(c.w & 15u);
    e.power = uintBitsToFloat(c.w);
    e.list = c.z & LIGHT_LIST;
    return e;
}
// Glowing block k (from 0) of a leaf: its word (place in the section, level, colour) and its lowest corner
uint lightBlock(uint at, uint k, out uvec3 corner) {
    uvec4 c = lights.d[at];
    k++;
    uint b = k < 4u ? c[k] : lights.d[at + 1u][k - 4u];
    corner = uvec3(c.x & 255u, (c.x >> 8u) & 255u, (c.x >> 16u) & 255u) * 16u + uvec3(b & 15u, (b >> 4u) & 15u, (b >> 8u) & 15u);
    return b;
}
float blockPower(uint b) { float level = float((b >> 12u) & 15u); return lights.origin.w * level * level * lights.glow[b >> 16u]; }

// Three nested grids of cells around the camera, each cell with a short list of what lights it: near lamps one by one, far ones in groups (lightcells.comp)
// A cell's word: place of its list (20 bits), how many of its first entries can reach it within LIGHT_NEAR (6 bits), entries in all (6 bits)
const float LIGHT_NEAR = 1.14;   // blocks per light level: 16 for a torch: nearer lamps come first in a list, a pixel compares all of them and a few of the others
const uint CELLS = 32u, CELL_LEVELS = 3u, CELL_NONE = 0xFFFFFFFFu;
