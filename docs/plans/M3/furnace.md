# M3 3.5: white furnace, Cornell box, test rooms

Energy test of the path tracer. `-PhalcyonFurnace` (dev flag, `-Dhalcyon.rt.furnace=true`, `ShadePass.FURNACE`, push constant `flags` bit 0).

## The furnace
- Uniform sky of radiance 1, no sun, moon or block light, every albedo 1 (vanilla textures ignored), no emission glow. The `reference`/`shaded`
  view then writes radiance x 0.5 with no tone map or sRGB: an energy conserving estimator gives 127.5/255 on every pixel.
- `python -W ignore tools/furnace.py shot.png` prints the mean, 1%, median and 99% of radiance (1.0 = perfect). Run without `-I` (needs Pillow).
- Bounces: `-PhalcyonRefBounces=32` (reference) is enough: the rest of a path carries (albedo)^n of the energy only for albedo < 1; at 1 it
  needs many, so it also shows truncation.

## Results (2026-12-19)
| Scene | Before | After |
|---|---|---|
| pbr-rig (flat, open), 8 bounces | 0.93 (floor far 0.76) | 1.004 (floor 1.003-1.010) |
| open-top white box, 32 bounces | - | 1.012 (centre 1.017, floor 1.018) |
| forest, 32 bounces | 0.795 (64 bounces: 0.796, not truncation) | 0.976 mean, median 0.996, 1% 0.706 |

The sky alone reads 1.004: that is the 8-bit quantisation of 127.5 and sets the floor of the test (about +0.4%).

## What was wrong, what was done
Two losses, both in the surface model (`shade.comp`, `directLight` and the path loop):
1. The diffuse lobe kept its full albedo under a specular lobe that also reflects: energy up to 1 + F. Now the diffuse layer is multiplied
   by `1 - specularAlbedo`, where the directional albedo of the GGX lobe is Karis' split-sum fit `envAB(rough, n.v)`.
2. Single scattering GGX loses energy on rough surfaces (up to about 40% at roughness 1, high F0). The specular weight is multiplied by
   Fdez-Aguera's multiple-scattering compensation `1 + F0 (1/(A+B) - 1)` (the same factor on the highlight of the sun ray).
Lobe choice probability uses the same two terms (`ws`, `wd`), so noise does not grow.

## Known residual
- Forest: mean 0.976, 1% low 0.706. The dark tail is paths that lose energy where a reflected direction goes below the surface (ends the
  path, the VNDF reflection rule) and leaf cavities. +2% overshoot in the box is the fit's error. Both under 3%: not chased now (BACKLOG).
- Entities are positions only: they take the surface of the block row 0 (not part of the test).

## Cornell box and rooms
- `bench/scenes/cornell.json` (night, enclosed: white walls, red left, green right, 5x3 glowstone ceiling patch, two white boxes, open front),
  `bench/scenes/furnace-box.json` (the same without ceiling and light, for the furnace). Photographs in `debug/lighting/shots/`:
  `cornell_front_18000_clear_{1,6}bounce.png`, `furnace-box_front_6000_clear_32bounce.png`.
- The Cornell box shows colour bleeding from both walls onto the boxes, soft shadow under the ceiling light, no dark discs.
- **One bounce bias, measured:** the mean linear brightness of the room at 1 bounce is 0.911 of 6 bounces (0.248 vs 0.272). An enclosed room
  loses about 9% with one bounce; the open scenes lose about 1% (bounces.md). The M5 denoiser / M4 second bounce decision can use this.
- The water/glass test inputs for M4 come with the village and `water` scenes already in the bench; no new rooms needed.

## Cost of the energy fix
Forest shaded at 1707x960, one bounce: shade 2.19-2.31 ms (was 2.10-2.24), frame 3.39-3.59, 1% low 6.9-7.2. Validation 0 messages (cornell).
