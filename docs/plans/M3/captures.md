# M3 3.6: scripted reference captures and image comparison

Tool: `tools/captures.py` (run without `-I`: Pillow). Reference = the `reference` debug view (accumulates 400 frames, 6 bounces, uncapped lights).

- `python tools/captures.py run <label> [scene ...]`: photographs every scene of the set (default all) with `-PhalcyonAccel -PhalcyonPrimary`
  and the scene's own time, weather and views; images go to `debug/lighting/reference/<label>/<scene>_<view>.png` (gitignored like all
  `debug/` PNGs; force-add only the numbers).
- `python tools/captures.py compare <labelA> <labelB>`: per image MAE, RMSE, PSNR (sRGB, of 255) and SSIM (luma, half size, 8x8 blocks).
- `python tools/captures.py list`: the set: reference-open, reference-forest, reference-village, reference-cave, reference-water, sky-noon,
  sky-sunset, sky-night, lights-ref, lights-many-ref, pbr-rig, cornell (20 images; scene files in `bench/scenes/`).
- Metric licence: written from the published formulas (MAE, RMSE, PSNR; SSIM of Wang et al. 2004), no code or library taken, so there is
  nothing to track. No FLIP/LPIPS: both have licences or models to check; revisit in M5 if a perceptual metric is needed for the denoiser.

## How it is used
- Before a lighting change: `run before`; after: `run after`; `compare before after` says which images moved and by how much.
- The noise floor (two runs of the same build) is in the table below: a difference under it is not a change. Anything above is.
- The captures run with `-PhalcyonCaveCut=0` (plans/M2/README.md: the reference never shares the 2.2b cut's holes).
- Real-time (1 sample) output is compared against these references from M5 (denoiser): same tool, label the shaded captures.

## Results (2026-12-19)
Baseline: `debug/lighting/reference/m3` (20 images, validation not run in this tool). Noise floor = two runs of the same build:

| image | MAE | RMSE | PSNR dB | SSIM |
|---|---|---|---|---|
| reference-open_a (warm-up 20 s) | 1.76 | 4.35 | 35.4 | 0.998 |
| sky-noon_w (warm-up 20 s) | 0.41 | 0.99 | 48.2 | 0.999 |
| reference-water_pools (warm-up 20 s) | 3.52 | 6.51 | 31.9 | 0.993 |
| reference-water_side | 0.27 | 1.18 | 46.7 | 0.999 |
| reference-cave_a / _b | 0.70 / 1.03 | 1.17 / 1.57 | 46.8 / 44.2 | 0.996 |
| cornell_front | 2.99 | 4.41 | 35.2 | 0.970 |
| reference-forest_a | 0.98 | 3.18 | 38.1 | 0.996 |
| reference-village_a | 3.79 | 5.95 | 32.6 | 0.994 |
| lights-ref row / left / right | 0.14 / 0.61 / 0.71 | 1.2 / 1.7 / 1.9 | 46.9 / 43.5 / 42.4 | 0.997-0.999 |
| lights-many-ref_floor, pbr-rig_row | 0.11, 0.35 | 0.3, 0.9 | 57.7, 49.5 | 0.998-0.9995 |
| sky-night / sky-sunset (all views) | 0.00-0.44 | 0.00-1.5 | 44.7-inf | 0.999-1.000 |

So a difference above about 2 MAE or below 35 dB PSNR (SSIM under 0.99) is a change in most scenes; in cornell, village and water-pools the floor is higher
(see gotchas). Values for forest, village, cornell, lights and sky-night/sunset are from the first pair (warm-up 6 s).

## Gotchas
- **World load shows up as noise.** With 6 s of warm-up the far terrain in `open`, `sky-noon` and `water` was still loading at the photograph (MAE 6.5, 8.8,
  5.4 between identical runs: haze where ground should be). 20 s of warm-up brought them to 1.8, 0.4, 3.5. Scenes that show far ground need it.
- `water_pools` keeps 3.5: moving water (the surface animates between runs). Compare its `side` view or freeze the water when it matters.
- **The cave scene was inside solid rock** (camera at 3872 40 -1720): back faces are not drawn, so the picture showed the surface seen from below
  through the stone. The scene now carves a 11x8x11 room (rig) with three lanterns and fills it back in at cleanup.
- Cornell's floor (3.0 MAE) is Monte Carlo noise of 400 frames with a glowing ceiling; more frames lower it.

## One game instance (2026-12-21)
`captures.py run` and `bench.py run` launch the game once for all their scenes (`BenchRunner` goes scene to scene in the same
world; ~55-70 s a scene). `scene@key=value` runs a variant with those settings (`bench/SceneSettings`: shortBounce, solidFarLeaves,
sunScatter, sway, upscaler, quality), so most comparisons need no second launch; shader or code changes and startup properties do.
The output is named after the whole spec. One log (`batch.log`), one validation count for the run.
- The reference average restarts when a chunk is re-meshed, the time jumps, a setting changes or a view starts (`ShadePass`),
  and a shot waits for its full frame count in one piece. Before this, a rig built during the average left the old terrain
  faintly in the picture (the first `foliage-light` captures were washed out by it). Moving entities do not restart it.
