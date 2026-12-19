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
| 2.4 | Scene interface (foliage quads kept in their own range, so M4 can move them); chunk BLAS (compacted), TLAS, per-frame build budget; a fake far tile through the interface. **Starts with the G0 spike** (below) | **go/no-go**, see below |
| 2.5 | Entities, block entities, held item (capture at draw, previous positions kept for motion). **Done 2026-12-19** (`debug/world-on-gpu/profile.md`) | suite mobs match raster: checked by rays against the game's boxes (no RT view before 2.6) |
| 2.6 | G-buffer pass, debug views, depth match number in the bench JSON; overlay hook for particles, text, outlines. **Done 2026-12-19, with the open points in `gbuffer.md` and BACKLOG** (`debug/world-on-gpu/profile.md`) | criteria below |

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
  Also in 2.7 (decided 2026-12-19): move the ray tracing hooks into mixins applied only when ray tracing is on (`CLAUDE.md`: a switched-off feature is not compiled in); shrinks `docs/base/`.
holds only the Debug page; empty categories stay hidden. M1's baseline must not move.

## Scenes and measurements
- Existing four, plus `edit` and `edit-flight` (done), `cliff`, `ravine`, `ocean`, `underground` (2.2b), `water` (column, glass stack, underwater) and
  `far-tile`. Village and the others are checked once in a debug view so each frames what its name says.
- New in the JSON: BLAS/TLAS build ms (CPU and GPU), sections meshed, AS memory, depth mismatch %.
- 2.4 splits AS memory and BLAS count by census group (surface, cave, sealed), against vertex bytes, to show whether
  small structures carry a fixed cost. If they do: merge small sections into shared structures.
- Screenshots only for 2.3 (AO off) and 2.6 (debug views against raster).

## 2.4 refinements (2026-12-18, inside 2.4, no new step)
- **2.5 budget** (late work per frame, entities plus top level, inside the 8.3 ms target): GPU 0.25 ms average and 1 ms worst at 6,000 entity vertices; CPU 0.1 ms. Measured 0.02-0.07 ms GPU, 0.03 ms CPU. Entity memory 5-10 MB, logged apart from chunk structures (`memory.entityMB`).
- **AccelScheduler live** (done 2026-12-19, numbers in `debug/world-on-gpu/profile.md`): events from the mesh code, bucketed structures, batched nearest-first builds under the caps, compaction one slot cycle later, per-slot top level ring, real rebase crossing tested; debug flag `-PhalcyonAccel`. Open: 2.4 toggle question (no player option yet), three-run closeout at the end of M2.
- **SceneAccel + TraceProbe** (done 2026-12-18, results in `debug/world-on-gpu/profile.md`): sources + one rebased TLAS built from the G0 structures; the probe confirms joined geometry sits where the world says, the water/glass mask split and a fake far tile. Triage done (rebase forced 1,024 blocks: identical; dense views up to 1.39 ms rays only; the 3 outliers were invisible barriers). The scheduler is next.
- **G0 spike first** (done 2026-12-18, numbers in `debug/world-on-gpu/profile.md`; steady 354 MB, continue and merge small sections) (one-shot in the bench, not in the frame loop): build and compact a BLAS for every meshed
  section of the open scene, zero-copy from the chunk buffers. Log, per census group (surface, cave, sealed): sections,
  BLAS count, triangles, vertex bytes, compacted bytes, bytes per triangle. Pass: steady AS memory at most 350 MB
  (350-550 MB: continue and merge small sections; over 550 MB: no-go, shorter ray distance); sealed and cave bytes per
  triangle within 1.5x of surface; compacted positions match the CPU decode (unit test); validation clean.
- **Memory is logged three ways:** steady (compacted BLAS + TLAS + tables, after settle with the compaction queue
  empty), in flight (scratch, uncompacted BLAS, query data) and peak (high-water of both). The 1 GB gate uses steady;
  in-flight is capped (scratch 64 MB, uncompacted 128 MB, to tune) and reported on its own. Also logged: BLAS count and
  CPU time per build call (handle and host overhead), and the driver's own memory figure.
- **BLAS layout:** two kinds per section (solid + cutout + foliage range; water + glass), because masks are per instance. Small ones (up to 3,000 triangles) of one chunk column, kind and census group are joined into one structure (cap 40,000 triangles, one geometry per section with its own offset transform): G0 8,489 -> 1,663 structures, steady 354 -> 327 MB. Cost: an edit rebuilds its whole joined structure (at most 40,000 triangles).
- **TLAS** is in world space, rebased on a 1,024-block grid; the shaders get the camera offset. Rebuilt only when the
  instance set changes or on a rebase. Test the worst frame and frames over 16.6 ms right on a rebase.
- **Builds:** one batched build call per frame with disjoint scratch ranges; one barrier per phase (BLAS, TLAS, trace).
  Compaction: query, read back two frames later, copy, free the original.
- **Early checks:** `R16G16B16A16_SNORM` zero-copy input (stride 20, geometry transform 32767/2048 and +4) is validated
  in G0, before the scheduler exists. The water/glass instance split is checked with `TraceProbe` and the water volume
  test for double counting.
- **Order:** G0 numbers first; fake far tile and a minimal `TraceProbe` must not delay them. M2 closeout stays: three
  runs with mean and spread, and the walk-away driver-memory comparison with the cut off.
- **Budget:** the 1 GB growth ceiling also carries the 2.6 G-buffer (about 100-150 MB, estimate), so acceleration
  structures get about 550 MB.

## Go/no-go (working values, agreed at each step, not promises)
| After | Continue if | Otherwise |
|---|---|---|
| 2.2 | frame average and worst frame within noise of the baseline once settled; VRAM growth under 1 GB | smaller RT radius, or mesh hidden sections at low priority |
| 2.4 | AS work averages under 1 ms; moving path worst frame not above baseline; trace of primary rays under 2 ms at 1440p; video memory growth at distance 12 under 1 GB | tune budget, merge sections, compare TLAS build flags |

## Done (M2)
Closeout run 2026-12-19 on `world-on-gpu` (`debug/world-on-gpu/profile.md`, three runs, 0 VUID), merged into `main`. 2.7 done 2026-12-19 on `settings-screen` (`docs/plans/M2/settings.md`); validation re-run on `water` and `underground` after it is still to do.
- Depth mismatch under 0.5% of pixels in static scenes (differences listed and explained).
- Water volumes are closed: a test ray through N water blocks measures N blocks within 0.01.
- Validation clean, budgets met, docs and CODEMAP updated, `after` recorded, suite tested.

## Main risks
- 2.2: meshing hidden sections costs CPU time and video memory; unmeasured.
- 2.5: modded entities draw in their own ways.
- 2.3: water against stairs or waterlogged blocks may leave gaps in the volume.

## Toggles
Debug views (Debug page). Ray traced distance follows render distance: no second setting. Dev flags only otherwise (off-view builder, cave cut).
