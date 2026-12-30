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

## Gotchas
- **The bed was as bright as in shallow water** (user, 2026-12-30, hundreds of blocks down). A slanted ray to the sun or the sky leaves the loaded chunks through the side when the sea is deep and meets no surface: no water,
  it seemed. And the radiance cache's rays skip faces seen from behind (`gBounceRay`), so they never met one at all. Now one ray goes straight up. A cost test had shown "no cost" for that part: it did nothing. No cost is a reason to look.
- **A bright ring around the eye, and a trail when moving back** (user, 2026-12-30). A ray in water gives up where next to nothing is left (`lightReach`, `DIM`), but the denoiser knows of a surface there, and its colour was left at 1:
- **The first dive stood still for 3.6 s** (user, 2026-12-30): with the eye in water `shade.comp` is another build, made on the render thread when first needed. `ShaderAhead` now builds what may be needed later (the other side of a water's surface, near air, rain, lightning, clouds) on a thread of its own; what is needed at once the render thread builds itself, it never waits for its turn behind the large ones (that cost 9.9 s on entering a world). Ten seconds after the first frame the log says `the game stood still N ms for a shader: ...` when one was still built late. New lazily built passes: use `ShaderAhead.Stage`.
  it wore the light of the pixels beside it. What is not reached now has no colour, and what is seen fades out before that distance (`waterFade`).
- Without far land (Farfield) there is no `farparams`: `WATER_PLAIN`, one kind of water, no glow.
- **Loaded water stands a ninth of a block lower than far land's.** At the edge a ray over it hits the far column's side, and so did the mirror's ray: a bright line one pixel high. `farLight` takes such a side for the top, `farBeyond` lifts the mirror's ray.
- The edge also showed because far land used a shorter formula for how much water mirrors (`waterMirror` is the full one, for both) and counted light thrown back by the ground.
- Rays slip through between the water faces of two sections now and then: bright dots of bed on dark water. The faces overlap by 1/1024 block at the sections' edges (`FluidRenderer`).
- When you look for the cause of a wrong pixel in water: colour the suspects (far land's side, top, `len`) and look. Two guesses were wrong before that.

## Not done
Lamps do not light the water around them, shadows in it are coarse, the game's own floating specks look dark (step 6). Water seen in a mirror or through a second water surface sends no light. Without the denoiser (reference view) no glow.
A world of the game's own (contents by biome) and the night were not looked at.

Numbers and pictures: `debug/water-body/profile.md`.
