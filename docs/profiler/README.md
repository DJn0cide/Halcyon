# Profiler and test bench

One command loads a saved scene, waits for the world, records, writes JSON and closes the game.

```
python tools/bench.py run <label> [scene ...] [--repeat N]   # -> debug/<label>/
# all scenes share one game instance; scene@key=value = a settings variant (docs/plans/M3/captures.md)
python tools/bench.py compare debug/<a> debug/<b>
python tools/bench.py noise debug/<label>                    # spread between repeats
```

Which run to use, and how long it takes: `tests.md` (`tools/tests.py`).

## Files
| File | Job |
|---|---|
| `halcyon/bench/BenchRunner.java` | states: join, set up, settle, warm up, record, quit |
| `halcyon/bench/Scene.java` | reads `bench/scenes/*.json` |
| `halcyon/bench/BenchReport.java` | writes the JSON |
| `halcyon/prof/FrameStats.java` | average, 1% low, max (unit tested) |
| `halcyon/prof/GpuTimers.java` | Vulkan timestamps |
| `mixin/halcyon/Bench*M.java` | frame boundary, title screen, GPU marks |

## Scene fields
`name`, `position` [x, y, z, yaw, pitch] (required); `pathTo` [x, y, z] flies there while recording;
`world`, `preset`, `seed` (20261217), `time` (6000), `renderDistance` (12, as in the far terrain design), `commands`,
`warmupSeconds` (10), `recordSeconds` (20); `thenRenderDistance` (changed after loading), `remeshPerFrame` (sections rebuilt every frame, with a 60 ms hitch every 40); `rig` (chat commands run once the world has settled, e.g. a built test
rig) and `cleanup` (run after recording, puts the world back); `views` [{name, yaw, pitch}] for screenshots.

## Fixed conditions
2560x1440, vsync off, fps uncapped, HUD hidden, spectator, noon, clear weather, no mob spawning,
`tick freeze` once the world has settled. Settled = 8 s with the server answering, at least 3 r² chunks,
and no chunk or section change.

## Result fields
- `frame`, `gpuMs.*`: `avg`, `low1` (mean of the slowest 1%), `max`, in ms. `gpuMs.total` is exact;
  the parts are approximate, because marks inside one render pass overlap on the GPU.
