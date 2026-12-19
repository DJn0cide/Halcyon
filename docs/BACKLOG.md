# Backlog
Parked ideas, one line each (date, idea). Reviewed between milestones only (`../CLAUDE.md`, Scope control).

| Date | Idea |
|---|---|
| 2026-12-19 | Entities culled by the camera (behind you, off screen) are not in the ray tracing scene: reflections, shadows and bounce light miss them. Fix in M3/M4: draw or capture all entities in range, not only the visible ones |
| 2026-12-19 | Entity shading data (texture, colour, normal, light) is not captured, only positions; M3 needs it for hits on entities (secondary rays): bindless textures or a per-draw material table |
| 2026-12-19 | Entity motion vectors need per-entity previous transforms; draws arrive batched per render type, so identity is lost. Hook `EntityRenderDispatcher.render` to tag vertex ranges (M4). Today only the previous frame's positions are kept, valid when the vertex count matches |
| 2026-12-19 | Glowing entities draw twice (outline pass) and are skipped by shader name; particles are not in the scene (reserved mask) |
| 2026-12-19 | Mesh caching with the chunk (saved structures or meshes) is parked: no evidence rebuilding is slow enough to matter (see 2.2 discussion) |
