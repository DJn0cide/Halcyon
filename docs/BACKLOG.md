# Backlog
Parked ideas, one line each (date, idea). Reviewed between milestones only (`../CLAUDE.md`, Scope control).

| Date | Idea |
|---|---|
| 2026-12-19 | Entities culled by the camera (behind you, off screen) are not in the ray tracing scene: reflections, shadows and bounce light miss them. Fix in M3/M4: draw or capture all entities in range, not only the visible ones |
| 2026-12-19 | Entity shading data (texture, colour, normal, light) is not captured, only positions; M3 needs it for hits on entities (secondary rays): bindless textures or a per-draw material table |
| 2026-12-19 | Entity motion vectors need per-entity previous transforms; draws arrive batched per render type, so identity is lost. Hook `EntityRenderDispatcher.render` to tag vertex ranges (M4). Today only the previous frame's positions are kept, valid when the vertex count matches |
| 2026-12-19 | Glowing entities draw twice (outline pass) and are skipped by shader name; particles are not in the scene (reserved mask) |
| 2026-12-19 | Mesh caching with the chunk (saved structures or meshes) is parked: no evidence rebuilding is slow enough to matter (see 2.2 discussion) |
| 2026-12-19 | Foliage depth mismatch (forest 1.0%, village 1.4% of pixels, target 0.5%): texel-level, ray hits a leaf or plant texel the raster discards or the reverse; thresholds and mip bias do not explain it. Next: dump the ray and raster alpha for one pixel, check vertex alpha and the per-layer AlphaCutout uniform (0.1 / 0.5) |
| 2026-12-19 | Primary pass costs 0.5 ms (open) to 1.7 ms (forest) on the GPU at 1440p; leaves in the any-hit loop dominate. Ideas: skip the behind ray unless the first hit is water or glass, ordered or tiled dispatch for ray coherence, alpha bitmask per atlas texel |
| 2026-12-19 | `entities` scene: 6.6% of entity pixels are ray only (raster has no depth there): check what the game draws after the depth copy or without depth write |
| 2026-12-19 | Cliff, ravine, ocean scenes need Geoforge coordinates (a `/locate`-style command or a fixed seed list) before the 2.2b cut can be called permanent |
| 2026-12-19 | The profiler's GPU total leaves out the primary pass (recorded after the end stamp): give it its own timer so GPU cost is read from `gpuMs`, not inferred from frame time |
