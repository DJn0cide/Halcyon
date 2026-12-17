# Decisions
| Date | Choice | Reason |
|---|---|---|
| 2026-12-17 | Fork VulkanMod, not Radiance or from scratch | we can change anything; known base |
| 2026-12-17 | Stay on Minecraft 1.21.1 | most mods, backports |
| 2026-12-17 | Start from upstream tag 0.5.5 | newest public source for 1.21.1 |
| 2026-12-17 | No screenshots in M1 | it measures plain Minecraft rendering |
| 2026-12-17 | Far terrain data from a separate mod (Farfield); Halcyon draws it | one job per mod |
| 2026-12-17 | Water is a volume: path length inside it, not depth | columns and side light must look right |
| 2026-12-17 | No ReSTIR, denoiser or history in the base tracer | pure, measurable foundation |
| 2026-12-17 | No ray tracing hardware: warning, then plain raster | do not refuse to start |
| 2026-12-17 | Particles drawn by the game; lights, shadows, reflections each Off/16/32 blocks | cheap, bounded |
