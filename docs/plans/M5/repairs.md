# M5 repairs (5.7): what the user's cave pictures showed, 2026-12-22

Approved by the user on 2026-12-22, before the light tree. Branch `denoiser-repairs`. The denoiser's first scores came from easy scenes: no dark cave,
no water in a cave, no swimming mobs, no flicker number. Each step: numbers before and after on the same scene, its cost, then the docs.

| Step | What was wrong (read in the code) | Repair | Passes when |
|---|---|---|---|
| R1 tests | nothing measured these cases | scenes below; views of history age and noise; flicker and error pictures in `tools/denoise.py` | every case has a number |
| R2 dark caves | a ray that finds nothing counts as sky; with "Bounced light distance" at 48 blocks half the cave floors see blue sky | a ray that ends below ground brings no sky light | dark hall is black at both settings; outdoor pictures unchanged |
| R3 new pixels | a young pixel whose samples were all black has variance 0, so the filter keeps it black (speckles where the view opens) | noise of young pixels from their neighbourhood; a wider repair step; firefly guard; blue noise if it measures better | lava cave, moving: no black speckles, PSNR up |
| R4 light changes | the short average is itself noisy in caves, so the clamp hardly ever acts (up to 64 frames of lag) | a removed or added lamp shortens the history where it shone; other changes by a general change check that does not flash when mining | 3% off within 8 frames; mining a block: flicker unchanged |
| R5 water and glass | reflection and see-through are one signal: 6 frames, 1 pixel filter | two signals with their own guides (normal, depth, motion, texture colour) at what they show | cave pool as clean as the dry floor next to it; mirror edges as sharp as the direct view |
| R6 mobs | one vertex count for all mobs: any change drops every mob's motion; loose history test; plain grey (their textures never reach the rays) | motion per mob; tighter test; textures | swimming mobs: no trail over 2 frames; textured |
| R7 rare bright hits (after 5.1) | a dark cave far below glow berries: one ray in thousands finds a berry's glow. A blade of grass shares light with no neighbour (its plane is its own), and a pixel just come into view has nothing to average with: bright dots, blobs once filtered | plants share bounced light and sheen with plants as far away (`denoise_filter.comp near`); a sample may move a pixel's average by at most `RARE` (2) standard deviations of the tiles around it (`denoise_temporal.comp`) | berry hall: dots halved, light kept |
| R8 the user's berry cave (`cave-berry`, 3888 -132 -1653) | R7 treated the symptom. The cause is the lamp pick: a group of berries was rated from its centre, so a berry right beside a surface was picked hundreds of times too seldom, and counted for as much when it was. And 10 % of a still picture kept restarting its history: direct light there is a few percent of the total and tripped the lamp-changed test | groups also rated from their nearest corner, 40 entries a cell, a pick's weight capped (`lights.md`); a change under 3 to 8 % of all the light in the tile does not count (`judge`) | fewer dots, still patches gone, lamp out and on as fast as before |
| R9 black sun, black water from below | `finite()` in `shade.comp` turned values over 60,000 to 0, and the sun's disc is above that. The primary pass skipped back faces, so the water's surface seen from below was sky to the denoiser, which then dropped all it mirrors | `seen()` clamps what is looked at; no back face culling with the camera under water (`F.histInfo.y`) | `tests.py` checks both (`sun-disc`, `under-up`) |
| R10 flat angles | the filter's taps form a square on the screen; on a step's top, a row or two high, nearly all miss | taps follow the surface: squeezed across its tilt, up to 4 x longer along it (`lieDown`, `lie`), below n.v 0.5; water and glass too | flicker < 3 % at n.v < 0.1 |
| R11 thin water | water had no cap on rare hits, no wider look for new pixels, and lost its history when the jitter stepped over a strip a row high | all three, as solid surfaces have them | flicker < 10 % |
| R12 revealed spots | a new pixel started from its own one ray: dark and speckled for a dozen frames | it starts from last frame's light of the same surface around it (nearest and longest averaged count most, for 3 frames; `LENDERS`), and the filter's wider look brings in light, not only noise | dark floor in view for 1 frame: right brightness |

