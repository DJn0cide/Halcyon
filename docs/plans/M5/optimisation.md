# Denoiser optimisation (2026-12-22, after the repairs)

Goal: the same picture for less. RX 9070 XT, 1440p, FSR 4.1 Quality. Each step against the same references (`tools/denoise.py --refs ref-opt`), before = `m5-rep`'s code.
| Scene, milestones `m5-rep` -> `m5-opt` | Denoiser | Shading | Frame average | 1% low |
|---|---|---|---|---|
| forest | 1.13 -> 0.72 ms | 3.16 -> 2.83 | 6.44 -> 5.69 | 7.27 -> 6.30 |
| cave, three lamps | 1.21 -> 0.91 | 3.59 -> 3.19 | 6.25 -> 5.60 | 7.07 -> 6.20 |
| underwater | 0.88 -> 0.63 | 2.28 -> 2.21 | 4.49 -> 4.09 | 5.11 -> 4.62 |
| many lamps | 0.78 -> 0.57 | 1.38 -> 1.25 | 3.39 -> 3.05 | 6.35 -> 5.05 |
| forest, native 1440p | 1.99 -> 1.59 | 6.83 -> 6.11 | 10.90 -> 9.74 | 11.87 -> 10.55 |

Cave pool (`m5-hall-pool`): denoiser 1.21 -> 0.80, frame 4.65 -> 4.18. Video memory of the denoiser and signals: 276 -> 219 MB, native 621 -> 494 MB.
Lamp going out: unchanged (1.60 / 1.30 / 1.05 after 4 / 8 / 20 frames). Validation 0 of ours, furnace unchanged. **`m5-opt` is the baseline from here on**;
`foliage-light` differs between any two runs (animated kelp, turning items).
**Same picture?** Error against the reference with its grain averaged out (4 x 4 blocks, RMS of 255), before / after: cave 0.88 / 0.88 and 0.71 / 0.71, lava hall 1.49 / 1.47,
swimming mobs 1.83 / 1.84. PSNR and SSIM within 0.1 dB and 0.0005.

## What helped
| Change | Gain |
|---|---|
| four taps a pass, straight and diagonal in turn, instead of eight | wide passes 0.11-0.13 -> 0.08-0.10 ms |
| four passes (1, 2, 5, 10 pixels) instead of five | 0.08-0.1 ms |
| light handed from pass to pass in 32 bits a colour (`packlight.glsl`), two images of 8 bytes instead of three | first pass 0.21-0.28 -> 0.12-0.14 with the fewer taps |
| shading as two shaders with the camera in the air: OPAQUE (everything but water and glass) and CLEAR | shade -0.10 to -0.31 ms: one shader needed 206 vector registers and spilled 224 bytes |
| signals 28 instead of 48 bytes a pixel, history through the sampler's own filter when all four neighbours fit | temporal about -5% |
| tiles summed with subgroup operations, pixel age in the guide | about -3% each of their pass |

## What did not
- **One image of 16 bytes a pixel:** slower than three of 8 (0.13 -> 0.155 a pass): the card reads 128 bit texels at a fraction of the speed.
- **Three passes:** 0.08 ms less, 3 to 5% more error everywhere. Not taken.
- **Five instead of nine samples for the ghosting guard:** more noise in the moving forest (SSIM 0.944 -> 0.938), and the guard costs nothing measurable.
- **Shared exponent for the lobe colours:** next to a saturated green the dark red is a few steps off: square root coding instead.

## Traps
- A filtered read mixes in a trace (1/256) of a neighbour with nearly no weight. Water keeps normal codes in the direct image: coloured lines at the shore. Filter only when all four fit.
- Half floats turned a broken ray into infinity, which was then dropped; packed light has no infinity: `finite()` in `shade.comp` drops it before packing.

## What is left
The temporal pass is half of the cost and mostly memory traffic (removing 9 of its 26 reads changed nothing; bytes do). Keeping the history itself packed could save up to an estimated
0.1 ms, at the risk of flicker from rounding. The shading pass's registers were settled by the full sweep, below.

# Full sweep (2026-12-23)
All numbers and what was tried: `debug/full-sweep/profile.md`. How shading runs now, each its own dispatch of `shade.comp`:
1. **Shading** (opaque / water and glass variants). It writes down the sun's ray and any bounce the radiance cache cannot answer instead of tracing them there.
2. **`SUN_PASS`**: the sun's rays, with the loops through leaves and water. A ray that starts below ground asks `rockAbove` first: solid rock alone settles most.
3. **`REST_PASS`** (`REST_SPLIT`): the leftover bounces from the list (24 bytes a pixel), 0.07 to 0.5 % of them.

Why apart: code that is never run still takes registers, and above 96 the card runs fewer pixels at once. Opaque shading went from 187 to 96, water and glass from 212 to 168.
**Before adding code to the first pass, look at its register count**; rare work belongs in a pass of its own.
- The raster no longer draws terrain under the traced picture (`PrimaryPass.coversTerrain()`), except with a screen open or for the depth comparison.
- Light rays read leaves and plants at full size: with the half size texture grass, cane and glass threw solid shadows.
- CPU: only structures with foliage are looked at for the wind (`AccelScheduler.foliageBlases`), not all of the world's.

# Rays that end in dark water (2026-12-24)
The user's frozen sea (`earth-look`, 771949 69 -358546; scene `ice-field`) took 62 ms, 83 ms looking straight down, 164 ms from below the ice. Two causes:
- **Geoforge had cut dry caves through the sea** (fixed there, worldgen 21): dozens of water walls one behind the other.
- **Rays in water that left the loaded chunks walked far land for up to 2,048 steps**, though nothing can be seen that far in water.

`lightReach(thr, sig)` in `shade.comp` is the distance after which less than 0.5 % (`DIM`) of a ray's light is left. Rays in water end there, also in far land (`farMost` in `farwalk.glsl`).
Water without an end is dark: before, such a ray was given the sky, a bright blue where there is none (the reference had it, too).

| 1440p, FSR Quality, frame ms | Before | Renderer fixed | New chunks as well |
|---|---|---|---|
| `ice-field` | 62.3 | 8.6 | 5.8 |
| straight down | 83.2 | 9.2 | 4.5 |
| from below | 164.4 | 9.1 | 1.3 |

Tried and dropped: a limit on the number of water walls and ending a path early by chance. Up to 2 ms less in the old chunks, but the walls far down went missing in the picture.
The scene needs a copy of `earth-look` named `claude-ice`: water slowly floods the shafts, so restore the region files before each run of old chunks.
