# M2: the world on the GPU, then the settings screen

Goal: everything the tracer will need is in ray tracing structures and visible in debug views, measured, with room
for water, sky, far terrain and particles. No lighting yet. Contracts: `design.md`.

## Branch `world-on-gpu`
| Step | Work | Done when |
|---|---|---|
| 2.0 | Fix the 3 upstream validation messages (`../../base/README.md`). Re-baseline at render distance 12. Update `CLAUDE.md`: far terrain comes from Farfield; drop the Geoforge API copy | clean log, new baseline |
| 2.1 | Ray query extensions, checks, buffer flags for chunk vertices. No RT hardware: warning, plain raster | runs on the 9070 XT; fallback forced once with a dev flag |
| 2.2 | Build chunk meshes for every section within render distance, not only those in view or reachable by sight | **go/no-go**, see below |
| 2.3 | Material table and material word in vertices; no baked AO or face shade when tracing; no flipped water faces | volume test below passes |
| 2.4 | Scene interface; chunk BLAS (compacted), TLAS, per-frame build budget; a fake far tile through the interface | **go/no-go**, see below |
| 2.5 | Entities, block entities, held item (capture at draw, previous positions kept for motion) | suite mobs match raster |
| 2.6 | G-buffer pass, debug views, depth match number in the bench JSON; overlay hook for particles, text, outlines | criteria below |

## Branch `settings-screen` (after `world-on-gpu` is merged)
2.7 Halcyon button, category sub-pages, preset selector, tooltips, greying out (`CLAUDE.md`). At the end of M2 it
holds only the Debug page; empty categories stay hidden. M1's baseline must not move.

## Scenes and measurements
- Existing four, plus `edit` (place and break blocks on a timer), `water` (column, glass stack, underwater) and
  `far-tile`. Village and the others are checked once in a debug view so each frames what its name says.
- New in the JSON: BLAS/TLAS build ms (CPU and GPU), sections meshed, AS memory, depth mismatch %.
- Screenshots only for 2.3 (AO off) and 2.6 (debug views against raster).

## Go/no-go (working values, agreed at each step, not promises)
| After | Continue if | Otherwise |
|---|---|---|
| 2.2 | frame average and worst frame within noise of the baseline once settled; VRAM growth under 1 GB | smaller RT radius, or mesh hidden sections at low priority |
| 2.4 | AS work averages under 1 ms; moving path worst frame not above baseline; trace of primary rays under 2 ms at 1440p | tune budget, merge sections, compare TLAS build flags |

## Done (M2)
- Depth mismatch under 0.5% of pixels in static scenes (differences listed and explained).
- Water volumes are closed: a test ray through N water blocks measures N blocks within 0.01.
- Validation clean, budgets met, docs and CODEMAP updated, `after` recorded, suite tested.

## Main risks
- 2.2: meshing hidden sections costs CPU time and video memory; unmeasured.
- 2.5: modded entities draw in their own ways.
- 2.3: water against stairs or waterlogged blocks may leave gaps in the volume.

## Toggles
Debug views (Debug page). Ray traced distance follows render distance: no second setting. Dev flags only otherwise.
