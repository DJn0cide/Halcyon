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
| `shade.comp` | takes away: view rays by `see`, sun and lamps by `lit`; how much lies over the point that is lit ("How deep") for sun (`waterSun`) and sky (`waterSky`), also in the radiance cache; blocks of water behind a surface, 8 bits in the denoiser's signal |
| `water_glow.comp`, `WaterPass` | gives back: sun and sky scattered in the water, no noise, right after the denoiser. Shadows and caves from the fog's near grid (`reaches`), whose rays now run under water, too |
| `farlight.glsl` | the same for far land's water and for the bed beyond the loaded chunks |
| `farWaterWay` | a ray in water at the edge of the loaded chunks counts water only as far as the first far column has some |

**Dark, blue sea** (user, 2026-12-31, compared with photos: `debug/water-body`, scenes `photo1` to `photo4`): pure water scatters a seventh to a third of what it did, and light that leaves water spreads (`WATER_OUT`). Before, the body's glow was half as bright as the sky and drowned the mirror, which is what draws waves.
**The glow toward the sun** (`waterThrough`): narrow around its direction, in the sides turned to the eye; stronger and wider the more earth and plants there are, faint in clear sea (user, 2026-12-31).

## How deep
**All water up to the sky counts, not only that up to the next air** (user, 2026-12-31: a glass room on the bed of the sea shone, and below another the sun stood in the water).

| Part | Job |
|---|---|
| `WaterColumn` | of each column of blocks the highest water, how thick it is and how far below it the next begins, in 32 bits; skips sections without water and full of it |
| `GroundMap` | keeps them for 1,024 x 1,024 columns behind the ground's heights (4 MB more), measured the moment a chunk arrives (`arrived`) and again when it changes |
| `watercolumn.glsl` | `waterOver`: water over a place; a room deep down counts as water for what lies under it (light comes from beside it), air under a bridge with water on it does not. `waterTop`: the surface over a place where a ray came in |
| `shade.comp` | `waterOn(o, d)`: the same for light along `d`, if the way up meets the surface where there is water: not at the mouth of a cave on the beach. Used by every bounce that finds the sky, the cache, the near grid, haze in rooms (`airOn`), sky seen (`skyLeft`), sun rays that end before the surface (`sunBeyond`). No ray needed: the old one is gone |
| `water_glow.comp`, `WaterHere` | the same column for water seen from a room, and for the eye |
| `far.comp`, `roomLeft` | sky, clouds, haze and far land seen from a dry eye under water (`WaterHere.room`): dimmed the same way, for rays that find no face of the water |
| a pool in the air | dims only what is seen or lit through it. `room` and `waterOver` are how thick the water is; where a ray meets the surface goes by the surface's own height. Level rays and ones going down ask for water where they leave the loaded chunks |
| `waterBefore` | the same for lamps: a ray for the water between, only for places with water over them |
| `onward`, `walkLayers` | a ray goes on 0.0005 before the face it met; in water it may bend at 8 surfaces instead of the player's 1 to 4 |

## Step 2: waves to see
Who knows the sea says how it moves: `api/WaterSource` (entry point `halcyon:water`; Geoforge's `Waves`, `Sea`), in other worlds `OwnWaves`, seeded by the client. The scene's structures keep the sea flat: no chunk is built anew for a wave.

| Part | Job |
|---|---|
| `SeaState` | strength of the 64 trains on places 2,048 blocks apart, eased over 4 s; how high waves may get, near by the depth of the loaded chunks and what stands in the water (`widen`, `calm`: flat a cell of 8 blocks around it, then up to 0.625 blocks higher a block), far by the world |
| `WavePass` | the pass, its buffer (`waves.glsl`) and images; `sea` in `farparams.glsl` tells every shader where the flat level and the highest crest are |
| `wave_map.comp` | four maps around the eye, 0.25 to 16 blocks a point: height, slopes, how much the surface folds over (for foam) |
| `SmallWaves`, `wave_small.comp` | 0.15 to 12 blocks, only normals, in three tiles 4, 16 and 64 blocks wide of 64 waves each, the shorter and the longer half of the waves apart |
| `smallwaves.glsl` | those at a place, for `sea.comp` and for all of far land's water (`far.comp`): as steep as the wind there makes them (group 7 of the weather's map, Cox and Munk 1954), nothing without wind, times what `Shelter` lets through; each tile only once the wind and the way over water can raise it. Gusts are noise in three sizes that drifts with the wind, as strong as it is unsteady |
| `runningwater.glsl` | the same on slopes and falls, carried along by the water |
| `Shelter` | open water of the loaded chunks in cells of 4 blocks: nothing under a roof, less behind walls and hills upwind (felt to 8 times their height), how far the wind came over water |
| `wave_chop.comp` | height of the short waves for *3D waves: Displacement* |
| `sea.comp` | after the first rays: walks the ray to the waves, moves what met the flat sea onto them, writes its normal and how rough the rest is. Highest two bits of `IDS`: 1 a wave, 2 flat water with small waves (lakes, rivers, seen from below). For far land its own image, `seaHit` |
| `water.glsl` | `waterMirrorRough`, `waterMirrored`, `waterGlitter`, `waterFacet`: mirror and sun of a surface rougher than a pixel shows |

