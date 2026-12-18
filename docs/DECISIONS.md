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
| 2026-12-17 | Version 1 scope fixed (`VERSION-1.md`) | finish one playable renderer before extras |
| 2026-12-17 | Planet curve always on in Geoforge worlds, no setting | Farfield is built for it |
| 2026-12-17 | No Geoforge: no far terrain, flat world | Farfield needs Geoforge's API |
| 2026-12-17 | Farfield is built at M6, not in parallel | one milestone at a time |
| 2026-12-17 | M6 is Farfield's whole singleplayer pipeline (F0 to F4); F5, F6 after version 1 | finish it once |
| 2026-12-17 | Particle lights, shadows, reflections are after version 1 | scope |
| 2026-12-18 | Beyond 8 chunks, unseen below-ground sections are not built while above ground (provisional until 2.6) | 33% of geometry at distance 12; a runtime flood fill costs too much |
| 2026-12-18 | Step 2.2b added to the frozen M2 plan without removing anything | user accepted the exception: the memory budget needs it |
| 2026-12-18 | Material table rows are deduplicated materials, not one per block state; the vertex stores the row | 16 bits hold it however many states a modpack adds |
| 2026-12-18 | TLAS in world space rebased on a 1,024-block grid; two BLAS per section; AS memory gated on steady state, in-flight capped | camera-relative TLAS rebuilds every frame; builds must not look like leaks |
| 2026-12-18 | Baked AO, face shade and flipped water faces are off exactly when ray tracing is on | debug flag `-PhalcyonBakedShading` brings them back to compare; no player option |
| 2026-12-18 | Small BLAS (<= 3,000 triangles) of one chunk column, kind and census group are joined (cap 40,000 triangles); two kinds per section stays | G0: 8,489 -> 1,663 structures, steady -27 MB, TLAS 2.7 -> 0.5 MB; an edit rebuilds the joined structure; `-PhalcyonAccelMerge=<n>` (debug) to compare |
| 2026-12-18 | TraceProbe checks the scene against the game itself (outline ray cast, column scan for water), reporting GPU-only hits, game-only hits, wrong distances and both-miss separately | a wrong offset transform must not hide as a normal miss |
