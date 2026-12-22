# Optimisation round 3: 2026-12-22
All numbers inside one session, FSR 4.1 Quality, shade ms / frame ms. Earlier rounds: `optimise.md`.

## Changes kept
Tools: `-PhalcyonPipelineStats` (dev; `PipelineStats.java`) logs the driver compiler's registers and scratch (spill) bytes of the primary and shade
pipelines (`Halcyon pipeline shade [...]: numUsedVgprs = ...`), so a change can be judged on register pressure as well as time. The card must list
`VK_KHR_pipeline_executable_properties`; nothing is requested without the flag.
- **Baseline:** the shade shader used all 256 vector registers and spilled 48 bytes of scratch. Registers decide how many waves a core keeps in flight,
  and a ray-query shader lives on that (every candidate waits on memory). Ablations (stubbing a part out and reading the register count): the
  bounce half 256 -> 155, the sun ray's water/leaf work -> 228-232, the triangle fetch alone 256 -> 189.
- **Streamed hit fetch (`traceHit`):** the 27-float `Tri` (three positions, uvs, colours) was live across the texture read, the ray cone and the
  normal. Now each corner is read, used and dropped (`unpackPos`/`unpackUv`/`coneLodOf` in `rtcommon.glsl`; `fetchTri` still serves the primary
  pass and the sun ray's alpha test). 256 -> 191 registers, scratch 48 -> 0. Forest 4.24 -> 2.83 shade (frame 6.53 -> 5.12), cave 2.99 -> 2.03,
  `lights-many` 2.21 -> 1.51, `m4-cost-stack` 8.03 -> 5.55 (frame 10.54 -> 8.09). Same session, old shader repeated at the end: identical.
  Pictures: reference mode, 13 views over forest, cave, water, glass, ice, window, lights: mean brightness differs by <= 0.01 of 255 (the old shader
  against itself: <= 0.012), pixel differences are re-rounded path decisions (PSNR 38-47 dB against 40-57 dB between two runs of the old shader).
- **Workgroup 8x8 -> 8x4** (`shade.comp`, `ShadePass.GROUP_X/Y`): one wave of 32 per group, the same pixels per wave as before. Three builds
  each: forest 2.83 -> 2.71, cave 2.03 -> 1.98, `lights-many` 1.50 -> 1.46, stack 5.55 -> 5.45, every time. 16x4 and 16x8 were slower (stack
  5.75 / 6.28); 4x8 was about as good.

## Whole round, before (`559b352`) and after, one session (shade ms; the old build repeated at the end agreed within 0.2)
| Scene | Before | After | Scene | Before | After |
|---|---|---|---|---|---|
| forest | 4.05 | 2.71 | `lights-many` | 2.21 | 1.46 |
| open water | 2.71 | 1.73 | `lights-rig` | 1.11 | 0.74 |
| underwater | 3.13 | 2.12 | forest, 1440p native | 8.90 | 5.85 |
| night | 0.96 | 0.64 | refraction stack (user's spot) | 8.03 | 5.46 |
| cave | 3.23 | 2.15 | | | |

Frame time: forest 6.33 -> 5.03 ms, the stack 10.54 -> 8.00, native 1440p 11.15 -> 8.11. Validation (stack scene): 0 messages of ours.

## No gain, not kept
- The material row read issued with the texture sample; the table entry read as one `uvec4`: identical (the compiler already does both).
- Alpha test at a coarser mip (lod 2, 4): identical, so the atlas' cache footprint is not a cost. Point sampling at lod 0: slower.
- Sun and moon light computed once instead of per vertex: a constant in their place saved nothing.

## Traps
- **Compiler luck:** the same `shade.comp` with one space added has measured forest 2.70 / cave 2.18 against 2.83 / 2.03. Repeat a
  variant with other whitespace before believing a difference under 0.2 ms.
- **Ablations that change where rays stop** (alpha test always passes, no texture) end rays at the first leaf, so they overstate the
  cost of the test: most of it is traversal through the holes.
- Pictures from two differently compiled builds differ pixel by pixel (32-53 dB); check the mean for bias instead.

## Not covered
- Only the dev GPU (RDNA4) is measured. Nothing here says what an NVIDIA card does.
