# Denoiser (M5 5.2 to 5.4, 2026-12-22)

One sample per pixel in, a clean picture out, at the render size, before the upscaler. Swappable: the renderer only knows `rt/Denoiser.java`.
Code: `Denoiser` (interface, inputs), `DenoisePass` (choice, fallback, timing), `HalcyonDenoiser` (ours), `denoise_common.glsl`,
`denoise_temporal.comp`, `denoise_filter.comp`, `StorageImages`, `ImageStage`. Setting: Halcyon settings, Picture, **Denoiser** (`halcyon.json` key
`denoiser`; dev default `-PhalcyonDenoiser=off|halcyon`; bench scene key `@denoiser=off`). On by default.

## Ours: plain Vulkan compute, every ray tracing card, no vendor code
1. **Temporal** (`denoise_temporal.comp`): finds each surface in last frame's picture (motion vector, then class, plane distance and normal must match;
   if the jitter stepped over an edge, any matching neighbour) and averages: bounced light 64 frames, direct 32, specular 48.
   - *Light that changed* (repair R4): each 8 x 8 tile compares its new samples with the history they met, over its neighbours (tent weights: equal ones make
     tiles amplify each other into dots) and 3 frames. 6 to 8 standard deviations start a correction: darker scales the history, brighter shortens it. For some
     frames after that, tiles next door need only 2 to 3.5. A moving shadow is caught per pixel: the long average stays within 3 deviations of a 5 frame one.
   - *Reflections* on smooth surfaces (roughness < 0.4) are followed at the reflected object's distance, not the surface's.
2. **Filter** (`denoise_filter.comp`), five passes with taps 1, 2, 4, 8, 16 pixels apart: same class, same plane, same normal, and a brightness within a few
   deviations of the noise that is left (measured per pixel). Specular stops at the width of its lobe. The last pass multiplies the lobe colours back in.
   - *New pixels* (R3): one that found no light yet looks certain to be black, so its noise is taken from 12 places further out on the same surface.
- **Water and glass** (class CLEAR, R5) are two pictures, what is seen through (INDIRECT) and what is reflected (SPECULAR). `shade.comp splitWalk` follows both to what
  they show every frame and lights one; each has its own history (counting only frames it was lit in), virtual distance (depth / index of refraction, or the mirrored path),
  normal and texture colour, so textures stay sharp and only light is filtered. Guides of the two travel in the direct image. Behind a second water surface the way is
  random again: that side is handed over whole (NO_SURFACE) and hardly filtered.
- Sky and the hand pass through. NaN and infinity never enter the history.

## Adding another denoiser (AMD Ray Regeneration, DLSS Ray Reconstruction)
One class that implements `Denoiser`, one line in `DenoisePass.Kind` (`create`, `problem`). The settings list, saving, fallback to ours with the reason, timing and
the bench work from there. A choice that cannot run is not offered; the tooltip says why.
**AMD Ray Regeneration, state 2026-12 (FSR SDK 2.4, manual 1.2.1): DirectX 12 only, RX 9000 and later.** What it asks for and where it is here:
| It wants | We have |
|---|---|
| direct diffuse, indirect diffuse + ray distance | signals DIRECT, INDIRECT (a) |
| direct and indirect specular + ray distance | SPECULAR (a): both in one signal; split in `shade.comp` if it needs them apart |
| water and glass | with a denoiser on they arrive split (above): an adapter for a denoiser that wants one surface per pixel picks the side with the larger share |
| dominant light: distance to the blocker | DIRECT.a is visibility: the distance is a small change in `sunVisibility` |
| diffuse and specular albedo (square root encoded) | MOD_DIFFUSE, MOD_SPECULAR (linear: one conversion pass) |
| linear depth, normal + roughness + material type | guides HIT_T, NORMAL, MATERIAL, IDS (one packing pass) |
| motion in uv plus the change of depth | MOTION (uv; the change of depth comes from `Frame.moved`, as in our temporal pass) |
| jitter, view, unjittered projection, camera delta, frame index | `Frame` (index: count in the adapter) |
| runs at the render size, before the upscaler | yes |
`DenoisePass.Kind.RAY_REGENERATION` already looks for `amd_fidelityfx_denoiser_vk.dll` in the FSR folder and explains itself.

## Quality (`python tools/denoise.py`, native 1440p, against 256 samples with the same bounces, PSNR dB)
| Scene | Raw | Denoised | Light kept |
|---|---|---|---|
| forest | 21.8 | 36.0 | 0.998 |
| cave, three lamps (2 views) | 22.7 / 21.8 | 39.7 / 41.1 | 0.995 |
| forest, camera moving and turning | 21.1 | 31.5 | 0.998 |
| window day / night | 19.7 / 25.3 | 39.9 / 42.7 | 0.998 / 0.984 |
| pond (2 views) / mirror | 27.2, 25.8 / 30.0 | 46.9, 45.2 / 48.8 | 0.998 / 0.999 |
| pond, camera moving; with FSR 4.1 Quality | 26.2; 34.6 | 43.9; 37.2 | 0.998 |

**Caves, cave water, mobs, lamps going out:** `repairs.md`, with numbers before and after.

## Cost (RX 9070 XT, 1440p, FSR 4.1 Quality, frame average / 1% low)
Forest 4.76 / 5.21 -> 5.82 / 6.23 ms, cave 4.68 / 5.14 -> 5.87 / 7.07, water 2.92 -> 3.05. Of the forest's 1.06 ms: denoiser 0.83, signals in the shading pass 0.33.
Native 1440p: 1.8 ms + 0.7. Video memory: 275 MB at FSR Quality, 618 MB native (freed when off).

## Not done, not measured
- A mob seen in a mirror or through water has no motion of its own there; the upscaler softens it while it moves.
- RTX and older Radeon cards: only core Vulkan features are used, none was tested.
- Memory: R11G11B10 for the lobe colours and `extra` saves about 80 MB native. 16-bit maths, skipping sky tiles.
- 5.1 light tree, 5.6 light reuse; FSR's reactive mask (moving water showed no trails without it).

## Milestone run `m5-dn` (2026-12-22, 559 s)
Validation 0 messages of ours. White furnace 1.0126 / 1.0084 / 1.0081 (before: 1.0135 / 1.0085 / 1.0081). Reference pictures match the start of the round (41 to 48 dB).
They differ from `m4-base` wherever leaves let light through (24 to 28 dB): that baseline is older than the leaf light changes of 2026-12-21 22:02 to 00:16.
**`m5-dn` is the baseline from here on.**
