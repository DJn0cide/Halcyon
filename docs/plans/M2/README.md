# M2: the world on the GPU, then the settings screen

Goal: everything the tracer will need is in ray tracing structures and visible in debug views, measured, with room
for water, sky, far terrain and particles. No lighting yet. Contracts: `design.md`.

## Branch `world-on-gpu`
| Step | Work | Done when |
|---|---|---|
| 2.0 | Fix the 3 upstream validation messages (`../../base/README.md`). Re-baseline at render distance 12. Update `CLAUDE.md`: far terrain comes from Farfield; drop the Geoforge API copy | clean log, new baseline |
| 2.1 | Ray query extensions, checks, buffer flags for chunk vertices. No RT hardware: warning, plain raster | runs on the 9070 XT; fallback forced once with a dev flag |
| 2.2 | Build chunk meshes for every section within render distance, not only those in view or reachable by sight | **go/no-go**, see below |
| 2.2b | Below-surface cut beyond 8 chunks (below) | open scene: at least 80 MB less geometry, no surface section lost, edit and path scenes within noise |
| 2.3 | Material table (with fields reserved for translucency and scattering) and material word in vertices (table index plus 16 spare bits); no baked AO or face shade when tracing; no flipped water faces | volume test below passes |
| 2.4 | Scene interface (foliage quads kept in their own range, so M4 can move them); chunk BLAS (compacted), TLAS, per-frame build budget; a fake far tile through the interface | **go/no-go**, see below |
| 2.5 | Entities, block entities, held item (capture at draw, previous positions kept for motion) | suite mobs match raster |
| 2.6 | G-buffer pass, debug views, depth match number in the bench JSON; overlay hook for particles, text, outlines | criteria below |

## 2.2b: below-surface cut (added 2026-12-18)
- Affects only the off-view builder. A section is skipped if it is beyond 8 chunks **and** wholly below the ground
  **and** the camera is above ground. Whatever the camera has seen is built as before, at any distance.
- Ground: the lowest of a column and its 8 neighbours, minus a margin, so cliffs and overhangs keep their walls.
  The client only gets `WORLD_SURFACE` and `MOTION_BLOCKING` (checked on 1.21.1), and both stop at water: the seabed
  must be found by walking down through water (and leaves) from `WORLD_SURFACE`, cached per chunk.
- Camera underground (below its own column's ground): the cut is off. A little hysteresis at cave mouths.
- Never-seen sections that the cut would skip are freed beyond 10 chunks, or walking would pile them up again.
  Area buffers do not shrink when sections are freed. Log, while walking away from caves: bytes freed, geometry
  used and reserved, memory blocks held by the allocator, and the driver's figure for the process
  (`VK_EXT_memory_budget`; `vramMB` today only counts our own buffers). Reserved must level off (holes reused).
- Dev flag `-Dhalcyon.rt.caveCut=<chunks>`, 0 = off, default 8. No player setting.
- Provisional until 2.6: only debug views can show holes. Then check the cliff, overhang, ravine, ocean and
  underground scenes before keeping it: seabeds and ravine walls intact, water volumes still closed.
- M3's reference images are made with the cut off, so the reference never shares its holes.

Result (2026-12-18): geometry -110 to -116 MB in open, forest and village; no surface section lost; path and edit
scenes within noise; validation clean while freeing. Memory levels off walking away (`debug/world-on-gpu/profile.md`).

Result 2.3 (2026-12-18): water volume test passes: 5,616 plain columns (depth 0.89, 1.89, 2.89, 3.89), worst error
0.0022; stairs, slab, waterlogged stairs and slab within 0.002. Geometry +55 to +60 MB (+24%, the 4 bytes), frame times
unchanged. AO and face shade gone in the AO-off screenshots. Validation clean.

## Branch `settings-screen` (after `world-on-gpu` is merged)
2.7 Halcyon button, category sub-pages, preset selector, tooltips, greying out (`CLAUDE.md`). At the end of M2 it
holds only the Debug page; empty categories stay hidden. M1's baseline must not move.

## Scenes and measurements
- Existing four, plus `edit` and `edit-flight` (done), `cliff`, `ravine`, `ocean`, `underground` (2.2b), `water` (column, glass stack, underwater) and
  `far-tile`. Village and the others are checked once in a debug view so each frames what its name says.
- New in the JSON: BLAS/TLAS build ms (CPU and GPU), sections meshed, AS memory, depth mismatch %.
- 2.4 splits AS memory and BLAS count by census group (surface, cave, sealed), against vertex bytes, to show whether
  small structures carry a fixed cost. If they do: merge small sections into shared structures.
- Screenshots only for 2.3 (AO off) and 2.6 (debug views against raster).

## Go/no-go (working values, agreed at each step, not promises)
| After | Continue if | Otherwise |
|---|---|---|
| 2.2 | frame average and worst frame within noise of the baseline once settled; VRAM growth under 1 GB | smaller RT radius, or mesh hidden sections at low priority |
| 2.4 | AS work averages under 1 ms; moving path worst frame not above baseline; trace of primary rays under 2 ms at 1440p; video memory growth at distance 12 under 1 GB | tune budget, merge sections, compare TLAS build flags |

## Done (M2)
- Depth mismatch under 0.5% of pixels in static scenes (differences listed and explained).
- Water volumes are closed: a test ray through N water blocks measures N blocks within 0.01.
- Validation clean, budgets met, docs and CODEMAP updated, `after` recorded, suite tested.

## Main risks
- 2.2: meshing hidden sections costs CPU time and video memory; unmeasured.
- 2.5: modded entities draw in their own ways.
- 2.3: water against stairs or waterlogged blocks may leave gaps in the volume.

## Toggles
Debug views (Debug page). Ray traced distance follows render distance: no second setting. Dev flags only otherwise (off-view builder, cave cut).
