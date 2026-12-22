# Halcyon documentation

A Vulkan renderer for Minecraft 1.21.1, built on VulkanMod, with hardware ray traced lighting (ray queries in compute).
Today: path traced sun, sky, block light, water, glass and foliage, FSR upscaling (behind `-PhalcyonAccel -PhalcyonPrimary`, view `shaded`); with our own denoiser behind a swappable interface. Scope: `VERSION-1.md`. Order of work: `ROADMAP.md`. Choices made: `DECISIONS.md`.

| Category | Doc | State |
|---|---|---|
| Base (the fork, our edits to it, running it) | `base/README.md` | M0 |
| Profiler and test bench | `profiler/README.md` | M1 |
| Upload order and frame pacing | `base/uploads.md` | round 4 |
| Path tracer, materials, water, foliage, exposure, upscaler | `plans/M3/README.md`, `plans/M4/README.md`, contract `plans/M4/contract.md` | M4 closed |
| Optimisation rounds | `plans/M4/optimise.md`, `optimise-round3.md`, `optimise-round4.md` | |
| Denoiser (swappable), how to add another | `plans/M5/denoiser.md` | done: 5.2 to 5.4 |
