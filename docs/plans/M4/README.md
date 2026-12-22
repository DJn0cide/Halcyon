# M4 plan (draft 2026-12-19): water, glass and real-time inputs

Roadmap: `../../ROADMAP.md` (M4). Scope: `../../VERSION-1.md` (unchanged by this plan). Builds on: `../M2/design.md` (masks, G-buffer, `waterSurface`),
`../M3/README.md` (path tracer, reference mode, captures). Branch: `water-glass` from `main` (M3 merged as `e09510e`).
Status: **closed 2026-12-21** (`closeout.md`); approved 2026-12-19 with the two adjustments below.

## Decisions already made (user, 2026-12-19)
- **Approved with adjustments:** 4.7 (moving foliage) stays at the end of M4 (motion vectors and the upscaler contract are wired there; moving it after M5
  would mean re-validating the plumbing). Underwater view is a basic pass inside 4.1; its hard edge cases (camera inside the medium at the meniscus, waterline
  seen half in and half out) split into a short **4.1b** sub-step if 4.1 runs long. The layer cap (4) is a dev constant so a higher cap can be tried on the glass-stack scene.
- `tools/captures.py run <label> --validate` counts Vulkan validation messages per scene; M4 regressions are checked with it.
- **Out of version 1, stays out:** caustics, subsurface scattering for ice and snow (ice = tinted glass-like surface), diffraction and dispersion.
- **Allowed, non-blocking:** a cheap shimmer of shallow water: modulate the sun transmission slightly with `waterSurface` height/normal. A debug flag,
  off if it costs real time, never a player option before there is lighting to judge it by.
- **Early in 4.1:** the Village water-surface disagreement (one ray) is checked together with `behindT`, glass stacks and underwater rays,
  before any temporal history (M5) is wired.
- `-PhalcyonAccel` stays a debug flag; no player-facing ray tracing toggle until M4's settings page exists (4.5/4.6).

## Checkpoint (before M4)
- **State:** water and glass are separate instance masks and separate BLAS (merged water/glass BLAS exist, 2.4); the G-buffer records the surface and, behind it,
  the first opaque hit (`behindT`); the path tracer's secondary rays see opaque, far and entity only (no water, no glass); rays at water/glass surfaces do
  not bend or absorb. Reference and furnace tooling exist (3.1, 3.5), captures with a measured noise floor (3.6).
- **Budget:** 8.3 ms working target, 16.6 ms hard, judged at FSR Quality size (1707x960). M3 costs today (forest): shade 2.2-2.3 ms, frame 3.4-3.6 ms, 1% low 6.9-7.2.
  M4 must find its own envelope from numbers (4.0); denoiser (M5) and far terrain (M7) still need room.
- **Risk:** glass/water add rays per pixel in the worst places (looking through a pond, a window at night). Cost must be bounded per pixel (a hard cap of
  layers and bounces through water/glass), measured on the worst scene, not on the average one.
- **Risk:** 4.2-4.4 change what the G-buffer carries; every later pass depends on it. Freeze the contract in a doc before wiring (see 4.2).

4.0 done 2026-12-19: `scenes.md` (scenes, baseline numbers, Village ray closed).
4.1 done 2026-12-20: `water.md` (transparent walk, absorption, Fresnel, 4-layer cap, underwater basic; furnace 1.006, worst case 2.7 ms, validation 0).
4.1c/4.1d done 2026-12-20 (`water.md`): glass and ice refract with their own IOR, plain glass included; textures through a medium keep full detail. 4.1b (meniscus) still open.
Lights: the light tree (B) and light reuse (C) are planned in M5 (`../M5/lights.md`); 4.2 and 4.4 below only reserve what they need.

## Steps (each ends with a go/no-go on the numbers; checkpoint before each: reread `CLAUDE.md` and this plan)
- **4.0 Scenes and numbers.** Scenes: `water` (exists: column, glass stack, underwater), a pond edge, a window room (day and night), ice sheet,
  tinted glass wall, underwater cave mouth. Fixed time and weather. Reference captures of each (3.6 tool) before any change; cost of the worst scene.
  Close the Village disagreement here (ray dump on the one pixel; stacked water over non-opaque geometry expected).
- **4.1 Water and glass.** Path tracer sees water and glass in secondary rays; refraction (Snell, total internal reflection), Fresnel split of reflect/refract,
  absorption and tint by distance (Beer-Lambert, from the material table), water volume scattering with its own sun ray (design: one sample along the segment),
  in-water camera (underwater view: fog by absorption, surface seen from below). Flat surface first (VERSION-1: "flat surface at any height"),
  `waterSurface(position, time)` hook for normals later. Layers per pixel capped (default 4). Shimmer: optional flag, see above.
  Go: reference image of each scene matches an analytic or hand check (e.g. depth of a pond bottom by Snell, tint of a glass stack); furnace still passes with
  glass albedo 1 (no energy gain, loss only from absorption); worst scene within the envelope or a named plan to get there.
