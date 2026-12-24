# M3 step 3.2: sky

## What exists
- `rt/SkyPass.java` + `sky_transmittance.comp`, `sky_multiscatter.comp`, `sky_view.comp` (shared: `skycommon.glsl`,
  `skyintegrate.glsl`): Hillaire 2020 look-up tables, RGBA16F. Transmittance 256x64 once per planet; multiple scattering 32x32
  and sky view 192x108 every frame (the sun moves, the camera climbs). Runs only while a shading view is on, before `ShadePass`.
- `shade.comp` (+ `skylookup.glsl`): `skyRadiance(dir)` reads the sky view for every ray that leaves the world (primary sky
  pixels and the sky ray); `sunLight()` / `moonLight()` are the directional lights through the transmittance table (the sun
  reddens towards the horizon and is gone below it); the moon takes over while the sun is down (one directional ray either way).
  `celestial()` draws sun disc, moon disc and stars for primary sky pixels only.
- `rt/PlanetModel.java`: the stand-in for Farfield's world interface. Radius from `-Dhalcyon.rt.planetRadius` (default 398,000
  blocks), surface at y 63. The LUT maths stays in Earth kilometres; one block is `6360 / radius` km, so the whole Earth-sized
  atmosphere is squeezed onto the smaller planet and the published coefficients stay valid.
- Sun direction from the game clock: `(-sin a, cos a, 0)` with `a = level.getTimeOfDay() * 2 pi` (the game's own nonlinear day:
  tick 11800 is a sun 13 degrees up, not 3). Moon opposite, brightness by the game's moon phase, 1/540 of the sun (1/60, then 1/180 until 2026-12-23, user's wish; automatic exposure is at its limit at night and does not make up for it) (a game choice,
  the real 1/400000 would be black). Stars fixed on a sphere that turns with the sun. Few bright, many faint ones; how many show depends on how far the eye
  is used to the dark (`../M4/exposure.md`): none with a lamp in view. Scenes `night-stars`, `night-lamps`. Own GPU span: stamps 7 and 8.
- Sun and moon discs are 1.5x the real size (radius 0.40 degrees) so they read against the stars; stars are 3 px dots at 1440p.
- Dev knobs: `-Dhalcyon.rt.sunIlluminance` (default 10.2 = a clear noon sun gives 2.6 radiance on white), scenes `sky-noon`,
  `sky-sunset` (time 11800), `sky-night` (time 18000), all in reference mode with 300 frames before the photographs.

## From high up (2026-12-24)
The air ends 100 km up = y 6314 at the default scale. Above it a ray begins where it comes into the air (`skyintegrate.glsl`, `transmittanceTo`); before, only the empty way to it was summed up and the
haze vanished. Scenes `space-below`, `space-above`, `space-dusk`, `space-far` (y 6300, 6330, 6330 at dusk, 20000).
- **Two sky tables** in one image (192x216) once the eye is over 500 blocks up: `skyRadiance` from the eye, `skyLight` from the land. Land is lit by the second, and `sunLight()` is the sun as it is down there.
  Rays use `skyFrom(o, d)` in `shade.comp`: the eye's sky from 40 km up, the land's below.
- Far land's haze table begins at `airStart` (40 km up) instead of at the eye, with 6 steps a slice instead of 2.
- From above 40 km the black of space does not count in the automatic exposure (bit 1 of `reset` in `exposure.comp`): it made all land too bright.
- Rays reach at least down to the land (`PrimaryPass`, length in `atlas.w`): over y 4096 the loaded chunks were a hole in far land.
- Beyond the end of far land the planet is plain grey ground (seen from y 20000 as a band under the rim).

## Numbers
LUT update: 0.04-0.07 ms in the sky scenes, 0.13 ms (max 0.35) in the forest while the GPU is busy; go was under 0.2 ms.
Shading pass in the forest with the real sky: 2.10-2.14 ms (was 2.10 with the constant sky), frame 4.37-4.44 ms avg, 1% low 8.8-9.2.
Horizon: dip of the horizon line at 43 blocks is 0.85 degrees from the sphere; the picture shows it about 20 px below the centre
(about 1.1 degrees at 17.9 px/degree): within 0.3 degrees, not exact (the table's horizon is soft). Validation 0 messages.
Photographs `debug/lighting/shots/sky-{noon,sunset,night}_*_after.png`.

## Gotchas (each cost time)
- The multiple scattering sums are plain means over the 64 directions. With the sphere's 4 pi factor in (as I first wrote it from
  memory of the sample code) the transfer exceeds 1, 1/(1-r) goes negative and the whole sky renders magenta.
- Combined samplers of images the compute passes also write stay in `GENERAL`; `PrimaryPass.sampled` declares
  `SHADER_READ_ONLY_OPTIMAL` (validation error otherwise) - use `sampledGeneral`.
- Below the planet's horizon the sky view holds air up to the ground, which is saturated red at sunset because the world has no
  ground out there. `skyRadiance` shows the horizon haze at 0.35 there until far terrain exists (M7).

## Not done on purpose
- **Aerial perspective table** (plan item): haze over far terrain only matters once far terrain is drawn (M7); at 200 blocks the
  scaled atmosphere gives about 2% haze. Moved to M7 in the plan (BACKLOG, DECISIONS).
- Moon phase shape (the moon is a plain disc), clouds, ozone-free "blue hour" tuning, exposure (M4).
- Not compared with an independent reference yet (Blender's sky texture is a candidate for 3.5/3.6).
