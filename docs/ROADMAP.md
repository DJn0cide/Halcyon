# Halcyon rebuild: base roadmap (M0 + M1 go first; review the rest after M1)

Each milestone ends merged into `main`, documented and measured. Each gets its own detailed plan before code.

## M0 Foundation
- 0.1 Repo, licence files, docs tree, `.gitignore`.
- 0.2 Import VulkanMod `0.5.5` (MC 1.21.1); build with our toolchain.
- 0.3 Run it in a Geoforge world with the mod suite; list what breaks and fix blockers.
- Done: the suite plays on Vulkan, raster only.
- Open: `0.6.7+1.21.1` is released as a jar, but its source was not found in the public branches or tags.
  Ask upstream; move to it if the source turns up early.

## M1 Profiler and test bench
- 1.1 GPU time per pass, CPU time per step, average and 1% low, written to JSON.
- 1.2 Saved scenes; freeze time, weather and animations; one command runs a scene and writes the result.
- Detail: `M0-M1-plan.md`. No screenshots here; captures and image comparison move to M3.
- Done: two runs of the same scene agree within a margin we measure and write down. Raster baseline recorded.

## M2 Settings screen and the world on the GPU
- 2.0 Settings screen: Halcyon button, category sub-pages, preset selector, tooltips with performance level, greying
  out by hardware support (rules in `../CLAUDE.md`). Empty categories stay hidden; later milestones add their settings.
- 2.1 Ray query support and checks. 2.2 Acceleration structures for chunk sections. 2.3 Entities and block entities.
- 2.4 Debug views (normals, albedo, material).
- Designed so far terrain can be added later.
- Done: traced primary rays match the raster image; build and update cost measured.

## M3 Path tracer and reference
- 3.1 Sun, sky, block light. 3.2 Bounces and a first material model. 3.3 Reference mode (accumulation).
- 3.4 White furnace, Cornell box and test rooms. 3.5 Captures and image comparison (check the metric's licence).
- Done: reference images of every scene; furnace test passes.

## M4 Real-time inputs
- 4.1 Material and G-buffer contract (LabPBR fields reserved). 4.2 Motion vectors and jitter.
- 4.3 Separate diffuse, specular and sun signals. 4.4 Upscaler behind an interface (FSR; check redistribution).
- Done: a noisy but correctly upscaled frame, with every denoiser input verified.

## M5 Denoiser (branch from `main`)
- Our own, vendor agnostic. Start from the findings in the old `docs/DENOISER_OVERHAUL.md` and `TRACER_AUDIT.md`.
- 5.1 Temporal. 5.2 Spatial. 5.3 Specular. 5.4 Sun shadows.
- Done: within budget and an agreed error against the reference. This completes the base.

## After the base (order to be decided)
Far terrain (LOD), PBR materials, water, sky and volumetrics, ReSTIR, post, Nether and End.
