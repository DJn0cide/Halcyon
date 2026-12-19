# M3 plan (approved 2026-12-19): path tracer, materials, sky and reference

Roadmap: `../../ROADMAP.md` (M3). Scope: `../../VERSION-1.md`. Contracts it builds on: `../M2/design.md` ("Reserved for M3").
Branch: `lighting` from `main`. Approved with notes: treat the 5.2 ms envelope as a hypothesis; alpha skipping only where geometry is truly non-cutout (far leaf opacity must match the raster rule); entity shading data is positions only, so secondary rays need a fallback or exclusion (BACKLOG).

## Checkpoint (2026-12-19, before M3)
- **Order:** the roadmap puts the reference mode (3.3) and the furnace test (3.4) after the lighting. Proposed instead:
  build the yardstick first, so 3.1 and 3.2 are judged against converged images from their first frame.
- **Cost risk:** every secondary ray pays the alpha test that costs 0.6 ms of the 1.5 ms primary pass in the forest.
  Shadows and bounces multiply it. Deal with it before adding rays (3.0 below).
- **Budget:** frame target 8.3 ms, hard limit 16.6 ms. Today forest = 2.05 ms with primary rays at native 1440p
  (FSR Quality shades about 0.44x the pixels; not yet measured). Working M3 envelope, to be agreed from numbers:
  primary 1.5, sun visibility 0.5, sky 0.2, one bounce at one sample per pixel 2.0, block lights 0.5, shading and
  composition 0.5; total about 5.2 ms, leaving room for the denoiser (M5) and far terrain (M7).

## Steps (each ends with a go/no-go on the numbers)
- **Status:** 3.0 done 2026-12-19 (`rays.md`): visibility ray +0.38 ms high sun, +0.66 ms low sun in the forest at native 1440p.
  Passes with a high sun, misses the 0.5 ms gate with a low one; carried into 3.1.
  3.1 done 2026-12-19 (`shading.md`): reference mode converges (41.4 dB between independent runs); shaded pass 2.10 ms in the
  forest, of which the sky ray 1.8 (it becomes the bounce ray in 3.4).
  3.6 done 2026-12-19 (`captures.md`): `tools/captures.py` run/compare, 20 reference images in 12 scenes, SSIM/PSNR/RMSE/MAE written from the formulas
  (no licence), noise floor measured; found and fixed a cave scene inside rock and far terrain still loading at the shot.
  3.5 done 2026-12-19 (`furnace.md`): `-PhalcyonFurnace` white furnace; found and fixed two energy errors (diffuse under specular, GGX
  single scattering); flat scenes 1.00, open box 1.01, forest 0.98; Cornell box and furnace box scenes; one bounce in an enclosed room
  is 91% of six; the energy fix costs about +0.08 ms.
  3.4 done 2026-12-19 (`bounces.md`): path tracer in the shading pass, GGX lobes, default PBR, translucent leaves; one bounce
  costs about 1.8 ms at 1707x960 (forest frame 3.3-3.5 ms, 1% low 6.6-7.1); over the target at native only.
  3.3 done 2026-12-19 (`lights.md`): block lights from a capped, clustered list, one picked per pixel; 64 lights cost +0.49 ms
  in a lantern field, +0.1 ms in the forest.
  3.2 done 2026-12-19 (`sky.md`): LUT update 0.04-0.13 ms, sun/moon/stars, planet stand-in; aerial perspective moved to M7.
- **3.0 Profile scene and cheap secondary rays.** Fixed scenes (open, forest, village, a cave, a Cornell box room),
  time 6000 and clear weather. Then the ray query helpers: `visibility(from, to)` with terminate-on-first-hit and an opaque
  fast path; slim candidate fetch for the alpha test (uv and material only); a flag that skips the alpha test for
  geometry without cutouts. Go: a shadow-style ray in the forest costs under 0.5 ms at 1440p.
- **3.1 Shading pass and reference mode.** A compute pass reads the G-buffer and shades with the sun and a constant sky;
  accumulation over frames (reference mode, a debug flag then a Debug page entry) with a fixed camera. Go: converged
  image is stable between runs.
- **3.2 Sky.** Hillaire 2020 LUTs (transmittance, multiple scattering, sky view, aerial perspective) in compute,
  `skyRadiance(origin, dir)`, sun colour from path transmittance, moon and stars, planet radius from a stand-in
  interface (Farfield later). Go: LUT update under 0.2 ms; horizon follows the curve.
- **3.3 Block light and emission.** Light list (capped, one picked per hit, no reuse), torch and lava from the material
  table, accepts temporary lights. Reference mode ignores the cap.
- **3.4 Bounces and PBR materials.** Spread from roughness (smooth = tight around the reflection), default PBR
  values for vanilla and modded blocks, translucent foliage, scattering fields reserved. Go: one bounce within the
  envelope; if not, half resolution or a cheaper sampling path (measured, not guessed).
- **3.5 White furnace, Cornell box and test rooms.** Furnace test passes (energy conserved); rooms double as the
  `water`/`glass` inputs for M4.
- **3.6 Captures and image comparison.** Scripted captures of every scene in reference mode, an error metric
  (check its licence), numbers into `debug/lighting/`.

## Toggles to ask when each step lands (CLAUDE.md)
Sun shadows and bounces quality, block light count, reference mode (debug), sky LUT quality: graphics option or debug
flag each; presets (hidden until now) get their first entries here.

## Done (M3)
Reference images of every scene; furnace test passes; budgets met or the gap is named; validation clean; docs and
CODEMAP updated.

## Open questions for the user
1. Agree the reorder (reference mode and furnace first)?
2. Keep `-PhalcyonAccel` as the debug gate until 3.4 lands, with the settings screen gaining a Lighting page then?
3. Is the working envelope above acceptable as the starting point?