## Results (2026-12-22, RX 9070 XT, 1440p, FSR 4.1 Quality; `tools/denoise.py`, scenes `m5-hall-*`)
| | Before | After |
|---|---|---|
| R2 dark hall, "Bounced light distance" 48: mean brightness (should be 0) | 3.7 | 0 |
| R3 lava hall, moving: PSNR / SSIM / light kept | 34.2 / 0.917 / 0.80 | 35.0 / 0.955 / 0.98 |
| R4 lamp out, brightness against settled after 4 / 8 / 20 frames | 2.36 / 2.05 / 1.46 | 1.60 / 1.30 / 1.05 |
| R5 cave pool, moving: PSNR / SSIM | 32.3 / 0.929 | 34.5 / 0.979 |
| R5 pond / pond moving / window: SSIM | 0.9934 / 0.9927 / 0.985 | 0.9945 / 0.9943 / 0.989 |
| R6 swimming mobs: PSNR / SSIM | 36.2 / 0.973 (grey mobs) | 38.0 / 0.980 (textured) |
| Flicker, standing still: lit cave / pond | 0.56 / 0.44 | 0.27 / 0.29 |
| Forest, moving: frame average | 6.2 ms | 6.4 to 6.6 ms |
| Cave pool: frame average | 4.29 ms | 4.85 ms |
**R4 misses its goal** (3% off within 8 frames): it takes about 20 with FSR. FSR itself lags: with no denoiser at all the picture is at 1.27 after 4 frames and 1.12 after 8.
Both columns count from the frame the client sees the change (`late`). **Milestone `m5-rep`** (565 s): validation 0 of ours, white furnace
unchanged (1.0126 / 1.0084 / 1.0081), references equal to `m5-dn` except where mobs and items now have cut out textures. Everything costs a little more than `m5-dn`:
forest 6.02 -> 6.44 ms (1% low 6.42 -> 7.27), cave 5.96 -> 6.25, underwater 4.24 -> 4.49, forest native 10.43 -> 10.90 (over the 8.3 ms goal, as before).

