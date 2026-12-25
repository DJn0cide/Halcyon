# 4.7 Moving foliage, with motion vectors (done 2026-12-21)

Leaves, plants and vines sway within a distance of the camera, the same in the raster and the traced scene; shadows follow.

## How
- **Mesh:** `Materials.wordForBlock` sets bit 16 (sways) and 17 (foot stays still: plants, not their upper half) above the row. Swaying quads go
  into their own range (`QuadFacing.FOLIAGE`, never culled by side); `BlockRenderer` clears bit 16 on a plant's foot vertices.
- **One motion:** `shaders/include/sway.glsl` (world position mod 1024), used by `terrain.vsh`, `sway.comp` and `primary.comp`.
  `rt/SwayClock` takes the frame's wind and camera once; plants stand still when paused and in the reference view.
- **Traced copy** (`rt/FoliageSway`): per foliage structure in range, positions written by compute and a structure refitted every frame;
  the top level takes it in place of the still one (same geometry layout, so shading is unchanged) and is refitted too.
- **Only near sections are split** (`AccelScheduler.updateSplit`: in at distance + 8, out at + 24). Elsewhere foliage stays in the solid
  structure: separate structures everywhere cost 0.4..1 ms of rays even with sway off.
- **Motion vectors:** sway bits interpolated at the hit x (offset at last frame's time - offset now).

## The world's wind (2026-12-25)
- `SwayClock` asks the weather for the wind where the camera is, four times a second (`HazeAir.here`; bench: scene key `weather`, `wind:9`). A world without
  weather has a light breeze of 3.5 blocks/s, more in rain and thunder. In water and in the reference nothing changes.
- `rt/SwayWind` turns it into numbers and **adds up** what moves (gusts' way, beat), so a change of wind never makes a plant jump; it settles in 2 s.
  - lean `0.32 * (1 - exp(-(v/9)^1.5))` blocks, swing 0.008 to 0.063, rustle from 3 blocks/s on, quicker beat in stiffer wind.
  - gusts of 120, 30 and 12 blocks travel **with the wind**; turbulence 0.35 to 1 (restless air, rain, storms) says how much they differ.
- Plants (`Materials.STEM`) bend from the foot with all of the lean; leaves and vines take 0.3 of it, or crowns would come off their logs.
- Sky light in the mesh makes caves and rooms calm (0.12 of the wind).
- Looked at in calm, 4, 9 and 16 blocks/s (`bench/scenes/sway-*.json`). Motion check at 9 (0.2 s apart, best match within a pixel): mean error on
  changed pixels 16.5 without motion, 10.7 with it, 20.6 reversed.

## Settings
"Foliage sway" on the Halcyon **World** page: Off, 32, 48 (default), 96 blocks; saved in `config/halcyon.json`. Strength is not a setting.
Dev: `-PhalcyonSway=N`, `-PhalcyonSwayTime=s`, `-PhalcyonSwayStep=s` (motion check).

## Measured (RX 9070 XT, forest `m4-cost-f`, 2560x1440, upscaler off, median of 3 alternating runs)
| Sway | frame avg / 1% low ms | shade GPU | move + refit GPU | structures | triangles | memory |
|---|---|---|---|---|---|---|
| Off | 9.70 / 19.5 | 7.35 | 0 | 0 | 0 | 0 |
| 48 | 10.59 / 21.3 | 7.92 | 0.10 | 50 | 182k | 35 MB |
| 96 | 11.29 / 22.7 | 8.45 | 0.21 | 156 | 459k | 88 MB |
- Off equals the frame before 4.7. The cost is mostly rays against the separate structures, not the refit the spike measured.
- **1% low is over 16.6 ms in this scene with and without sway** (19.5 native). FSR 4.1 Quality at 96: 6.53 avg against 5.91 before 4.7 (one run).
- Validation 0 (forest, water, lamps, FSR 4.1, moving camera). Depth mismatch 1.43 % off, 1.48 % at 48, 1.49 % at 96 (rays against raster).
- **Motion check** (albedo at two sway times, 0.4 s apart, warped with the motion view): mean error on changed pixels 27.8 without motion,
  10.3 with it, 23.8 with it reversed. The rest is uncovered background and alpha-test edges.

## Cost spike (before the build, `rt/SwaySpike`, `-PhalcyonSwaySpike=true`)
Refit 0.05 / 0.06 / 0.14 GPU ms at 32 / 48 / 96 (rebuild 0.95 at 96); it did not measure tracing, which turned out to be the larger part.

## Limits
- Leaves move up to about 0.15 blocks in a storm; leaf corners touching logs or ground can open thin gaps.
- Foliage seen through water or glass has no motion of its own. Plants from mods that are not leaves, bushes or vines do not move.
- CPU: still structures are rebuilt as sections cross the edge; not measured while flying fast. Presets do not set it yet (M4 closeout).
