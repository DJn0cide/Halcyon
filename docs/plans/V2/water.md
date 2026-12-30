# Water (version 2, part 2)
Design and plans: Geoforge's `docs/superpowers/specs/2026-12-30-water-design.md`, `plans/2026-12-30-water-*`. Refraction, reflection and the walk through water: `../M4/water.md`. Steps, each played by the user:
1 body (this file), 2 waves to see, 3 waves to feel, 4 foam and spray, 5 ripples, 6 light through waves.

## Step 1: water as a body
What is in the water, 0 to 1 each: **earth** (brown, cloudy), small **plants** (green), **peat** (clear, tea brown). From Geoforge (`WaterBody`, values 26 to 28 of `WeatherSource`), smooth over the land; in worlds
nobody knows from the biome's name (`WaterHere.of`). A bench scene's `weather:` may say `dirt`, `algae`, `peat`; if it does not, the world's own hold.

| Part | Job |
|---|---|
| `water.glsl` | the only place with numbers: contents to rates a block. `see`: lost to the eye; `lit`: lost by light on its way down (less, most scattered light still goes forward); `glow`: scattered. `waterGlow`: what water sends to the eye, a closed formula |
| `HazeAir`, `WeatherGrid` | contents as the seventh group of the weather's map (`weatherAt(p, 6)`): 256 blocks a point close by |
| `WaterHere` | contents at the eye and how deep it is, `waterHere` in `farparams.glsl` |
| `shade.comp` | takes away: view rays by `see`, sun and lamps by `lit`; `waterDepth`: blocks of water straight above the point that is lit, once, for sun (`waterSun`) and sky (`waterSky`), also in the radiance cache; blocks of water behind a surface, 8 bits in the denoiser's signal |
| `water_glow.comp`, `WaterPass` | gives back: sun and sky scattered in the water, no noise, right after the denoiser. Shadows and caves from the fog's near grid (`reaches`), whose rays now run under water, too |
| `farlight.glsl` | the same for far land's water and for the bed beyond the loaded chunks |
| `farWaterWay` | a ray in water at the edge of the loaded chunks counts water only as far as the first far column has some |

## Step 2: waves to see
Who knows the sea says how it moves: `api/WaterSource` (entry point `halcyon:water`; Geoforge's `Waves`, `Sea`), in other worlds `OwnWaves`, seeded by the client. The scene's structures keep the sea flat: no chunk is built anew for a wave.

| Part | Job |
|---|---|
| `SeaState` | strength of the 64 trains on places 2,048 blocks apart, eased over 4 s; how high waves may get, near by the depth of the loaded chunks and what stands in the water (`widen`, `calm`: flat a cell of 8 blocks around it, then up to 0.625 blocks higher a block), far by the world |
| `WavePass` | the pass, its buffer (`waves.glsl`) and images; `sea` in `farparams.glsl` tells every shader where the flat level and the highest crest are |
| `wave_map.comp` | four maps around the eye, 0.25 to 16 blocks a point: height, slopes, how much the surface folds over (for foam) |
| `SmallWaves`, `wave_small.comp` | 0.15 to 12 blocks, only normals, in three tiles 4, 16 and 64 blocks wide of 64 waves each, the shorter and the longer half of the waves apart |
| `smallwaves.glsl` | those at a place, for `sea.comp` and for all of far land's water (`far.comp`): as steep as the wind there makes them (group 7 of the weather's map, Cox and Munk 1954), nothing without wind, times what `Shelter` lets through; each tile only once the wind and the way over water can raise it. Gusts are noise in three sizes that drifts with the wind, as strong as it is unsteady |
| `Shelter` | open water of the loaded chunks in cells of 4 blocks: nothing under a roof, less behind walls and hills upwind (felt to 8 times their height), how far the wind came over water |
| `sea.comp` | after the first rays: walks the ray to the waves, moves what met the flat sea onto them, writes its normal and how rough the rest is. Highest two bits of `IDS`: 1 a wave, 2 flat water with small waves (lakes, rivers, seen from below). For far land its own image, `seaHit` |
| `water.glsl` | `waterMirrorRough`, `waterMirrored`, `waterGlitter`: mirror and sun of a surface rougher than a pixel shows |

Setting, page Water: **Waves** Flat (only shading), Low, **High**, Ultra (`WaterQuality`). Dev: `-Dhalcyon.waveTime=<s>` (stands still), `-Dhalcyon.noWaves=true`, `-Dhalcyon.waveLog=true`; overlay line "Waves".

