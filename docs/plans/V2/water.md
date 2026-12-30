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
| `shade.comp` | takes away: view rays by `see`, sun and lamps by `lit`; `waterOver`: skylight and bounced light under water, also in the radiance cache; blocks of water behind a surface, 8 bits in the denoiser's signal |
| `water_glow.comp`, `WaterPass` | gives back: sun and sky scattered in the water, no noise, right after the denoiser. Shadows and caves from the fog's near grid (`reaches`), whose rays now run under water, too |
| `farlight.glsl` | the same for far land's water and for the bed beyond the loaded chunks |
| `farWaterWay` | a ray in water at the edge of the loaded chunks counts water only as far as the first far column has some |

## Gotchas
- Light stored in the radiance cache was lit as if there were no water: the bed of the sea was as bright as a beach. A sun ray that begins in water does not know it; the first face it meets from behind says so (`waterTransmit`).
- Without far land (Farfield) there is no `farparams`: `WATER_PLAIN`, one kind of water, no glow.
- **Loaded water stands a ninth of a block lower than far land's.** At the edge a ray over it hits the far column's side, and so did the mirror's ray: a bright line one pixel high. `farLight` takes such a side for the top, `farBeyond` lifts the mirror's ray.
- The edge also showed because far land used a shorter formula for how much water mirrors (`waterMirror` is the full one, for both) and counted light thrown back by the ground.
- Rays slip through between the water faces of two sections now and then: bright dots of bed on dark water. The faces overlap by 1/1024 block at the sections' edges (`FluidRenderer`).
- When you look for the cause of a wrong pixel in water: colour the suspects (far land's side, top, `len`) and look. Two guesses were wrong before that.

## Not done
Lamps do not light the water around them, shadows in it are coarse, the game's own floating specks look dark (step 6). Water seen in a mirror or through a second water surface sends no light. Without the denoiser (reference view) no glow.
A world of the game's own (contents by biome) and the night were not looked at.

Numbers and pictures: `debug/water-body/profile.md`.
