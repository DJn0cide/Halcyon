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
| 2026-12-19 | (done) The primary pass has its own GPU span in `accelLive.primary` (`gpuMsPerFrame`); the profiler GPU total still leaves it out |
| 2026-12-19 | Alpha test is 0.6 ms of the 1.5 ms primary pass in the forest. Ideas: slimmer candidate fetch (uv + material only), per-section flag for cutout geometry that is mostly solid, opaque far leaves only together with the raster doing the same (LOD) |
| 2026-12-19 | Settings screen: tooltip on hover not photographed; `water` and `underground` validation re-run after 2.7; WaterVolumeCheck hook in BuildTask still branched over (six locals); a bench scene could hover options for tooltip checks |
| 2026-12-19 | Far tiles (M6 plan, before `FarAccel` is built): far BLAS merge boundaries must match Farfield's tile invalidation (one edit must not rebuild a huge joined structure, as with the 40,000-triangle cap today); tile data carries bounds, mask flags and an edit key; level chosen by screen-space error, with explicit seam/skirt rules and foliage/water/glass transition rules (error selection stops popping, not cracks) |
| 2026-12-19 | If far tiles push TLAS instance count or build time over budget (M7 numbers decide): spike `vkCmdBuildAccelerationStructuresIndirectKHR` (`accelerationStructureIndirectBuild`) on both vendors, then a GPU-written instance list. Not needed today: TLAS rebuilds only on change or rebase, AS work under 1 ms |
| 2026-12-19 | Radiance cache for bounce and mirror hits (own design, hash grid; old `Halcyon/docs/RADIANCE_CACHE_PLAN.md` is the starting point): candidate once M3 bounce cost is measured; otherwise stays after version 1 with ReSTIR. Block and lamp edits make cells stale: needs a reset rule |
| 2026-12-19 | Adaptive sampling (sky early-out, variance gating, half-res GI): decide in M3/M5 once bounce cost is measured |
| 2026-12-19 | Entity shading data is positions only (no texture, colour, normal, light): secondary rays hitting mobs and held items in M3 need a clean fallback or an exclusion until material capture is wired |
| 2026-12-19 | Visibility ray at a low sun costs +0.66 ms in the forest (native 1440p, gate 0.5): measure at the FSR internal resolution; levers: half rate shadow rays, opacity micromaps (query `VK_EXT_opacity_micromap` on the dev card), shadow rays from the raster's depth only for visible pixels |
| 2026-12-19 | Sky/bounce ray costs 1.8 ms in the forest at native 1440p (3.1): random directions do not trace coherently; candidates: shading at the upscaler's internal resolution, sorting or binning rays by direction, a shorter ray length, splitting sun and bounce shading rates |
| 2026-12-19 | Pixel jitter for the primary rays (reference anti-aliasing, and the upscaler in M4) |
| 2026-12-19 | Aerial perspective table (Hillaire froxel volume) belongs with far terrain in M7; at 200 blocks the scaled atmosphere gives ~2% haze |
| 2026-12-19 | Sky check against an independent reference (Blender sky texture, multiple scattering) in 3.5/3.6; moon phase shape; below-horizon stand-in (0.35 x horizon haze) until far terrain |
| 2026-12-19 | User saw untextured mobs and blocks in the lit views: mobs, held items and block entities are positions-only until entity material capture (M4); which blocks are untextured is open - ask for a position |
| 2026-12-19 | Block lights: a light grid (lights near each hit instead of near the camera), lights of entities (burning mobs, held torches) and particles, emission colour from the texture instead of the block name |
| 2026-12-19 | Bounces: sky seen from the bounce vertex (second bounce) is missing, about 1% in open scenes, more under canopies; measure in 3.5 and add an ambient term or a second sky ray if needed |
| 2026-12-19 | Bounces: specular highlights of block lights, LabPBR textures (atlas `_s`/`_n` layers; the user has a vanilla PBR pack for tests), glass and water in secondary rays (M4) |
| 2026-12-19 | Bounce cost levers, measured and ready: bounce rays stop at 48 blocks (-0.57 ms native), leaves opaque beyond 10 blocks for bounce rays (-0.55), no block light at the hit (-0.18); decide with the denoiser in M5 |
| 2026-12-19 | **Goal: no limit on light distance or shadow distance.** Replace the camera-nearest 64 list by a light structure indexed near the shaded point (grid / hash of clusters, many-light sampling with flat cost), no scan radius, no ray length cap for lights |
| 2026-12-19 | Furnace residual in the forest: mean 0.976, 1% low 0.706 (reflections that go below the surface end the path, leaf cavities); +1-2% over in the open box (fit error of the split-sum). Look again if the reference shows dark spots |
| 2026-12-19 | Reference water view: surface animates between runs (MAE 3.5 floor); freeze water or accumulate against a fixed `waterSurface` time when M4 compares water |
| 2026-12-19 | Screenshot readback raises 3 validation messages per photograph (swapchain image lacks TRANSFER_SRC usage in `Screenshots.java` path); harmless, filtered in `captures.py --validate`; fix when the swapchain is touched |
