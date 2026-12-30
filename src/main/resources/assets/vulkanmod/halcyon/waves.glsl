// The sea with its waves (docs/plans/V2/water.md, "Waves"; WavePass.java): four squares around the eye, 0.25, 1, 4 and 16 blocks a point, 512 points wide (WaterQuality).
// The including shader enables GL_EXT_buffer_reference; one that looks at the sea goes on with seamap.glsl.
const int SEA_SQUARES = 4, SEA_PLACES = 6, SEA_NEAR = 64, SEA_FAR = 128, SMALL_POINTS = 256, SMALL_WAVES = 24;
layout(buffer_reference, std430) readonly buffer WaveParams {
    vec4 sea;                 // x the flat level above the eye (below 0: under it), y how far the highest crest can rise over it, z row of water, w a slope waves hardly pass
    vec4 square[4];           // xy the eye minus the corner in blocks, z blocks a point, w 1 / width in blocks
    vec4 strongAt;            // xy the eye in the places strengths are known on, z places a block, w how many points a square is wide
    vec4 limitAt[2];          // near and far: xy the eye in the points limits are known on, z points a block; w of the first: the most looks of a ray
    vec4 smallAt[3];          // of each tile of small waves: xy the eye in it, 0 to 1, z 1 / its width in blocks, w how steep its waves are at sea now
    vec4 smallAgain[3];       // xy the eye in the second look at each, turned and larger
    vec4 smallRest;           // x variance of the slopes shorter still, y that of the long trains; zw the way of the wind
    vec4 gust;                // the eye in the patches of wind: xy in wide ones, zw in streaks along the wind (across, along)
    vec4 small_[72];          // wave_small.comp
    vec4 train[64];           // kx, kz, phase now at the eye, blocks from crest to crest
    float strong[64 * SEA_PLACES * SEA_PLACES];
    float limits[SEA_NEAR * SEA_NEAR + SEA_FAR * SEA_FAR];
};