Setting, page Water: **3D waves** Off, Parallax, **Displacement** (`-Dhalcyon.waterRelief`, scene key `waterRelief`). **Waves** Flat (only shading), Low, **High**, Ultra (`WaterQuality`). Dev: `-Dhalcyon.waveTime=<s>` (stands still), `-Dhalcyon.noWaves=true`, `-Dhalcyon.waveLog=true`; overlay line "Waves".

**The eye among the waves** (`WavePass.eye`, before the first rays): the CPU works out how high the surface stands at the eye (`SeaState.heightAt`, the same sum as `wave_map.comp`). Below it the eye is wet, whatever the
game says of its flat sea, and dry in a trough under that level. `sea.w` is then 2 (dry) or 3 (wet), the first rays leave the flat sea out, and `sea.comp` finds the surface for every ray, from inside with `leave`.
**Detail far out**: every wave keeps its true size at any distance (user, 2026-12-30: stretched copies of the longer waves in place of those too fine to see looked like another lake from high up). On the water a pixel is long and narrow: `smallAt` looks along its length in up to 4 places (`LOOKS`), so waves that lie along the view stay sharp four times as far as with one look. What is still too fine goes into the roughness, which with the gusts shows from afar where the wind blows.
**From high up** (user, 2026-12-31: from a few dozen blocks up and from space the water looked alike): clear sea shows its waves more strongly the wider a pixel is (`near` in `waterThrough`; close by it stays calm), straight down by the sides that lean across the sun's way. Where no wave shows any more the wind does: `patchAt` (`gusts.glsl`) makes it uneven over 1,240 and 4,960 blocks and leaves torn, smooth lanes where it is weak (under 5 to 9 blocks a second). Both are part of the wind on the ripples (`smallWind`), so a boat meets the same patch that is seen from space.
**Short waves with height** (user, 2026-12-31, after four photos of the ocean; setting *3D waves*, `WaterQuality.Relief`). *Off*: 0.75 to 12 blocks only shade. *Parallax* (`chopMeets`, sea.comp): the ray looks in up to 8 steps where it meets them, only the look moves; on lakes and shallows, too. *Displacement*: `wave_chop.comp` writes their height around the eye (0.25 and 0.5 blocks a point, with wind, shelter, gusts and depth), `skinGap` adds it to every look of `meet` and `leave`, up to 120 blocks away and only where a pixel is shorter than such a wave. Shading reads the same tiles in all three, so nothing changes at the edge of the height. Not where the depth lets no wave rise (`chopDeep`): there it is Parallax. Nothing floats on them: up to half a block, boats and swimmers know only the long ones; next to the eye they are flattened, for wet and dry follow the long ones (`gEyeGap`).
**Narrow crests**: `wave_small.comp` moves the water's points sideways, too (`POINTED`), so the tiles themselves have sharp crests and wide troughs, at no cost for the shading.
**Shadows on water**: `SUN_PASS` (`shade.comp`) traces the sun's ray for loaded water too, by the middle of the disc: no denoiser follows on water. `water_glow.comp` (`sunHere`) and the sun's glow (`SUN_WATER`) take it. The near grid gives only the sky's share now: its shadows were soft and ended before the loaded chunks did, while far water had sharp ones. Without the radiance cache it runs for water alone (`ONLY_WATER`): solid surfaces then trace their own.
**Light through waves**: `waterThrough` (`water.glsl`; `water_glow.comp` and `farSea`). Water has no dark side (user, 2026-12-30: with one it looked like plastic). With the sun behind the eye the sides turned to it are a little brighter, that is how ripples show from high up, where water hardly mirrors; with the sun ahead the sides turned to the eye are lit from behind and all water brightens toward it. Close by the pattern is weak: light spreads farther in water than small ripples are long, and with all of them in it murky water looked like scratched cloth.
**Ships and piers** (`Shelter.AROUND`): where the same water goes on behind something, 0.7 of the wind comes round it and the waves' way is not begun anew. Shores, hills and roofs shelter as before.
**Running water** (`WaterNormals.java`, `runningwater.glsl`, sea.comp; highest IDS bits 3): slopes and falls. Each corner of a water face has one normal from the four heights around it, all faces share it, so nothing folds; it lies in the vertex colour (the rays do not need water's tint; byte 4 is 0 where a source stands against a block: no waves). primary.comp hands it to sea.comp in SHADE_NORMAL. The waves are the lake's tiles, carried downhill: on slopes in two layers that take turns every 1.5 s, as the way down changes from block to block; down walls all alike at 3 blocks a second, drawn out. Seen head-on a fall mirrors nothing, so its waves show by the light they take in (`wall` in water_glow.comp). Rays that bounce still meet the flat faces. The bench stops the world's clock: place flowing water with `water[level=n]` (scenes `running`, `runningclose`).

**The sun on the water is sharp at any distance** (user, 2026-12-30 close by, 2026-12-31 far off: "keep it pin sharp"). Close by the disc spreads only by how far the normal turns within a pixel (`smallFine`), with a narrow glare around it (`halo`). Ripples finer than a pixel no longer blur it: in their place stand some a pixel long (two before 2026-12-31: blobs of 3 to 5 pixels, the same from every height) (`waterFacet`, `water.glsl`), as steep as those are together, and the sun is mirrored sharp on them. They lie in the world in cells drawn out as a pixel lies on the water, and swing (`fp.shine.w`, the waves' clock). One in 16 is steeper: single glints far around the path, its glow. The path keeps its width and its light; near and far water use the same function. Nothing may smooth it afterwards: it goes into the light that is not denoised (`gSigX`). Tried before: points thrown at random, as many as the mean asks for. From high up they looked like confetti and hid the waves. Ripples shorter than the finest tile (`smallFine`) count for the sun and the moon only, the mirrored sky does not know them.

## Step 3: waves to feel
The waves are Geoforge's, so what rides them is, too (its `docs/files/Sea.md`). Halcyon's part:

| Part | Job |
|---|---|
| `WaterSource.calm` | the source says how high waves may get close by (cells of 8 blocks); picture and physics use one grid. A source without it: `SeaState` looks for itself as before. It is asked only while waves are drawn, so the source knows by it whether this player sees any |
| `SeaState.feel` | takes that grid |
| `Hulls`, `hulls.glsl` | no water inside a boat: the box the game draws unseen into each hull ("water mask", so also boats of other mods), leaning with it, down to the floor and a little over the rim; the first 8 a frame. `primary.comp` lets rays through water there, `sea.comp` through waves |

**A boat in a trough** lies under the flat sea the scene holds. An eye over all crests met that first and the boat was gone: a first ray that has an entity behind the flat sea now goes on to it and leaves a note (`BEHIND_T` below -1),
and `sea.comp` puts the wave before it if there is one. Only the first rays know this: in mirrors and behind water such a boat still stands under the flat sea.

## Step 4: foam and spray
Only where the sea may have waves (`limits` above 0): none on lakes, rivers or at shores (user). It follows **Waves**; Flat has none. Plan: Geoforge's `2026-12-31-water-4-foam.md`.

| Part | Job |
|---|---|
| `wave_map.comp`, `SUM` | besides height and shift: how far the surface folds at a point, in standard deviations of the sea there (`raw.w`) |
| `foam.glsl`, `foamFrom` | from where on it breaks. The share beyond is the same in every sea, so this alone sets how much is white: 1 % at a wind of 10, 7 % at 18, 22 % at 25 (Monahan and O'Muircheartaigh 1980; tried with Geoforge's trains) |
| `wave_map.comp`, `FOAM` | the history, two images by turns, the same four squares. x: foam on the water's own points, so waves carry it to and fro and nothing blurs it; a third is left after 4.5 s; drawn out along the wind. y: spray in the air, carried by the wind, 1.2 s |
| `Foam` | which point of the last frame each one was, whole points only; drift (3 % of the wind); where the pattern lies |
| `foam_lace.comp`, `foamCovers` | the pattern foam takes apart in, made once, two looks 16 and 43 blocks wide. Its values are spread evenly, so foam left = share covered: solid, holes, threads; too fine for a pixel: the share |
| `foamAt` (sea.comp) | foam in a pixel, handed on in `seaHit`. Beyond the squares, and where a pixel holds many crests: the wind's mean |
| `foamLit` (water.glsl) | a dull white layer in sun (the traced shadow of all water) and sky: `water_glow.comp` near, `farSea` far; from below it hides light. Lamps do not light it |
| `Hulls.speeds` | boats leave foam as wide as they are, from 1 to 6 blocks a second; not where the sea is held calm |
| `spray.comp`, `WavePass.spray` | from a wind of 8 at the eye: walks the air up to 4 blocks over the crests, 160 blocks far, at half size; laid over the picture before haze and fog |

`foamUnder` (water.glsl) is the turquoise water full of bubbles under and around foam: `seaHit.w` carries the pixel's share of foam and how much is left of it there, 8 bits each.
Foam is looked at in up to 4 places along a pixel's length, as the small waves are; with one look it lost its pattern 100 blocks off.

**Known:** in a gale small dark shapes with sharp edges lie on the water close by: wave sides that mirror the dark strip of cloud over the horizon. In rain the curtains hide that strip from the eye, but mirrored rays have no curtains.

**Gotcha:** the server puts the client's clock right every second, often a tick back. That is no jump in time: treated as one, it wiped the foam every second and nothing ever got old.

**Foam lies on the ripples** (user, 2026-12-31: it seemed to float): `smallAt` also sums how far they carry the water sideways (`smallRide`), and the pattern is looked up there (`foamRides`). A sixth of the water shows through.

**Shadows lie on the ripples** (user, 2026-12-31): `wave_small.comp` keeps heights in layers 3 to 5, `smallHigh` is the height at a place, doubled in `waterLies` (`water.glsl`), which lets no shadow slip by more than 0.4 block: the high ripples of a bobbing boat tore its shadow into rings. Those (`ringsHigh`) count as they are. The scene's water stays flat, so the start of the
sun's ray moves instead: to where the eye meets the raised skin, then along the sun's ray back to the level. Near `SUN_PASS`, far `farSea`. The height travels in the shading normal's image (`waterpacked.glsl`) and in `seaHit.z`.
A first try started the ray inside the water, along the bent eye ray: it looked like a picture behind frosted glass. Do not go back to it.

## Step 5: ripples and wakes
Drawn only, each client its own; needs far land's tables like the waves. Plan: Geoforge's `2026-12-31-water-5-ripples.md`.

| Part | Job |
|---|---|
| `ripples.comp` | height and speed of the water's skin on a square of points around the eye, two images by turns, up to 4 steps a frame. Waves run 2.2 blocks a second: a boat's wake opens as wide as a real one. No water, or a step over 0.6, throws them back; the outer tenth swallows them |
| `Ripples` | which columns hold open water and how high (new ones at once, the others by turns), and what moves through it: boats, swimmers, mobs, items, by how deep they stand, over the waves as drawn |
| `ripplemap.glsl` | `ripplesAt`: their slope joins the small waves in `sea.comp`, on waves, lakes, rivers and slopes, so foam and shadows go with them, too |
| rain | drops on columns under open sky, as hard as it rains at the eye |

Settings, page Water: **Ripples** Off, Low (256 points), **High** (512), Ultra (1024); **Ripple distance** 16, **32**, 64 blocks. Dev: `-Dhalcyon.ripples`, `-Dhalcyon.rippleDistance`, `-Dhalcyon.rippleTest=true` (a boat and a swimmer that are not there go round the eye).
One level of water a column: a pool over a cave lake has ripples, the lake under it none.

**A dark band along hulls** where a wave stood over the flat level: the ray into the water skipped to that level and came out inside the hull. It is traced now, without the scene's flat sea; only a ray that meets nothing skips, for far land.

**Black water from below** (since step 1, seen where a wave closed over the eye): the surface mirrors the water under it, and `water_glow.comp` lights only the way up to it. `splitWalk` adds the mirrored way's own light.

## Step 6: light in the water
**Light through the waves** (`water_light.comp`, `watershine.glsl`; setting *Light through waves*). A map of 512 x 512 in two layers, 64 and 256 blocks wide around the eye, holds how much
the surface at a place gathers or spreads the sun's light: x by ripples and fine waves, y by the long ones, each less half its variance, so that the mean stays 1. `shineAt(v, deep, lit, l, wide)` =
`0.2 + 0.8 exp(fine + long)`, looked up where the sun's bent ray came in; depth and murk soften it. It multiplies the sun's share only (sun / (sun + sky)), in the *modulation* colour (`waterShine` in
`shade.comp`): the denoiser never sees the pattern, so it cannot smear it. The layers blend at 22 to 31 blocks, all fades at 100 to 126. No rays, nothing in the shade, not for skylight.

**Light shafts** (`water_fog.comp`, `waterfog.glsl`; setting *Underwater light shafts*). Only for an eye in water: 160 x 90 x 48 cells over 64 blocks, one slice after the other, each lit by `waterLight`: the
sun through the near grid's shadows and the map above, the sky, and lamps. `water_glow.comp` reads it; further off its closed formula goes on. Fainter in clear sea than in green or muddy water.
The near grid's rays (`AIR_RAYS`, `NearAir`) bend the sun's way in water and look for lamps always; its history starts again when the eye enters or leaves water.

**Specks** (`water_specks.comp`). A lattice of 32 x 32 x 32 half-block cells that goes with the water, a speck in some, more in rich water; each finds its own few pixels (0.01 to 0.03 ms; a walk through the
lattice for every pixel was 0.3). The game's own dark `UNDERWATER` particles stay away then (`ParticleEngineM`).

**Colours apart** (`seenThrough` in `denoise_filter.comp`, the last pass). Red and blue of what is seen through water are read a little beside green, twice the natural width, 10 pixels at most. What the
surface mirrors stays as it is.

## What is only done when needed (optimised 2026-12-31)
- **Is water in view?** `sea.comp` reports what it saw (`SeenWater`: any water, the sea's waves, water close by); the CPU reads it two or three frames later (`WavePass`). The wave maps, foam, spray, ripple tiles and the light map
  are made only then, else every 30 to 36 frames, so that nothing starts from nothing when the eye turns.
- **The sea walk** ends at once for pixels that look from over all crests at something over them, and where far land hides the sea (`limitOf` 0 there). `seaHit` is written only where the top bits of `IDS` are 1.
- **An eye in water** is shaded in parts like one in air (`UNDER` in `shade.comp`: OPAQUE, CLEAR, SUN_PASS): what stands in the water starts from the first rays' hit. It used to be traced a second time, through all the kelp.
  `ShaderAhead` builds the other side's shaders. `-Dhalcyon.oldUnder=true`: the old way, to compare.
- **Light map**: fixed to the world, wraps every 256 blocks; the wide layer is made in two halves by turns.
- **Ripples** rest after 20 s without anything that moves in the water, and without rain.
- **CPU**: limits, shelter and columns are sent only when their `version` changed. Geoforge's `CalmGrid.area` looks at every eighth row while all is at rest.
- Tried, not kept: only the wave trains that count, packed side by side in `wave_map.comp` (`SUM`): slower in a storm, no faster in a calm.

## Behind glass
Plain and stained glass is no surface for the first rays (`primary.comp`, up to 8 panes): what is behind it is lit, denoised and gets its waves, haze, fog and clouds as without it. The image `PANE` keeps the tint, the first pane's distance and side;
`shade.comp` (`GLASS_PASS`) traces what that pane mirrors, one ray lit by the radiance cache (`paneSees`), and where the view bent at each face of the glass ends (`paneBends`, up to 12 faces, inner reflections included). The picture without glass mostly shows that very place a little aside: then only the offset is kept, and it is taken from there with its waves, haze and lamps; what the picture does not show is lit like a mirrored ray (no clouds or curtains lie over that). Out of a flat pane with nothing within 16 blocks the picture's own distance tells where the view ends, without a trace. Where two kinds of glass touch, two faces lie in one place: the walk keeps whether it is in glass and looks 2 blocks ahead (`paneFollows`) before it mirrors or shows a frame there. Reflections never read the picture. `GlassPass` / `glass_lay.comp` gather the bent view first (`BENT`), then lay it with tint and mirror over the picture after the clouds. The solid texels of a glass block are plain ground.
These builds (`PANES`, `GLASS_PASS`) run only while a loaded section holds glass (`GlassNear`, told by the chunk builders) and once they are built (`ShaderAhead`): 0.2 ms everywhere otherwise.
Ice and slime, glass seen from under water, and the reference view take the old walk (`splitWalk`).

## Haze and fog in mirrors
Nothing comes from the picture. `far_air.comp` with `AROUND` keeps the haze for 64 x 64 directions of the world and 64 distances (`airRound`, a quarter of it a frame); `airOn` in `shade.comp` puts it and the fog (`fogAlong`, four steps of the closed form) on every mirrored ray, over loaded land, far land and sky. The sky's own colour behind the haze has a 65th layer there (`airSkyRound`, as `AIR_SKY` for the eye): `skyOver` takes it before the clouds, in near and far water, ice and glass (user, 2026-12-31: only mirrored land had haze). Light from everywhere (`soft`) takes none. Rain's curtains are not in them.

## Particles
The raster draws them over the finished picture up to the first water or ice (`final_depth.comp`, `size.w`). Beyond it, and in mirrors, the rays see them: a third kind in `EntityCapture`, mask `MASK_PARTICLE`, only for rays that have met a surface. Outlines and writing are still drawn through water.

## Gotchas
- **Squares 8 pixels wide in far spray**: the walk's 16 starts lay 30 blocks apart far off, one alone met a cloud of spray three blocks thick, and a mean over 4 x 4 pixels of one bright one is a square. Steps are 6 blocks at most now (`stride`, spray.comp).
- **A film of water over a boat in a trough** (2026-12-31): `meet` answered with the flat level when something stood before all water. It says none now.
- **Waves need far land's tables:** in a world on another machine there is no far land (Farfield), so no haze, clouds or waves; the source is not asked for calm places then, and bodies stay on the flat sea.
- **A black band where a wave rose over the eye** (user, 2026-12-30): a ray that looks up was taken for one from under water and the crest's normal turned round. Up or down says nothing among waves; only whether the eye is wet does.
- **Water had another colour indoors** (user, 2026-12-30): a block more than 24 over the eye counted as rock overhead (`FarLand.deep`), and the sun and sky were taken from the whole sea. Any light of the sky at the eye rules a cave out now.
- **A line of sky along a near crest, water above it**: rays that skim it ran out of looks. `freeWay` (sea.comp) steps by the wave's own slope and the most a wave can bend (`BEND`): no gap, and the walk costs a seventh less.
- **A blue sliver when looking level out of a wave**: the eye stands over the flat level there, so far land's sea and sky showed in rays that never leave the water. No way out found = water without an end (`water_glow.comp`, `far.comp`).
- **The sun on the water was too weak by exactly pi** (user, 2026-12-30): `sunLight()` is what a white surface sends, already divided by it.
- **Waves' troughs lie under far land's flat sea**: its test for sun took them for buried, dark slabs near the horizon. `farSea` asks from the flat level up.
- **Dull grey patches instead of glitter:** too much of the slopes' variance was left to the part "finer than a pixel" (a quarter); the sun is spread over it. Close by nearly all of it must be in the normals (`SmallWaves.REST`).
- **Pale, hard-edged cut-outs:** facets that face away from the eye were all set to one grazing angle. They lean toward it smoothly now (`least` in `sea.comp`).
- **A ray over the crests may miss** (out of steps, or beyond 4,000 blocks): a pale dash of smooth sea. It takes the flat level with the waves' shading then. And a sea without height is met at step 0: only from below is that a miss. Where a stormy sea ends, rays pass over the flat level and run out of steps: some were called hits far above a crest, sky showed in the rows below. How low the ray gets against the waves there decides for all of them now.
- **A dark band where the loaded chunks end:** the fog grid's rays leave them under the sea's level and seem to end in a cave. `water_glow.comp` lets go of the grid toward the edge.
- **Rows and patches that repeat** (user, 2026-12-30): a tile read twice still shows its size from above. The plane is cut into triangles now, every corner takes the tile from somewhere else and turned a little (`smallTile`), blended so that the slopes keep their variance (/ the length of the weights, not their sum). Two more causes: waves shorter than two pixels weave patterns, so each half of a tile fades by its own shortest wave; and 24 waves, of which the wind leaves a handful, are the same mesh everywhere, whatever their place: 64 waves, turned per corner. The long trains were blamed first; a run with Waves on Flat showed the mesh clearest. Take away what you suspect before you change it.
- **The water breathed, everywhere alike** (user, 2026-12-30): gusts were read from the moving ripple tile, so they pulsed where they stood, as strong in still air as in a gale. A gust has to drift, and its strength has to come from `turbulence`.
- **Dark specks on falls**: where one looks through water at water a few rays in a hundred bounced off the second one, and water's own light, which counts the blocks of water, has no denoiser. Below 15 % such rays go straight on (splitWalk).
- **Near water had no shadows in the user's game** while every test had them: they play with the radiance cache off, the bench turns it on. Look at `run/config/halcyon.json` and run the scenes with the user's settings too (`scene@cache=false`).
- **A whole pool went wavy when the eye stood under a hole in its roof** (user, 2026-12-30): how open the sky is *at the eye* (`fp.lens.z`) stood for shelter. Whatever belongs to a place must be asked for at that place, never at the eye.
- **Bright water with a staircase edge under clouds** (user, 2026-12-30): where `water_glow.comp` lets go of the grid it took the sun for free of clouds. It takes `cloudShade` there, as far land does.
- **The same edge again with the wide sun glow** (2026-12-31): near water dimmed the glow by the clouds its mirror shows, far water by those before the sun. Both take the sun's own shade now.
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
- **`-Dhalcyon.waveLog=true` makes a frame of 40 to 60 ms every 5 s** (it looks for the highest point of the sea): never judge the longest frame with it on. `seaWind` and a scene's `weather:` also cost CPU the game does not have.
- When you look for the cause of a wrong pixel in water: colour the suspects (far land's side, top, `len`) and look. Two guesses were wrong before that.
- Water against glass is drawn 0.001 off it, and rays stepped 0.002 past each face: they were in water and did not know it. `onward` for every ray that goes through a face.
- Some sides of water have no face at all (beside the ninth of a block of air under a glass floor). A ray that ends below the surface without having met water counts it all the same (`waterOn`).
- **The radiance cache remembers wrong light for minutes**, and in a room of pale glass it feeds itself. Chunks were measured some frames after they came: until then their bed had full sun. A place that is lit
  differently strong in every run is such a leftover.
- `cloud_lay.comp` lays clouds over every pixel without a distance, after `far.comp`: a ray that ends in dark water must get one.
- **A lamp far off on the bed lit a room yellow** through 100 blocks of sea: lamps' rays did not count water in the cache and for bounces (`waterBefore`).
- A ray that missed water's face on its way in met the surface from below, 230 blocks up, and took the sky from there: a back face met "in air" means it was in water (`splitWalk`, `paneSees`).
- **How thick the water overhead is, is not how high its surface lies** (user, 2027-01-01): under a glass pool in the open the sky turned to deep water far around it and far land went black. Scene `pool`.

## Not done
- Toward the photos (user, 2026-12-31, not ordered yet): a sky mirror that breaks up on ripples finer than a pixel (clouds lie on near water as patches with sharp outlines), a golden sun path gathered on the crests with glare, a brighter and hazier sky over the horizon.
- `shade` costs up to 0.7 ms more since the short waves are steeper, with *3D waves: Off*, too; why is not known (debug/water-body/profile.md).
Lamps in water light it only for an eye in it, not from outside. Water seen in a mirror or through a second water surface sends no light. Without the denoiser (reference view) no glow.
A world of the game's own (contents by biome) and the night were not looked at.

Numbers and pictures: `debug/water-body/profile.md`.
