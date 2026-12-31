// The sea with its waves (docs/plans/V2/water.md, "Waves"; WavePass.java): four squares around the eye, 0.25, 1, 4 and 16 blocks a point, 512 points wide (WaterQuality).
// The including shader enables GL_EXT_buffer_reference; one that looks at the sea goes on with seamap.glsl.
const int SEA_SQUARES = 4, SEA_PLACES = 6, SEA_NEAR = 64, SEA_FAR = 128, SMALL_POINTS = 256, SMALL_WAVES = 64, SHELTER = 128, COLUMNS = 128, CHOP_POINTS = 512;
layout(buffer_reference, std430) readonly buffer WaveParams {
    vec4 sea;                 // x the flat level above the eye (below 0: under it), y how far the highest crest can rise over it, z row of water, w a slope waves hardly pass
    vec4 square[4];           // xy the eye minus the corner in blocks, z blocks a point, w 1 / width in blocks
    vec4 strongAt;            // xy the eye in the places strengths are known on, z places a block, w how many points a square is wide
    vec4 limitAt[2];          // near and far: xy the eye in the points limits are known on, z points a block; w of the first: the most looks of a ray, of the second: seconds, for running water
    vec4 foamAt;              // the eye in tiles of foam_lace.comp, less the way foam has drifted: xy tiles of 16 blocks, zw of 43, turned
    vec4 foamBy;              // xy how far foam has drifted in blocks, 0 to 64, z seconds since the last frame, w 1: nothing of the last frame counts
    vec4 sprayAt;             // xy the eye in tiles of 8 blocks that go with the wind, zw the way it blows
    ivec4 foamMoved[4];       // xy of each square: this frame's point i was i + xy
    vec4 smallAt[3];          // of each tile of small waves: xy the eye in tiles, 0 to 256, z 1 / its width in blocks, w its share of the slopes' variance
    vec4 wind;                // at the eye: xy blocks a second, z how unsteady, for worlds nobody knows the weather of; w the share of slopes shorter than all tiles
    vec4 chop;                // short waves with height: x the most one stands over or under the long ones, blocks, y how: 0 not, 1 only as it looks, 2 for real (WaterQuality.Relief), zw the eye within half a block, for wave_chop.comp
    vec4 gust[3];             // the eye in the cells of gusts, which drift with the wind: xy within its cell, zw which one
    vec4 shelterAt;           // xy the eye in the cells of shelter, z cells a block, w the eye's world height
    vec4 small_[192];          // wave_small.comp
    vec4 train[64];           // kx, kz, phase now at the eye, blocks from crest to crest
    vec4 hulls, hull[24];     // hulls.glsl
    vec4 hullSpeed[2];        // blocks a second, of each
    float strong[64 * SEA_PLACES * SEA_PLACES];
    float limits[SEA_NEAR * SEA_NEAR + SEA_FAR * SEA_FAR];
    vec2 steep[SEA_PLACES * SEA_PLACES];     // of the trains at each place: variance of their slopes, their height, where nothing limits them
    uint shelter[SHELTER * SHELTER];         // of open water close by (Shelter.java): how much of the wind gets there, 8 bits, how far it came over water, 8, its level, 16 (0: no open water, 65535: not known)
    // Ripples.java
    vec4 rippleAt;            // xy the eye minus the corner of the square of ripples in blocks, z blocks a point (0: there are none), w 1 / its width in blocks
    vec4 rippleBy;            // x seconds a step, y how hard it rains, z how many bodies, w which frame
    ivec4 rippleMoved;        // xy this frame's point i was i + xy; z 1: nothing of the last frame counts; w points a side
    ivec4 rippleRest;
    vec4 bodies[192];         // of each: xy now, zw before, from the corner; half its length and width, the water's level + 1024, how hard it pushes; its way, how deep it stands now and stood before
    uint columns[COLUMNS * COLUMNS];         // from the corner: 20 bits (level + 1024) * 64, 0: no open water; bit 20: under open sky
};