**Tried and dropped:** evenly spread random numbers (Owen scrambled Sobol over 256 frames, per pixel and choice): 34.3 dB against 35.0 for plain random in the lava hall, 37.1 against
37.9 in the swimming scene. **Firefly guard:** not built then, nothing to catch in those halls; built as R7.
**R7** (scenes `m5-hall-berry`, `m5-berry-move`, four moving views; dots = brighter than 1.5 x the brightest reference pixel within 2 pixels): weight of the dots 1.76 -> 0.70
(plants alone 1.24, caps alone 1.03, both without a cap on direct light and sheen 0.82 and 1.21: runs of one variant differ that much, so only big steps count); about 0.5 of
it is plant edges that lie differently in the reference, not dots. Light 0.943 -> 0.939, denoiser +0.02 to 0.03 ms. **Tried:** the cap on settled pixels too: fewer dots, but 5 % of the light gone.
**R8** (`cave-berry`, against 2,048 samples, themselves noisy): dots 1051 -> 317 ppm, their weight 22.2 -> 4.6, PSNR / SSIM 25.5 / 0.869 -> 26.2 / 0.896, light 0.967 -> 0.984, restarting pixels 10 -> 0.1 %. Lamp out 1.60 / 1.30 / 1.06
after 4 / 8 / 20 frames, on 0.83 / 0.91 / 0.96: unchanged. **Tried:** no history clip and no cap on direct light (still 10 and 8 % restarting: not the cause); switching the direct test off (0.1 %, but doors and lamps need it).
**R9 cost:** looking level under water 4.22 -> 4.47 ms; straight up at the surface (`m4-up-water`) 3.22 -> 4.96 ms: those pixels were skipped before, now they are lit and denoised.
**Milestone `berry-cave`** (619 s, against `chunk-faults`): validation 0 of ours, furnace and references unchanged. Its timings were noisy, so old and new were timed back to back over 6 s:
forest 5.99 -> 5.80 ms, cave 5.59 -> 5.42 (noise; not slower). `reference-cave_b` came out turned by 25 degrees (stray mouse movement); taken again, 59 dB.
**Milestone `chunk-faults`** (574 s, against `light-tree`): validation 0 of ours, furnace and references unchanged, forest 5.85 -> 5.79 ms, cave 5.60 -> 5.54. Lamp out 1.60 / 1.30 / 1.05
after 4 / 8 / 20 frames as before; lamp on 0.84 / 0.91 / 0.96, old and new alike; lava hall 35.0 dB, light 0.99.
**R10 to R12** (`cave-berry`, `tools/surfaces.py`, against 4,096 samples; flicker = pixels moving more than 10 / 255 over 40 frames, camera still): water 50.8 -> 26 %, flat
(n.v < 0.1) 11.0 -> 4 to 5 %, plants 1.69 -> 0.96 %, rest 0.52 -> 0.34 %; dots on water 35,000 -> 0 ppm. Goal met on plants only. Without FSR water flickers 1 %, flat 0.4 % (more
pixels and no jitter): strips thinner than a render pixel are what is left. Turning 1 degree a frame (`cave-berry-turn`, `tools/reveal.py`), floor in view for 1 frame: light 0.87 -> 0.96,
error 21 -> 16 %. **Waving plants** (`wind=1`): only 0.96 % of the pixels restart (0.4 % still), and no more error than still ones.
**Tried and dropped:** crossing blades sharing history (plants 0.69 %, but blurred by day: `m4-move-f` SSIM 0.944 -> 0.915); direct light shared between far plants (no change);
looking further along a strip of water for history (within the noise); lenders counted evenly (`cave-berry-move` washes out: error 7.0 -> 9.0 %).
**Milestone `flat-water`** (607 s, against `berry-cave`): validation 0 of ours, furnace and references unchanged (`reference-cave_b` differs from the turned one of that run; 60 dB
against `chunk-faults`). Forest 5.86 ms, cave 5.60, under water 4.57, native 9.81. Old and new in turn, three pairs: denoiser +0.11 / +0.04 / +0.10 ms (forest / cave / under water).
**Not done:** a cave lit only from round the corner stays noisy at its darkest end: rare samples (5.1, 5.8). Mobs off screen in mirrors and shadows: done later, `offview-mobs.md`.

**How:** R2 `rt/GroundMap.java` (ground height per column, 2 MB, binding 23; `shade.comp openSky`). R3 `denoise_filter.comp` (SPARSE). R4 `denoise_temporal.comp tile()`. R5 `shade.comp
splitWalk`, `clearPixel`, `clearFilter`. R6 `rt/EntityCapture.java` (`follow`, `writeTextures`; 28 byte vertices), `rtcommon.glsl entityTexel`.
**Budget:** forest FSR Quality stays under 8.3 ms. **Not in this plan:** light reach (5.1), caves lit only by bounces (5.8), ReSTIR (5.6, 5.9). **Toggles:** none (faults).

## The user's checklist for a good denoiser, and where each point lives
| # | Point | Have | Goes to |
|---|---|---|---|
| 1 | smart sampling (ReSTIR) | one light picked by estimated brightness, GGX visible normals | 5.1 tree + several candidates per pixel; 5.6 ReSTIR DI; 5.9 GI and full path reuse (optional setting) |
| 2 | radiance cache in the world | no | 5.8 |
| 3 | separate signals | direct, bounced, specular, glow; reflection and see-through of water and glass (R5) | done |
| 4 | motion and confidence per signal | surface, reflection, see-through, each mob; confidence per side and tile | done |
| 5 | anti-lag, checked history | change found per tile, short average | done. Rays to verify history: not worth it, geometry already tells what was hidden |
| 6 | firefly guard | samples capped by the noise of the tiles around them, while a pixel is young (R7) | done; the cause, rare hits, goes with 5.8 |
| 7 | several filters | temporal + 5 widening passes + wider look for new pixels | done |
| 8 | rays where the noise is | no | 5.10 |
| 9 | GPU efficiency | packed guide, half floats | 5.11, each only if the numbers say so; even sampling: tried, worse |
| 10 | debug views and checks | signal views, history age and noise (`dnage`, `dnnoise`), furnace, timings, reference | done |