- `cpuMs`: upstream VulkanMod's CPU profiler, averaged over the run.
- `chunks`, `sections`, `vramMB` (VulkanMod's device allocations), `gpu`, `width`, `height`, `commit`.
- `settleTimedOut`: true means the world never settled within 10 minutes; don't trust the run.

Off (no `-Dhalcyon.bench.scene`), nothing runs: no query pool and no timestamps.

Memory and section fields in the JSON: `meshedSections` (with geometry), `drawnSections` (walked by the camera,
air included), `vramMB` (all device memory), `geometryReservedMB` / `geometryUsedMB` (chunk vertex and index buffers).

Scenes with `"edits": [[x,y,z], ...]` (`edit`, `edit-flight`) toggle one block per second at that offset from the
camera and put it back afterwards. JSON `edits`: count, missed, and the time from the client seeing the block to the
new mesh (`avgMs`, `maxMs`).

`-PhalcyonAccelSpike` (G0, one-shot at the end of warm-up, `AccelSpike`) builds and compacts a bottom-level structure per section (solid+cutout, and water+glass) plus a world-space top level, logs `accel` by census group (steady, in-flight, peak, bytes per triangle, count, CPU/wait times, driver memory), runs `TraceProbe` against the scene (`accel.probe`: grid rays checked against the game, timed 1440p primary rays from three views; `accel.rebaseCheck`: the same probe after forcing the rebase origin 1,024 blocks away, grids must be identical), then frees everything (`-PhalcyonAccelMerge=<triangles>` sets the join size, default 3000, 0 = off); run it with `-PhalcyonValidation`, and expect a ~0.5 s hitch. `-PhalcyonCensus` adds `census` to the JSON (`SectionCensus`): meshed sections and vertex MB by surface / cave /
sealed and by ring (0-8 chunks, 9+). `skyOnly` and `sidesOpen` bound what leaves the render distance.

`walk-away` flies 1,200 blocks with `"memoryLog": true`: once a second the JSON `memoryLog` has `releasedMB` (freed so
far), `usedMB` and `reservedMB` (geometry buffers), `allocatorBlocksMB` (held by the allocator) and `driverMB` (the
driver's figure for this process). `underground` starts in rock, where the cave cut must be off.

`-PhalcyonShots=<path prefix>` photographs each scene `view` at the end of warm-up to `<prefix>_<scene>_<view>.png`
(rename to `scene_view_time_weather_before|after`). `-PhalcyonNoRt` or `-PhalcyonBakedShading` give the "before" look for shading changes.
`-PhalcyonWaterCheck` adds `waterCheck` to the JSON (see docs/base, Materials). Scene `water` needs it.

`-PhalcyonPrimary` runs the G-buffer pass (needs `-PhalcyonAccel`; `docs/plans/M2/gbuffer.md`) and adds `accelLive.primary`
(depth match against the raster, hits by kind, `gbufferMB`, `gpuMsPerFrame` / `gpuMsMax` for the pass's own GPU span). `-PhalcyonDebugView=<name>` shows one G-buffer view instead of
the frame (it shows in `-PhalcyonShots` pictures). Scene fields `debugView` and `rtCamera` [x,y,z,yaw,pitch] set them per
scene; `gbuffer-open`, `gbuffer-forest`, `gbuffer-village` are the shot scenes. Clouds are turned off while the pass runs.

`-PhalcyonAccel` runs the acceleration structure scheduler and the top level in the frame loop (`AccelFrame`, `AccelScheduler`, `SceneAccel`). Tuning: `-PhalcyonAccelBucket=<sections>` (8), `-PhalcyonAccelMaxBuilds=<n>` (48), `-PhalcyonAccelCpuMs=<ms>` (0.6), `-PhalcyonAccelMerge=<triangles>` (3,000); `-PhalcyonAccelSlowLog` prints frames where the hook took over 4 ms, with the cause. With the flag, warm-up ends only when the scheduler is idle and `LiveAccelProbe` has run `TraceProbe` against the live top level (plus a far tile and a forced rebase 1,024 blocks away); then 120 ticks cool down. JSON `accelLive`: `fill` (statistics since start), `probe`, `rebaseCheck`, `window` (recorded frames: scheduler CPU avg/p99/max, top level builds and record ms, builds, dirty-to-build ms, backlog, what throttled) and `memory` (steady compacted, uncompacted now and peak, scratch, top level ring, structures). Scene `rebase-cross` flies over a 1,024-block line.

Entities (2.5): scene `entities` builds a stone platform at 3896..3925 / -1730..-1695 (y 199) with vanilla and modded mobs, a chest, a sign and a bed, switches the player to creative and gives a sword; `"hideGui": false` is needed because vanilla draws the held item only with the HUD shown (Scene field `hideGui`, default true). Flags: `-PhalcyonNoEntities` (leave entities out), `-PhalcyonNoRefit` (rebuild every frame). JSON: `accelLive.window.entities` (frames with entities/hand, captured draws and vertices per frame, what was skipped and why, capture and build CPU, late GPU ms in total and for the entity builds, refits, regrowths, memory MB, hand centroid in view space), `accelLive.window.tlasRefits`, `accelLive.probe.entities` (per mob and block entity: footprint columns hit by dense vertical rays; `hitOutsideEveryBox` counts hits outside every game box, a model part sticking out of its hitbox counts), primary rays `entityRays` and `handRays`.

## M3 lighting views (3.1)
`-PhalcyonDebugView=shaded|reference` draws the lit image (sun + constant sky; reference averages frames while the camera stands still).
`-PhalcyonSeed=<n>` offsets the random sequence; scene field `shotFrames` waits that many frames before a photograph (`bench/scenes/reference-forest.json`
uses 1024); `python tools/imgdiff.py a.png b.png` prints mean abs diff, RMSE and PSNR. Report: `accelLive.primary.shadeGpuMsPerFrame`, `referenceFrames`.
Cost and numbers: docs/plans/M3/shading.md.
Sky scenes (3.2): `sky-noon`, `sky-sunset`, `sky-night` (scene field `time`, reference view); report fields `skyGpuMsPerFrame`, `skyGpuMsMax`. Details: docs/plans/M3/sky.md.
Light scenes (3.3): `lights-rig`, `lights-many` (shaded) and `lights-ref` (reference), time 18000, rig built by commands; `lights-f64`, `f256`, `f1024`, `f4096`: the same view of a floor with that many lanterns (made by `tools/lightfields.py`). Report fields `lightsUsed` (glowing blocks in the tree), `lightTreeKB`, `lightCellRuns`, `lightScanMsPerFrame`, `lightScanMsMax`. Flags `-PhalcyonBlockLights=0` (none), `-PhalcyonBlockLightPower=<f>`, `-PhalcyonLightReach=<f>`. docs/plans/M5/lights.md.
Bounce scenes (3.4): `pbr-rig` (reference, time 2500); flags `-PhalcyonBounces`, `-PhalcyonRefBounces`, `-PhalcyonBounceAblate` (dev), `-PhalcyonRes=<w>x<h>` (window size; 1707x960 = FSR Quality internal). docs/plans/M3/bounces.md.
