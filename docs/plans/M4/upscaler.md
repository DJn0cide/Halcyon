# M4 step 4.5: upscalers behind an interface (draft 2026-12-21)

Contract: `contract.md` (internal-size targets, jitter, motion). Jitter and motion: `motion.md`. Decisions below are the user's of 2026-12-21.

## Decision: FSR through AMD's runtime, supplied by the player
- Halcyon **never contains, downloads or ships** AMD's binaries. The player puts the FidelityFX runtime (SDK 2.4 or later, the Vulkan build) in a folder (`<game dir>/halcyon/fsr/`, name checked against
  the real files); Halcyon loads it at start. No file found: the upscaler list shows the other choices and the tooltip says where the folder is and names AMD's official release page.
- Why: AMD's licence (custom, not the MIT of the samples) allows redistribution in binary form only, without reverse engineering; shipping nothing avoids the question. Not selling the mod does not change that:
  the licence is about redistribution, so the rule is simply that we distribute none. Re-read AMD's licence text before any release that points at the files. Recorded in `third_party/LICENSES.md`.
- One loader covers everything in the runtime: FSR 4.1 ML upscaling, FSR 3.1.6 upscaling (any GPU, no ML), and the frame generation variants later. Vulkan is "provided by the SDK DLLs" (AMD's words), so the
  integration is through the FFX API (create/configure/query/dispatch with chained descriptors).

## Choices (settings: "Upscaler" and "Quality")
| Upscaler | Needs | Notes |
|---|---|---|
| Off (native) | nothing | G-buffer at display size |
| Bilinear (internal, dev/fallback) | nothing | runs the pipeline with no runtime; also the reference of what the others should beat |
| FSR 3.1 | runtime found | analytic, any ray-tracing GPU; the default fallback |
| FSR 4.1 ML | runtime found and the runtime's query says the GPU runs it | RX 6000+ INT8 and RX 9000 per AMD; NVIDIA: whatever the query says (never a GPU name list; greyed with the reason) |
| DLSS 4.5 | NVIDIA's runtime found and it takes the card | `dlss.md`; untested on a real card |
Quality: Native, Quality (1.5x per axis), Balanced (1.7x), Performance (2.0x), Ultra Performance (3.0x); the render size is display / factor. Jitter phases follow AMD's rule from the factor.

## Interface (small, so a third upscaler is a class)
`Upscaler`: `capabilities()` (supported qualities, needs depth/motion/exposure/reactive), `create(renderW, renderH, displayW, displayH)`, `dispatch(cmd, Inputs)`, `destroy()`.
`Inputs`: colour (linear HDR, render size), depth (the G-buffer's hitT converted to the form the runtime asks for, or the raster depth copy), motion (RG16F, uv units: converted to pixels if asked),
jitter (`F.jitter`), exposure (optional, 4.6), reactive mask (none at first), frame time, reset flag (camera cut, world change, resolution change).
Output: display size colour image, then tonemapping (4.6) and the swapchain blit. Inputs are **before** tonemapping, per AMD's guidance; this is why 4.6 follows.

## Steps
- **4.5a Interface, internal size, bilinear, settings.** Render targets at the internal size while the swapchain stays at the display size; jitter on automatically when an upscaler other than Off is chosen;
  `Bilinear` and `Off`; Upscaler and Quality entries in the Halcyon settings (greyed with reasons from the capability query); the pipeline runs end to end. Needs no AMD file.
  Go: 1707x960 render, 2560x1440 output, jitter and motion in place, validation 0, frame cost of the bilinear pass.
- **4.5b Runtime loader and FSR 3.1.** Load the runtime through LWJGL's library/call utilities (Java 21: no stable foreign-function API; LWJGL `JNI` calls on function pointers, structs written by hand from the
  SDK headers: needs the user's SDK copy for the exact layouts), create/dispatch the upscaler context on our Vulkan device and queue, shared resources for inputs/outputs.
  Go: FSR 3.1 Quality output correctly sized and stable on the noisy frame; validation 0; frame cost.
- **4.5c FSR 4.1 ML.** Same loader, different version id; capability gating; quality and cost compared with 3.1 on the 4.0 scenes (thin refractive edges: `modDiffuse`/`modSpecular` precision, colour fringes).
  Go: runs on the dev card (RX 9070 XT), greyed elsewhere with the right reason, cost measured.

## 4.5a: done (2026-12-21)
What exists: `UpscaleQuality` (factors 1.0/1.5/1.7/2.0/3.0, 1440p Quality = 1707x960), `Upscaler` (interface: name, jitter phases, record, close), `UpscalePass`
(state `kind`/`quality`, images, bilinear implementation, tonemap, shutdown), `ComputeStage` (sampled in, storage out), shaders `upscale_bilinear.comp`, `tonemap.comp`,
`tonemap.glsl` (the curve, shared with `shade.comp`), settings page **Picture** (was Upscaling) (Upscaler, Quality). Dev defaults: `-PhalcyonUpscaler=bilinear`, `-PhalcyonQuality=balanced`.
- **Flow with an upscaler on:** primary and shade passes run at the render size; the shade pass `#define UPSCALE` build writes linear HDR (RGBA16F) into binding 12 instead of the 8 bit
  debug image; bilinear (spatial, display size) -> tonemap (ACES for now, 4.6 replaces it) -> RGBA8 picture -> blit to the swapchain. The raster runs at the display size: its depth
  copy stays display sized and `primary.comp` scales the pixel when it compares (so the depth-match counters still mean the same thing). Off changes nothing.
- **Only the shaded view is upscaled.** Other debug views, reference and the signal views are blitted from the render size to the display size as they are. The signal build
  (`-PhalcyonSignals`) does not combine with the upscale build (shade variants would multiply): with signals on the upscaler is skipped.
- **Jitter:** an upscaler decides (`jitterPhases`): bilinear returns 0, so no jitter; FSR will ask for 8 x (display/render)^2. `-PhalcyonJitter` still forces it.
- **Reset flag:** set when the render or display size changes (history is dropped); bilinear ignores it.
- **Measured (forest `m4-cost-f`, 2560x1440 window, shaded, one run each, validation 0 on both):**
  | | frame avg | frame 1% low | shade pass | primary pass | upscale + tonemap |
  |---|---|---|---|---|---|
  | Off (2560x1440) | 8.67 ms | 17.1 ms | 6.61 ms | 8.25 ms | n/a |
  | Bilinear, Quality (1707x960) | 4.80 ms | 9.1 ms | 3.37 ms | 4.31 ms | 0.14 ms |
  Mean picture colour of the two within 1.5/255 per channel. The upscale + tonemap is Negligible; the saving is the rays. (The 1% lows are single-run values.)
- **Not tested (light test on purpose):** other scenes, FSR-style quality steps other than Quality, resize while running, Native with an upscaler on, the settings page in the game
  (the page builds and is registered; a click-through is part of the milestone closeout), three-run spreads.
- **Toggle question:** the two settings are the toggle (the user asked for them); the dev flags only set their defaults.

## 4.5b: done (2026-12-21): the runtime loader and FSR 3.1
What exists: `FfxRuntime` (loads the player's files, five exported C functions called through LWJGL `JNI.callPPI/PPPI`), `FsrUpscaler` (context per size, struct layouts of
the SDK 2.4 headers written by hand, provider chosen by name from the runtime's own version list: 4.1.2, 3.1.6 and 2.3.4 are offered by this runtime), `upscale_depth.comp`
(hitT -> projective depth at the jittered sample, render size, for FSR), settings choice **FSR 3.1** (offered only when the runtime and the device features are there).
- **Files:** `amd_fidelityfx_loader_vk.dll` and `amd_fidelityfx_upscaler_vk.dll` from AMD's SDK 2.4 (`Kits/FidelityFX/signedbin`) in `<game dir>/halcyon/fsr/`; dev override
  `-PhalcyonFsrDir=<folder>`. Both folders are in `.gitignore` (the SDK copy in the repo root too): nothing of AMD's is ever committed, bundled or downloaded.
- **Device features FSR's shaders declare** (found from the validation layer, not from a doc): `shaderInt16` and `VK_KHR_compute_shader_derivatives` (`computeDerivativeGroupLinear`).
  `RtSupport` probes them with the ray tracing ones and `DeviceManager` enables them when present (`RtSupport.fsrFeatures()`); without them FSR is not offered and says why.
- **Inputs:** colour linear HDR RGBA16F (flag HDR), depth R32F projective [0,1] (not inverted, finite far; near/far from the matrix), motion RG16F in uv units scaled by the render size
  (previous - current, as FSR wants), jitter in pixels as MINUS our sample offset (see the moving-camera check below), auto exposure until 4.6, frame time in ms, reset on size change. States: inputs GENERIC_READ and output
  UNORDERED_ACCESS, both GENERAL in Vulkan, so our images never leave GENERAL.
- **Gotchas:** (1) `FfxApiDimensions2D` is 4-byte aligned: in `ffxCreateContextDescUpscale` the sizes sit at 20/24/28/32, not 24+ (wrong offsets gave zero-size images inside the runtime);
  (2) `vkGetDeviceProcAddr` comes from the Vulkan library via `VK.getFunctionProvider()`; (3) a failed context or dispatch switches to Bilinear with a console line, never a crash.
- **Measured (forest, 2560x1440, shaded, Quality 1707x960, static camera, one run, jitter on):** frame avg 5.31 ms (bilinear 4.85), 1% low 9.8 ms, upscale + depth + tonemap 0.58 ms
  (bilinear 0.14-0.19), so FSR 3.1 itself is about 0.4 ms. The picture is cleaner than bilinear (foliage noise is accumulated away), no visible ghosting on the static scene.
- **Validation:** 0 messages from our code. The layer reports 10 (its duplicate limit) from inside AMD's runtime: its internal images (`rw_spd_mip*`, `rw_dilated_motion_vectors`,
  `rw_farthest_depth`, `rw_current_luma`) are accessed with a format that differs from the view's. Not ours to fix; `tools/captures.py --validate` prints them apart ("inside AMD's FSR runtime").
- **Not tested (light test on purpose):** a moving camera or entities (motion vector sign and scale are from the docs, checked only by the static picture), jitter sign by a motion test,
  other scenes, the FSR 4.1 provider (4.5c), resize while running, NVIDIA or older AMD cards (untested here), the settings page in the game.

### Moving-camera check (2026-12-21, done before 4.5c)
Bench: `shotYawPerFrame` / `shotMovePerFrame` in a scene move the camera deterministically while the shot settles (pose = start + frame x rate, no interpolation), so every run photographs the
same pose. Scene `m4-move-f` (forest, 0.4 deg/frame yaw, 0.04 block/frame strafe, shot at frame 120). Metric: mean absolute difference to the native (Off) frame after an 8x box blur, plus crops.
- **Motion sign and scale: right.** FSR 3.1 as shipped 9.0 (average of the three channels); motion sign flipped 13.6 (much worse); bilinear 8.6. The crops show no trails or doubled silhouettes.
- **Jitter sign: it was WRONG in the first 4.5b commit** (passed our sample shift as is). The SDK sample adds the offset to the projection (shifts the content) and passes `jitterOffset = -jitter`; our
  jitter moves the sample, which shifts the content the other way, so the value to pass is minus ours. Flipped: moving metric 8.4 (better than 9.0), static crops visibly sharper (leaf and trunk edges,
  texture pattern), static edge statistics are ambiguous (noise and sharpness mix) so the crop is the evidence. Now the default (`JITTER_SIGN = -1`), switchable for experiments.
- **Settings page smoke check:** the Upscaling page opens (scene `settings`), Upscaler shows three positions (Off, Bilinear, FSR 3.1: offered because the runtime and the device features are there), Quality five. Tooltips and the greyed-out/absent FSR case (no runtime) were not looked at.
- **After the fix (static forest, default sign):** frame avg 5.35 ms, 1% low 10.1 ms, upscale + depth + tonemap 0.60 ms, validation 0 ours (+10 inside AMD's runtime).
- **Honest limits:** one scene, one speed, no entities or hand or glass in motion, 1 run each; the 8x-blur metric cannot see sub-pixel errors, the jitter call rests on the SDK sample and a crop.

## 4.5c: done (2026-12-21): FSR 4.1 ML
- **Kind "FSR 4.1 ML"** = `FsrUpscaler(true)`: same struct layouts, depth conversion, motion and jitter as 3.1; only the provider id differs (4.1.2 in this runtime's list). Offered only when the runtime
  loads, the device has the features below, AND a real context can be created once (`FsrUpscaler.probe`, never a card-name list); otherwise the Upscaler list omits it and the tooltip says why.
- **Device features the ML shaders declare** (found via validation, probed in `RtSupport`, enabled in `DeviceManager` only when all are present): `VK_KHR_cooperative_matrix`, `VK_EXT_shader_float8` (+ float8
  cooperative matrix; hand-written struct, sType 1000567000, no LWJGL class), `VK_EXT_subgroup_size_control` (+ full subgroups), 16-bit storage buffers, `shaderFloat16`, `shaderInt8`, partially bound
  descriptors, Vulkan memory model (+ device scope), variable pointers, `shaderStorageImageWriteWithoutFormat`. The instance now asks for API 1.3 when the loader has it (the ML shaders are SPIR-V 1.6;
  nothing else of 1.3 is used).
- **Exposure bias (the real finding).** With the runtime's auto exposure (about 4 in the forest) FSR 4.1 crushed shadows against a converged reference of the same pose (bands of reference luma 12/37/91/148 came
  out 2/15/54/129; mean luma 85 vs 103). FSR 3.1 stays within 10 to 20 percent (8/30/81/147). Sweep of a fixed exposure (1x1 R32F texture), 16x-blurred mean error vs the reference: auto 18.4, 4: 18.2,
  1: 14.7, 0.3: 10.9, 0.18: 9.3, 0.1: 7.5, 0.04: 5.5, 0.012: 4.3 (FSR 3.1: 6.0). Likely cause: the model accumulates in a tone-compressed domain, which biases noisy 1 spp frames downward; the lower the exposure,
  the closer to linear. Detail (mean gradient in foliage) also rises with lower exposure (18 auto, 26 at 0.012, FSR 3.1 26.5). Until 4.6 ML used a fixed 0.012; since 4.6 it gets the tone mapper's measured
  exposure times 0.012 (`exposure.md`, re-swept). Dev override `-PhalcyonFsrExposure=auto|<number>` (either provider).
- **Results** (forest Quality 1707x960, static, one run each): bilinear 4.85 ms avg / 9.2 low / 0.18 upscale; FSR 3.1 5.32 / 9.8 / 0.59; **FSR 4.1 ML 5.63 / 10.3 / 0.96**. Moving sweep (`m4-move-f`, 8x blur error vs native;
  lower is closer): bilinear 8.6, FSR 3.1 8.5, FSR 4.1 with 0.04 exposure 5.5 (auto exposure 12.2 because of the crushed shadows). Underwater (two views, reference luma 62/100): bilinear 52/94, FSR 3.1 51/94, FSR 4.1 52/94.
- **Validation:** ours 0 with FSR 4.1 (the exposure texture is freed at shutdown). 41 messages come from inside AMD's runtime and are counted apart by `tools/captures.py` (NVIDIA-path shader variants that this card
  cannot create, internal image formats). If the runtime is missing the choice falls back to Bilinear with a console line naming the files and the folder (checked with an empty folder).
- **Not tested:** fast sweeps and entities/glass in motion, other resolutions and quality levels, NVIDIA/older AMD cards, the exposure choice at night and in very bright scenes (the night scene is almost black, so it
  says nothing), the tooltip text of the missing-runtime state in the game (the console line was checked).

## Open before 4.5b (kept for the record)
- The user's SDK 2.4 folder (headers + runtime files) so layouts and file names are copied from the real thing, not from memory.
- Hardware range per AMD's own pages is stated inconsistently (6000+ INT8 vs 7000/9000): the runtime's own query decides at run time.
- NVIDIA/older cards: FSR 3.1 only, untested on this dev machine (report as untested).

## Frame generation (not part of M4)
Wanted as a third setting with the same shape (none, FSR 3 FG, FSR 4.1 ML FG; DLSS FG later). Not started; assessment in `BACKLOG.md` and here so the 4.5 interface does not block it:
- It replaces the swapchain (AMD's frame-generation swapchain for Vulkan) and dispatches during present: VulkanMod owns the swapchain and our debug blit writes onto it, so this is an intrusive change to the base.
- It wants the scene without the HUD plus the finished frame, or the UI drawn into a separate surface (the game draws the GUI after the world: the split has to be made).
- VSync off and a variable refresh window are required; it adds latency; it needs the depth, motion and jitter we already produce, plus the frame time and a reset flag.
- It is an opt-in smoothness feature and is never counted in the 60 fps target (that is the real, rendered frame rate).
- Placement: needs the user's call (inside version 1 = its own milestone after M5, or after version 1). Interface sketch: `FrameGenerator` with `capabilities()`, `attach(swapchain)`, `present(...)`, gated like the upscaler.
