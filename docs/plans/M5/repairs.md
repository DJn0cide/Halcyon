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

Order: R1 first, R2 and R3 next (small, large gain), then R4, R5, R6.
**Budget:** forest FSR Quality stays under 8.3 ms average; the user's caves already take 8.2 to 9.8 ms, so R5 (the likeliest to cost) is measured on its own. A
step over +0.5 ms outside its own scene stops and goes to the user, with a setting proposed.
**Not in this plan:** light reach (5.1), caves lit only by bounces (5.8), ReSTIR (5.6, 5.9).
**Toggles:** none planned for the repairs (they fix faults); debug views only. Ask if one costs more than expected.

## The user's checklist for a good denoiser, and where each point lives
| # | Point | Have | Goes to |
|---|---|---|---|
| 1 | smart sampling (ReSTIR) | one light picked by estimated brightness, GGX visible normals | 5.1 tree + several candidates per pixel; 5.6 ReSTIR DI; 5.9 GI and full path reuse (optional setting) |
| 2 | radiance cache in the world | no | 5.8 |
| 3 | separate signals | direct, bounced, specular, glow | R5: reflection and see-through of water and glass |
| 4 | motion and confidence per signal | surface, reflection, mobs | R5, R6; confidence: R4 |
| 5 | anti-lag, checked history | long and short averages | R4. Rays to verify history: not worth it, geometry already tells what was hidden |
| 6 | firefly guard | no | R3 |
| 7 | several filters | temporal + 5 widening passes | R3: repair step for new pixels |
| 8 | rays where the noise is | no | 5.10 |
| 9 | GPU efficiency | packed guide, half floats | 5.11, each only if the numbers say so; blue noise: R3 |
| 10 | debug views and checks | signal views, furnace, timings, reference | R1 |
