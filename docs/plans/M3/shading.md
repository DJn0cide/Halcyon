# M3 step 3.1: shading pass and reference mode

## What exists
- `rt/ShadePass.java` + `shade.comp`: runs right after the primary dispatch, reads the G-buffer (hit distance, albedo, normal,
  ids), writes the lit, tone mapped (ACES fit, sRGB) image into the G-buffer's debug image, which `PrimaryPass` blits.
  Per pixel and frame: one sun ray (a random point of the sun's disc, radius 0.267 degrees) and one sky ray (cosine weighted,
  constant sky radiance, so the estimate is radiance x visibility), both `visibility()` from 3.0. Albedo is treated as
  sRGB encoded (atlas values) and linearised. Sky pixels show the constant sky; the hand is unlit.
- Debug views (`-PhalcyonDebugView=` or the Debug page): `shaded` (the one sample, mip level 1 for the alpha test) and
  `reference` (samples averaged over frames in an RGBA32F image, alpha test at mip 0; resets when the camera, the view or the
  size changes; assumes a static world). Report fields `shadeGpuMsPerFrame`, `shadeGpuMsMax`, `referenceFrames`.
- Own GPU span: timestamps 5 and 6 of `AccelFrame`'s pool (an empty pair when not shading), so the shading cost no longer
  hides in `primary.gpuMsPerFrame`.
- Shared shader code: `rtcommon.glsl` (kinds, masks, triangle fetch, slim alpha, visibility) included by `ShaderSource`
  (the runtime compiler has no include callback). `tools/shadercheck.py` checks a shader offline with glslc.
- Dev flags: `-PhalcyonSeed=<n>` offsets the random sequence (two runs become independent estimates);
  scene field `shotFrames` (frames to wait before a photograph; the reference needs hundreds);
  `tools/imgdiff.py` (mean abs diff, RMSE, PSNR of two screenshots; needs PIL, run without `-I`).
- Placeholders until 3.2: fixed sun (0.4, 0.8, 0.45), sun radiance 2.6/2.45/2.2 (already divided by pi), sky 0.30/0.42/0.68.

## Numbers (forest, 2560x1440 native, time 6000, clear, validation off, three runs)
| | frame avg / 1% low | pass GPU | shade GPU |
|---|---|---|---|
| albedo view (baseline) | 2.08 / 4.27 | 1.64 | |
| shaded | 4.28 / 8.65 | 3.85 | **2.10** (2.09-2.11, max 2.22) |
| reference | 4.6 / 9.2 (2 runs) | | 2.42 (2.44, 2.40) |
Split of the shaded cost (one run each, other ray removed): sun ray only 0.41 ms, sky ray only 1.83 ms, both 2.10.
The sky ray is the cost: random directions per pixel do not trace coherently, the sun rays all point one way.
Memory: reference image 59 MB (allocated in reference mode only; shaded binds a 1x1 stand-in).

## Go / no-go: converged image stable between runs
Two independent runs (seeds 0 and 1) of `reference-forest`, photographed after about 1000 averaged frames:
mean abs difference 0.38/255, RMSE 2.17/255, PSNR **41.4 dB**. Go (the noise left is under 1% and concentrated on thin foliage
edges, where a sample is nearly binary). Photographs: `debug/lighting/shots/reference-forest_a_6000_clear_seed{0,1}.png`.
Validation 0 messages on shaded and reference (a first version had a format mismatch on the unused accumulation binding).

## Reading it against the envelope (hypothesis from the plan, 5.2 ms)
Plan: sun visibility 0.5 + sky 0.2 + one bounce 2.0 + shading 0.5. Measured: sun 0.4 (fits). The 1.8 ms sky ray is not an extra:
in 3.4 one cosine ray per pixel carries sky and bounce light together, so it replaces this ray and its cost is the bounce's
baseline before any shading at the hit. A bounce then needs sun visibility at the hit (a second ray), so the 2.0 ms line for
one bounce looks tight at native resolution (about 0.9 ms at the FSR Quality size, an estimate). To be settled in 3.4.

## Gotchas
- **View bobbing swung the picture.** The pixel's ray was rebuilt from the point unprojected at depth 0.5, which is only 0.1 blocks
  ahead of the eye (infinite far plane), while the game's view matrix also carries the bobbing as a shift of a few hundredths of a
  block: the shift dominated the direction (over 5 degrees, test `EyeOffsetTest`). Rays now start at camera + eye offset (frame
  block `eye`, offset 256) and the direction is that point minus the eye offset. The first attempt read the eye from the view matrix
  and did nothing: in 1.21.1 the bobbing (`bobHurt`, `bobView`) is multiplied into the *projection* matrix the level renderer receives,
  so the eye is found from the inverse of projection * view (`PrimaryPass.eyeOffset`, column 2 of the inverse, w-divided). Not yet checked live while walking (the bench player
  does not walk); the depth match is unchanged (1.43% forest).

## Not done on purpose
No pixel jitter (the primary pass traces pixel centres, so the reference is not anti-aliased; the upscaler in M4 needs jitter
anyway). Water and glass are shaded as plain surfaces; entities use their flat grey albedo (positions only, BACKLOG).