## Gotchas
- **Waves' troughs lie under far land's flat sea**: its test for sun took them for buried, dark slabs near the horizon. `farSea` asks from the flat level up.
- **Dull grey patches instead of glitter:** too much of the slopes' variance was left to the part "finer than a pixel" (a quarter); the sun is spread over it. Close by nearly all of it must be in the normals (`SmallWaves.REST`).
- **Pale, hard-edged cut-outs:** facets that face away from the eye were all set to one grazing angle. They lean toward it smoothly now (`least` in `sea.comp`).
- **A ray over the crests may miss** (out of steps, or beyond 4,000 blocks): a pale dash of smooth sea. It takes the flat level with the waves' shading then. And a sea without height is met at step 0: only from below is that a miss. Where a stormy sea ends, rays pass over the flat level and run out of steps: some were called hits far above a crest, sky showed in the rows below. How low the ray gets against the waves there decides for all of them now.
- **A dark band where the loaded chunks end:** the fog grid's rays leave them under the sea's level and seem to end in a cave. `water_glow.comp` lets go of the grid toward the edge.
- **Rows and patches that repeat** (user, 2026-12-30): a tile read twice still shows its size from above. The plane is cut into triangles now, every corner takes the tile from somewhere else and turned a little (`smallTile`), blended so that the slopes keep their variance (/ the length of the weights, not their sum). Two more causes: waves shorter than two pixels weave patterns, so each half of a tile fades by its own shortest wave; and 24 waves, of which the wind leaves a handful, are the same mesh everywhere, whatever their place: 64 waves, turned per corner. The long trains were blamed first; a run with Waves on Flat showed the mesh clearest. Take away what you suspect before you change it.
- **The water breathed, everywhere alike** (user, 2026-12-30): gusts were read from the moving ripple tile, so they pulsed where they stood, as strong in still air as in a gale. A gust has to drift, and its strength has to come from `turbulence`.
- **A whole pool went wavy when the eye stood under a hole in its roof** (user, 2026-12-30): how open the sky is *at the eye* (`fp.lens.z`) stood for shelter. Whatever belongs to a place must be asked for at that place, never at the eye.
- **Bright water with a staircase edge under clouds** (user, 2026-12-30): where `water_glow.comp` lets go of the grid it took the sun for free of clouds. It takes `cloudShade` there, as far land does.
- The dark patch under a build at sea is its mirror image, the brighter strip above it the side under water: both right.
- A mirror ray under the horizon hits the flat far sea: dark slits along crests. `waterMirrored` never goes lower than level.
- **The bed was as bright as in shallow water** (user, 2026-12-30, hundreds of blocks down). A slanted ray to the sun or the sky leaves the loaded chunks through the side when the sea is deep and meets no surface: no water,
  it seemed. And the radiance cache's rays skip faces seen from behind (`gBounceRay`), so they never met one at all. Now one ray goes straight up. A cost test had shown "no cost" for that part: it did nothing. No cost is a reason to look.
- **A bright ring around the eye, and a trail when moving back** (user, 2026-12-30). A ray in water gives up where next to nothing is left (`lightReach`, `DIM`), but the denoiser knows of a surface there, and its colour was left at 1:
  it wore the light of the pixels beside it. What is not reached now has no colour, and what is seen fades out before that distance (`waterFade`).
- **The first dive stood still for 3.6 s** (user, 2026-12-30): with the eye in water `shade.comp` is another build, made on the render thread when first needed. `ShaderAhead` now builds what may be needed later (the other side of a water's surface, near air, rain, lightning, clouds) on a thread of its own; what is needed at once the render thread builds itself, it never waits for its turn behind the large ones (that cost 9.9 s on entering a world). Ten seconds after the first frame the log says `the game stood still N ms for a shader: ...` when one was still built late. New lazily built passes: use `ShaderAhead.Stage`.
- Without far land (Farfield) there is no `farparams`: `WATER_PLAIN`, one kind of water, no glow.
- **Loaded water stands a ninth of a block lower than far land's.** At the edge a ray over it hits the far column's side, and so did the mirror's ray: a bright line one pixel high. `farLight` takes such a side for the top, `farBeyond` lifts the mirror's ray.
- The edge also showed because far land used a shorter formula for how much water mirrors (`waterMirror` is the full one, for both) and counted light thrown back by the ground.
- Rays slip through between the water faces of two sections now and then: bright dots of bed on dark water. The faces overlap by 1/1024 block at the sections' edges (`FluidRenderer`).
- When you look for the cause of a wrong pixel in water: colour the suspects (far land's side, top, `len`) and look. Two guesses were wrong before that.

## Not done
Lamps do not light the water around them, shadows in it are coarse, the game's own floating specks look dark (step 6). Water seen in a mirror or through a second water surface sends no light. Without the denoiser (reference view) no glow.
A world of the game's own (contents by biome) and the night were not looked at.

Numbers and pictures: `debug/water-body/profile.md`.
