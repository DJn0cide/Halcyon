# 4.7 Moving foliage (in progress: cost spike done 2026-12-21, nothing moves yet)

## Plan
Sway within a radius of the camera, fading out before its edge. Chunk structures read the raster's buffers directly, so moving foliage
needs its own positions-only copy, written by a compute pass each frame, and its own structures, refitted each frame. The raster
vertex shader uses the same function. Motion vectors evaluate it at the previous time. A pre-built loop of poses was rejected
(stepped motion, several times the memory).

## Foliage counted (forest `m4-cost-f`, sections within the radius of the camera)
| Radius | 32 | 48 | 96 | all loaded |
|---|---|---|---|---|
| Foliage triangles | 65k | 122k | 366k | 2,463k |
| Sections with foliage | 19 | 38 | 169 | |

## Cost spike (`rt/SwaySpike`, `sway_spike.comp`; `-PhalcyonSwaySpike=true`, result `swaySpike` in the bench JSON)
Synthetic leaf faces with the counts above, RX 9070 XT, idle queue, median of 60, two runs; validation 0.
| Radius | move GPU ms | refit GPU ms | rebuild GPU ms | CPU record ms | moved copy + structures (rebuild: + scratch) MB |
|---|---|---|---|---|---|
| 32 | 0.003 | 0.05 | 0.30 | 0.04 | 1.0 + 11 (1.0 + 7 + 7) |
| 48 | 0.005 | 0.06 | 0.40 | 0.07 | 1.9 + 21 (1.9 + 14 + 14) |
| 96 | 0.013 | 0.13..0.15 | 0.95 | 0.58 | 5.6 + 64 (5.6 + 42 + 42) |
| 96, 36 joined structures | 0.013 | 0.12..0.14 | | 0.09..0.11 | 5.6 + 64 |

- **96 blocks fits**: about 0.25 ms in all with refit and joined structures, against a 8.3 ms working budget. Refit, not rebuild.
- CPU cost follows the number of structures, not triangles: join them (about 10,000 triangles each).
- No upload per frame: the pass reads the chunk vertex buffer already on the GPU.

## Not measured
- **Tracing** the separate, uncompacted, refitted structures (overlapping boxes, alpha tests). This is the open cost; measure it first
  in the real build.
- Memory for copies per frame in flight, a denser biome (jungle), other hardware.

## Settings (with the build)
Foliage sway distance on a Halcyon page: Off, 32, 48, 96 (ceiling), saved like the others. Default chosen after the trace cost.
