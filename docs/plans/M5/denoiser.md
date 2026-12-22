# Denoiser (M5 5.2 to 5.4, 2026-12-22)

One sample per pixel in, a clean picture out, at the render size, before the upscaler. Swappable: the renderer only knows `rt/Denoiser.java`.
Code: `Denoiser` (interface, inputs), `DenoisePass` (choice, fallback, timing), `HalcyonDenoiser` (ours), `denoise_common.glsl`,
`denoise_temporal.comp`, `denoise_filter.comp`, `StorageImages`, `ImageStage`. Setting: Halcyon settings, Picture, **Denoiser** (`halcyon.json` key
`denoiser`; dev default `-PhalcyonDenoiser=off|halcyon`; bench scene key `@denoiser=off`). On by default.

## Ours: plain Vulkan compute, every ray tracing card, no vendor code
1. **Temporal** (`denoise_temporal.comp`): finds each surface in last frame's picture (motion vector, then class, plane distance and normal must match;
   if the jitter stepped over an edge, any matching neighbour) and averages: bounced light 64 frames, direct 32, specular 48.
   - *Light that changed:* a second average over 5 frames (8 was slower to follow a lamp and no cleaner); the long one may not leave mean +- 3 deviations of the short ones around it.
   - *Reflections* on smooth surfaces (roughness < 0.4) are followed at the reflected object's distance, not the surface's.
2. **Filter** (`denoise_filter.comp`), five passes with taps 1, 2, 4, 8, 16 pixels apart: same class, same plane, same normal, and a brightness within a few
   deviations of the noise that is left (measured per pixel). Specular stops at the width of its lobe. The last pass multiplies the lobe colours back in.
- **Water and glass** (class CLEAR) are one signal, the whole colour: which way the light went (reflected or through) changes per frame. It holds textures, so:
  sharp (Catmull-Rom) history, 24 frames standing still, 6 when moving or when an upscaler averages after us, filter of 1 to 2 pixels only.
- Sky and the hand pass through. NaN and infinity never enter the history.

## Adding another denoiser (AMD Ray Regeneration, DLSS Ray Reconstruction)
One class that implements `Denoiser`, one line in `DenoisePass.Kind` (`create`, `problem`). The settings list, saving, fallback to ours with the reason, timing and
the bench work from there. A choice that cannot run is not offered; the tooltip says why.
**AMD Ray Regeneration, state 2026-12 (FSR SDK 2.4, manual 1.2.1): DirectX 12 only, RX 9000 and later.** What it asks for and where it is here:
| It wants | We have |
|---|---|
| direct diffuse, indirect diffuse + ray distance | signals DIRECT, INDIRECT (a) |
| direct and indirect specular + ray distance | SPECULAR (a): both in one signal; split in `shade.comp` if it needs them apart |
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

**Light that changes** (scene `m5-lamp`: two of three lamps removed, photographed N frames later, setting `@late=N`): brightness against the settled picture 1.19 after
8 frames, 1.03 after 20, 1.00 after 45.

## Cost (RX 9070 XT, 1440p, FSR 4.1 Quality, frame average / 1% low)
Forest 4.76 / 5.21 -> 5.82 / 6.23 ms, cave 4.68 / 5.14 -> 5.87 / 7.07, water 2.92 -> 3.05. Of the forest's 1.06 ms: denoiser 0.83, signals in the shading pass 0.33.
Native 1440p: 1.8 ms + 0.7. Video memory: 275 MB at FSR Quality, 618 MB native (freed when off).

## Not done, not measured
- Moving mobs, and stability over time as a number (only single pictures were compared).
- RTX and older Radeon cards: only core Vulkan features are used, none was tested.
- Memory: R11G11B10 for the lobe colours and `extra` saves about 80 MB native. 16-bit maths, skipping sky tiles.
- 5.1 light tree, 5.6 light reuse; FSR's reactive mask (moving water showed no trails without it).

## Milestone run `m5-dn` (2026-12-22, 559 s)
Validation 0 messages of ours. White furnace 1.0126 / 1.0084 / 1.0081 (before: 1.0135 / 1.0085 / 1.0081). Reference pictures match the start of the round (41 to 48 dB).
They differ from `m4-base` wherever leaves let light through (24 to 28 dB): that baseline is older than the leaf light changes of 2026-12-21 22:02 to 00:16.
**`m5-dn` is the baseline from here on.**
