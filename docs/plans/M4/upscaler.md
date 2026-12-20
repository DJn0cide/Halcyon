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
| DLSS (later) | NVIDIA runtime | same interface, not now |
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

## Open before 4.5b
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
