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
2. **Filter** (`denoise_filter.comp`), four passes of four taps 1, 2, 5, 10 pixels apart, straight and diagonal in turn: same class, same plane, same normal, and a brightness within a few
   deviations of the noise that is left (measured per pixel). Specular stops at the width of its lobe. The last pass multiplies the lobe colours back in.
   - *New pixels* (R3, R12): one that found no light yet looks certain to be black, so its noise is taken from 12 places further out on the same surface, and below 8 frames their light too
     (not direct light for plants: it blurs them by day). The temporal pass starts a pixel without any history from the same surface nearby.
   - *Flat angles* (R10): below n.v 0.5 the taps lie along the surface instead of in a square.
- **Parallax** (class HOLLOW): a pixel whose own relief keeps the sun off. Shares bounced light and sheen with SOLID, direct light only with its own kind, in the history as in
  the filter (else gaps between stones go grey in motion). Marked by the sun's pass in `shade.comp`, from the sun's middle; `pbr.md` 5b.2.
- **Water and glass** (class CLEAR, R5) are two pictures, what is seen through (INDIRECT) and what is reflected (SPECULAR). `shade.comp splitWalk` follows both to what
  they show every frame and lights one; each has its own history (counting only frames it was lit in), virtual distance (depth / index of refraction, or the mirrored path),
  normal and texture colour, so textures stay sharp and only light is filtered. Guides of the two travel in the direct image. Behind a second water surface the way is
  random again: that side is handed over whole (NO_SURFACE) and hardly filtered.
- Sky and the hand pass through. NaN and infinity never enter the history.

## Adding another denoiser (AMD Ray Regeneration, DLSS Ray Reconstruction)
DLSS Ray Reconstruction is in since 2026-12-24 (`RayReconstruction`, `../M4/dlss.md`), untested on a real card: the example to copy.
One class that implements `Denoiser`, one line in `DenoisePass.Kind` (`create`, `problem`). The settings list, saving, fallback to ours with the reason, timing and
the bench work from there. A choice that cannot run is not offered; the tooltip says why.
**AMD Ray Regeneration, state 2026-12 (FSR SDK 2.4, manual 1.2.1): DirectX 12 only, RX 9000 and later.** What it asks for and where it is here:
| It wants | We have |
|---|---|
| direct diffuse, indirect diffuse + ray distance | signals DIRECT (x), LIGHT (x), distances in DIRECT (y); all packed (`packlight.glsl`): one unpacking pass for an outside denoiser |
| direct and indirect specular + ray distance | LIGHT (y): both in one signal; split in `shade.comp` if it needs them apart |
| water and glass | with a denoiser on they arrive split (above): an adapter for a denoiser that wants one surface per pixel picks the side with the larger share |
| dominant light: distance to the blocker | not handed over: a small change in `sunVisibility` and one more image |
| diffuse and specular albedo (square root encoded) | COLOURS (square root of half the colour, 11 + 11 + 10 bits) |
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

## Cost
`optimisation.md` (2026-12-22): per pass, what made it cheaper, what did not. GPU time per pass: bench report `denoisePassesMs` (temporal, then the filter steps).

## Not done, not measured
- A mob seen in a mirror or through water has no motion of its own there; the upscaler softens it while it moves.
- RTX and older Radeon cards: only core Vulkan features are used, none was tested.
- 5.1 light tree, 5.6 light reuse; FSR's reactive mask (moving water showed no trails without it).

## Milestone run `m5-dn` (2026-12-22, 559 s)
Validation 0 messages of ours. White furnace 1.0126 / 1.0084 / 1.0081 (before: 1.0135 / 1.0085 / 1.0081). Reference pictures match the start of the round (41 to 48 dB).
They differ from `m4-base` wherever leaves let light through (24 to 28 dB): that baseline is older than the leaf light changes of 2026-12-21 22:02 to 00:16.
**`m5-dn` is the baseline from here on.**
