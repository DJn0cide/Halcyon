# M3 step 3.0: visibility rays (cost probe)

## What exists
`visibility(o, d, tmax)` in `primary.comp`: 1 when nothing opaque lies on the segment, else 0. Terminate on first hit,
instance mask solid | far | entity (water and glass transmittance come with 3.1), no back face culling. The alpha test runs only
for cutout candidates (solid-layer geometry is flagged opaque per range in `AccelScheduler`, so it never reaches it) and uses
`alphaPassSlim`: three uv words and the material row (4 loads, not 15) at a fixed mip level (`VIS_LOD = 1`). The primary
ray keeps `alphaPass` (cone mip level, matches the raster).
Debug view `sunvis` casts one such ray per pixel towards a fixed sun (0.4, 0.8, 0.45); it is the cost probe, not lighting.

## Cost (forest, 2560x1440, native, three runs, pass GPU ms, view albedo as the reference for the debug blit)
| | pass GPU ms | over reference | frame avg / 1% low |
|---|---|---|---|
| reference (albedo) | 1.699 | | 2.118 / 4.25 |
| sun high (0.4, 0.8, 0.45) | 2.083 | **+0.38** | 2.507 / 5.02 |
| sun low (0.9, 0.15, 0.4), rays graze foliage | 2.361 | **+0.66** | 2.787 / 5.61 |

Variants tried, one run each (over the reference; high / low sun): full fetch with cone mip (the primary's `alphaPass`)
+0.43 / +0.96; slim fetch +0.39 / +0.70; no alpha test at all (opaque flag) +0.19 / +0.27; slim plus "cutouts beyond 24
blocks count as solid" +0.42 / +0.68 (no gain: the cost is candidates near the origin, not far texel work).
Gate (under 0.5 ms): **passes with a high sun, fails with a low one** at native resolution. At the FSR Quality internal
resolution (about 0.44x the pixels) the low sun would be about 0.3 ms: an estimate, not measured.

## Decision
Slim fetch stays (the only variant that is cheaper and keeps the alpha look). Opaque only is cheapest but leaves cast solid
shadows (wrong look). The low sun cost is carried into 3.1 as a measured risk (BACKLOG); levers there: shading at the
upscaler's internal resolution, half rate shadow rays, opacity micromaps (extension support of the dev card still to be queried).
Visual check of `sunvis` is against the converged reference of 3.1, not here.

## Gotchas
- LWJGL's shaderc crashes the game (exit 0xC00000FD, stack overflow) when a function takes a `buffer_reference` as an `out`
  parameter; glslc accepts it. Return the address (`uvec2`) and build the reference in the caller.
- `glslc --target-env=vulkan1.2 -fshader-stage=compute primary.comp -o x.spv` checks the shader in seconds (Vulkan SDK on PATH).
- The bench's screenshot readback produces 3 VUID messages (swapchain colour image lacks TRANSFER_SRC); a run without
  screenshots has 0.
