# M4 close-out (2026-12-21)

Milestone set on `water-glass`, 7800X3D + RX 9070 XT. Images: `debug/lighting/reference/m4-close*` (not committed).

## Done test (`README.md`)
| Item | Result |
|---|---|
| Correctly upscaled frame, denoiser inputs verified | motion views flat (0 pixels more than 8/255 off), `sigdiff` black (`motion.md`, `signals.md`) |
| Water and glass reference images of the 4.0 scenes | all present, checked by eye |
| Validation | 0 messages of ours over 28 reference and input scenes (screenshot readback counted apart) |
| Unit tests and build | pass |
| White furnace (32 bounces) | box 1.013, pbr-rig 1.009, forest 1.008 (M3: 1.012, 1.004, 0.976) |
| Budget at FSR 4.1 Quality (8.3 ms working, 16.6 hard) | met on every scene below |
| Memory, 60 s flight (`walk-away`) | driver 1.9 -> 2.1 GB, flat from 30 s to 59 s; `releasedMB` stayed 0: not a leak test |

## Cost, three runs, FSR 4.1 ML Quality (frame avg / 1% low, ms; spread under 0.2 avg)
| Scene | frame | 1% low |
|---|---|---|
| m46-cave2 | 6.85 | 13.2 |
| m4-cost-f (forest) | 6.32 | 12.3 |
| m4-up-water | 3.93 | 8.0 |
| lights-many | 3.03 | 6.0 |
| m4-up-night | 2.29 | 4.6 |
| lights-rig | 2.14 | 4.3 |
| m46-noon / night | 1.34 / 1.30 | 2.5 / 2.3 |
| m4-cost-f, 1440p native | 10.78 | 21.3 |

## Against M3 images
Most differ strongly (MAE up to 79): M4 replaced the debug tone curve with exposure and PBR Neutral, and added water, glass and foliage light.
Checked by eye, not numerically: nothing broken. The baseline for later comparisons is `m4-base` (256 samples, the faster bench, `docs/profiler/tests.md`).

## Not checked
Live play while moving (noise inside leaf shadows, upscaler on sway), the standalone game without the mod suite, NVIDIA cards, hovering the new tooltip.

## Carried over
4.1b (camera straddling the water surface) not built: `BACKLOG.md`. M5 starts with its own plan, approved before code.
