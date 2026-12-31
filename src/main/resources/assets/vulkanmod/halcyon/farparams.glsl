// What the far land's shaders read (written by FarPass.java and FarLand.java). The including shader enables GL_EXT_buffer_reference first.
layout(buffer_reference, std430, buffer_reference_align = 8) readonly buffer FarWords { uint v[]; };
layout(buffer_reference, std430) readonly buffer FarParams {
    mat4 invViewProj, prevViewProj;
    vec4 eye;         // xyz the eye from the camera (view bobbing), w the eye's world height
    vec4 camDelta;    // xyz camera - previous camera, w 1 when a previous frame exists
    vec4 jitter;      // xy as in primary.comp, zw the camera within its chunk
    ivec4 dims;       // width, height, levels, tiles along a square
    vec4 bend;        // x 1 / 2R, y highest block, z floor, w how far the land reaches
    ivec4 near;       // xy the camera's chunk, z chunks around it that can be in the scene, w FarPass.mode
    vec4 sunAt;       // farSun's table: xy the eye minus its corner in blocks, z 1 / its width (0: no land yet), w: the height its heights count from
    vec4 lens;        // x: how wide a pixel is one block away, y: within that many chunks to every side all are in the scene (-1: not even the camera's), z: how much of the haze lies over the loaded chunks (0 deep below ground), w: blocks to where far land's textures end, its fraction times 4 how often their resolution is halved (0: none)
    vec4 level[10];   // xy: eye minus the square's corner in blocks, z: blocks a column, w: 1 / z
    ivec4 origin[10]; // xy: the square's corner in columns of the level, zw: corner of the finer square inside it; of the first: levels of caves (0: above ground), where in tables they begin
    FarWords tables;  // tile numbers [level][tile] (0: an empty one), highest blocks [level][tile], [level][2 x 2 tiles], then the chunks in the scene, last the caves' tile numbers [level][tile]
    FarWords heights; // [tile] 2730 words, two numbers each: highest block of 1, 2, 4 .. 32 columns, each size in Morton order (the land's; above the 12 bits how much higher plants reach); of caves from 2 columns on: the two highest slabs in which all is open (CaveSpace.java)
    FarWords columns; // [tile] 4096 in Morton order: first run (20 bits, from the tile's own) and number of runs
    FarWords runBase; // [tile] where its runs begin, where its light from lamps is (0: none)
    FarWords runs;    // top above the floor (12 bits), colour (16 bits, 0 = air), how much of the sky is hidden (4 bits, 14: all; 15: a plant); from the top down, the last goes on to the floor
    FarWords colours; // [65536] sRGB, what it is in the highest byte; [65536] what plant it is (FarColours.java); the season's grid (FarSeasons.java); [65536] eight words of its sides and pictures (FarColours.faces)
    FarWords lights;  // [light] two words a column in Morton order (FarLamps.java); of caves a grid (CaveSpace.java)
    vec4 hazeSun[2];  // the haze's table of the sun (HazeSun.java), near and wide square: xy eye minus corner, z 1 / width, w the height it counts from
    vec4 weather[6];  // the haze by the weather (HazeAir.java), three squares of 64 x 64 points in each of two images: xy eye minus corner, z 1 / blocks a point
    vec4 weatherOn;   // x how much of the second image, y how much of all this (0: the plain air of the sky)
    vec4 cloudAt[3];  // the maps of clouds (CloudPass.java): xy the eye in them, 0 to 1, z 1 / their width in blocks
    vec4 cloudLife;   // ages of the two lives in seconds, share of the second, 1 when there are clouds
    vec4 cloudBorn[2]; // xy where in the noise each life began
    vec4 cloudLean;   // xy blocks sideways a block up, z the height it counts from
    vec4 cloudDrift;  // xy the eye in the 3D noise, zw in the wide copy of it for the heads of towers
    vec4 cloudSun;    // of the volume of light that is read: xy blocks toward the light a block up, z the height it counts from, w length of the way a block up
    vec4 cloudSpan;   // x lowest cloud, y 1 / height of all clouds, z highest, w how much of the land's light goes by that volume (cloudShade)
    vec4 cloudGrey;   // the sky over the camera: x how much of it is covered, y what comes through, z height of the clouds' foot, w 1 / their thickness
    vec4 veil;        // xy the eye in the cells of the middle layer, zw in the fibres of the high one (veil.glsl)
    vec4 veilWide;    // the eye in the patches both stand in: xy the middle one's, zw the high one's
    vec4 veilOn;      // x how much there is of the middle layer, y of the high one (0: none in reach), z the highest low cloud (0: none), w how wet the wettest cloud in reach is (0: no rain on the march)
    vec4 skyAt;       // the picture of the sky (skypicture.glsl): x the height it is seen from, y 1 when there is one, z 1 when that lies under the clouds, w how many times the plain sky's dust is in the air
    vec4 fogAt;       // the map of fog (FogMap.java): xy the eye in it, 0 to 1, z 1 / its width in blocks (0: no fog in reach), w no fog lies higher than that
    vec4 fogWaves;    // xy the eye in the waves on its top, z 1 when the near grid is drawn (NearAir.java), 2 when it has the clouds in it, w how many held lamps
    vec4 caveFog;     // damp air deep in caves (CaveFog.java): x the height it begins at, y 1 / the way from there down to the lava, z how much it takes a block at the lava (0: none)
    vec4 held[16];    // glowing things in hands (HeldLights.java): place from the eye and light level, colour
    vec4 rainAir;     // rain in the air (rainair.glsl, RainPass.air): x how much mist close by (RainPass.mistOf; 0: none), y the share of it that is snow, zw how far a drop goes sideways a block down
    vec4 rainFall;    // xz the camera less the way the wind has carried the sheets, mod 1024, y how far the swathes have fallen, w 1 when the eye is near the open land, 0 deep below it
    vec4 strike;      // lightning lit now: xyz from the camera, w how bright (0: none)
    vec4 waterHere;   // the water around the eye (WaterHere.java): xyz earth, plants, peat in it (water.glsl), w blocks of it over the eye (0: not in water)
    vec4 sea;         // its waves (WavePass.java): x the flat level above the eye (below 0: under it), y how far the highest crest can rise over it, z the row of water, w above 0 when there are waves: 2 the eye is dry in a trough under the flat level, 3 it is in the water among them (WavePass.eye)
    vec4 shine;       // the pattern of the sun's light under them (watershine.glsl): xy the eye in the world, 0 to 256, z above 0 when there is one, w the waves' clock in seconds, 0 to 4096 (waterFacet)
    vec4 smoke[3];    // of a world of lava (Smoke.java): x height of the lava, y 1 / from there up to the roof, z what it takes a block at the lava (0: none); rgb what it keeps of the light it meets; xy the eye in the map of open lava, 0 to 1, z 1 / its width, w how far the smoke has risen
};