- **4.2 Material and G-buffer contract.** One doc, written first: what each target holds (surface, behind surface, diffuse/specular/sun signals, motion,
  material id, flags, and two reserved reservoir slots per pixel for light reuse, 16 bytes each, not allocated before M5 5.6), formats, and who writes/reads it. Water/glass layers stored as the front surface plus the first opaque hit (today) or two layers: decide
  from 4.1 numbers. Go: debug view for every channel; validation 0.
  **Done 2026-12-20:** contract in `contract.md` (front surface + behindT, signals planned for 4.4, reserved slots named); ids now carry flags (foliage, leaves, emissive, medium)
  with a `flags` debug view; shade pass masks the row. Tested light: build, shadercheck, `m4-window-day` once, validation 0, image checked.
- **4.3 Motion vectors and jitter.** Sub-pixel jitter (Halton, FSR's sequence), motion vector per pixel for terrain (camera), entities (previous transforms exist,
  2.5), moving foliage (4.7), and *through* water/glass (reflected/refracted vector rule). Go: reprojection test scene: static camera and moving camera, error of the
  vector against the known motion.
  **4.3a done 2026-12-21** (jitter, jitter-free camera motion, views, test: `motion.md`); **4.3b done 2026-12-21** (entity/hand history, through-media rule; limits in `motion.md`).
- **4.4 Separate diffuse, specular and sun signals.** Shading writes demodulated diffuse, specular, sun-visibility and block-light images (and albedo) for the M5 denoisers (block light separate, so many-light noise can be treated on its own).
  Go: recombining them equals the current shaded image (PSNR over 60 dB).
  **Done 2026-12-21** (`signals.md`): rebuild error at least 64 dB, validation 0; cost +0.75 ms shade in the forest with signals on (stores are free), recorded as an M5 watchpoint.
- **4.5 Upscalers behind an interface** (`upscaler.md`, plan changed 2026-12-21). FSR through AMD's runtime supplied by the player (we ship none), FSR 3.1 as the any-GPU choice, FSR 4.1 ML where the runtime says the GPU runs it,
  Bilinear/Off built in; settings Upscaler + Quality. Split: **4.5a** (done: `upscaler.md`) interface, internal size, bilinear, settings (no AMD file needed); **4.5b** (done: `upscaler.md`) runtime loader + FSR 3.1; **4.5c** (done: `upscaler.md`) FSR 4.1 ML, fixed exposure for it until 4.6: **4.6 must re-sweep the FSR exposure against the converged reference once the tone mapper has a real exposure** (`upscaler.md`, 4.5c).
  Go: FSR Quality output of a noisy frame is correctly sized, stable, with jitter and motion vectors verified. Frame generation is not in M4 (assessment in `upscaler.md`).
- **4.6 Exposure and tonemapping.** Exposure from scene luminance (histogram or downsample, smoothed), tone map replaces the debug ACES, sky/sun/torch scenes look right
  without manual exposure; furnace view stays raw. Go: night, noon, cave, lamp room readable without clipping.
  **Done 2026-12-21** (`exposure.md`): GPU histogram exposure + PBR Neutral, post passes 0.31 ms, scenes readable, FSR 4.1 exposure = 0.012 x ours.
- **4.7 Moving foliage, with motion vectors.** Leaves, grass and plants sway in the raster and in the traced scene identically (same vertex function, one source),
  their shadows and reflections move; refit cost measured (BLAS refit or rebuild for foliage only, under the 2.4 scratch caps). Go: foliage motion vector error test;
  cost in forest within the envelope; the foliage alpha/depth mismatch (BACKLOG) re-measured.
  **Done 2026-12-21** (`foliage.md`): sway setting Off/32/48/96; in the forest +0.9 ms at 48, +1.6 ms at 96, nothing when off; motion checked by reprojection.

## Toggles to ask when each step lands (CLAUDE.md)
Water/glass layer cap and quality, shimmer (debug), upscaler choice and quality mode, exposure mode and compensation, foliage sway strength: for each, debug flag
vs Halcyon graphics option vs world setting. Presets get their first Lighting entries at 4.5.

## Done (M4)
A noisy but correctly upscaled frame with every denoiser input verified (roadmap); water and glass reference images of the 4.0 scenes; budgets met or the gap named;
validation 0 on `water`, `underground`, window room; docs and CODEMAP updated; `VERSION-1.md` unchanged.

## Open questions
None: answered 2026-12-19 (cap 4 as a configurable constant; underwater in 4.1 with a 4.1b split; 4.7 stays last).
