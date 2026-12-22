# Optimisation round: where the trace time goes (measured 2026-12-21, nothing optimised yet)

RX 9070 XT, forest `m4-cost-f`, 2560x1440, upscaler off, sway 48, one run each (base run twice: shade 8.07 / 8.18 ms).

| Switched off | Shade ms | Saved | Picture unchanged if done properly? |
|---|---|---|---|
| nothing | 8.07 | | |
| the whole bounce | 1.64 | 6.5 | no |
| the sun ray's water/glass walk (`waterTransmit`) | 5.77 | 2.3 | yes where no water is crossed |
| block lights | 7.47 | 0.6 | grid: yes or better |
| block light visibility ray only | 7.99 | ~0.1 (noise) | |
| bounce ray capped at 48 blocks | 7.35 | 0.7 | no |
| cutouts opaque beyond 10 blocks | 7.49 | 0.6 | no |

Primary rays 1.7 ms, exposure 0.3 ms, everything else under 0.3 ms. In this scene 64 of 152 light clusters are looped over at
each path vertex. Temporary shader edits for the water and block ray rows; the other rows use existing dev switches.

## Round 1: done 2026-12-21
Same forest scene, one or two runs each.

| | Frame ms | Shade ms |
|---|---|---|
| before | 10.7 / 10.9 | 8.07 / 8.18 |
| after, full quality (4 runs) | 8.9 - 9.6 | 6.91 - 7.26 |
| + bounced light distance 48 | 8.47 / 8.88 | 6.33 / 6.54 (0.6 under full) |
| + simple leaves | 8.67 / 8.96 | 6.42 / 6.62 (0.5 under full) |
| + both | 8.30 / 8.29 | 6.01 / 5.99 |

- **Sun ray looks for water itself** (`sunVisibility`); the water walk only runs when the ray met water or glass.
- **Light grid** (`rt/LightGrid`, after the members in the light buffer; `-Dhalcyon.rt.noLightGrid`). Cells list clusters in list
  order, so the pick equals the full loop. Cap raised 64 -> 256: with the grid it costs the same as 64 (7.26 ms); without it
  10.3 ms (forest), 13.2 ms (cave `m46-cave2`, against 8.3 at 64 without a grid). The cap now changes the picture where more
  than 64 clusters were in range: they are lit instead of dropped.
- **LEAN shading build**: furnace and dev ablations are compiled in only when asked for.
- **Depth comparison** only with `-Dhalcyon.rt.depthCheck` (Gradle `halcyonDepthCheck`) or views depthdiff/rasterz. Without it
  the bench's `mismatchPercent` reads -1.
- **Solid faces**: two thirds of triangles are opaque now. Forest: no measurable gain (7.13 without, 7.27 with). Cave: about
  0.5 ms (7.39/7.47 without, 7.00/6.86 with). Primary rays unchanged.
- **Settings** (Performance page, off by default, `halcyonShortBounce`, `halcyonSolidFarLeaves`): bounce ray only.

Pictures (400-frame reference, cap held at 64) match before and after. Remaining differences: the grass side fringe and the dirt
under it are two faces in one plane, and which one a ray hits was already arbitrary; the new structures break some ties the
other way (about as many pixels gain green as lose it). The `opt-before` water `pools` picture is an outlier: the old code
captured again matches the new.

## Round 2: 2026-12-21
- **Sun and bounce in two passes: no gain, removed.** First-vertex direct light in one dispatch, the rest in a second: forest
  7.08/6.99 ms against 7.08/7.07; cave 7.11/7.15 against 7.72/7.38, inside that scene's run-to-run spread (6.9-7.7).
- **Opacity micromaps: still not exposed** (driver 26.10.1).
- **Leaf test: nothing to gain losslessly.** Forest shade 7.0 as is, 4.8 with the test run but every face solid, 3.8 with no test
  and every face solid: rays going on through the holes are ~2.3 ms, the testing ~1 ms. Reading the material only when the
  texture alpha does not decide: 7.08/7.09 against 7.08/7.07, removed.
- **Plants translucent** (`../M3/bounces.md`, scene `foliage-light`) costs forest shade +0.8 ms at 1440p native (7.07 -> 7.80/7.88)
  and +0.4 ms at FSR 4.1 Quality (3.39 -> 3.78; frame 5.75 -> 6.12). Also at bounce hits it was +1.85 / +0.9 ms.


## Round 3: 2026-12-22 (all inside one session; FSR 4.1 Quality, shade ms / frame ms)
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
