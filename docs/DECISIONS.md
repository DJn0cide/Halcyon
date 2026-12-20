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
| 2026-12-19 | AccelScheduler: own structure for sections over 3,000 triangles, others join a bucket of 8 vertical sections per chunk column and kind; builds nearest first, one batched call per frame, caps 64 MB scratch / 128 MB uncompacted / 48 builds / 0.6 ms CPU; compaction read back one slot cycle later; top level in a per-slot ring, rebuilt only on change or rebase | live: 2,500-2,900 structures, steady 318-340 MB, hook CPU at most 0.63 ms in any recorded frame; debug flag `-PhalcyonAccel` (off by default, no player option yet) |
| 2026-12-19 | Working target is half the limit: aim for 8.3 ms per frame (16.6 ms stays the hard limit); keep optimizing once under it; `-PhalcyonAccel` stays a debug flag until M3 lighting lands | a player toggle before any lighting output would only show a flat-lit build; the headroom is for M3 lighting, M4 water/glass and M5 denoising |
| 2026-12-19 | Entities, block entities and the held item are copied at draw time (positions only, camera-relative, QUADS in NEW_ENTITY/BLOCK format; shadows and outline passes skipped) and built at the end of the frame, so they are same-frame exact; refitted when the vertex count is unchanged, fully rebuilt at least every 16 frames; the top level keeps chunk instances in the buffer and rewrites only the entity tail, refitted the same way | rebuilt every frame the structure work cost 0.12-0.25 ms on a 0.44 ms frame (GPU: 0.34-0.39 ms); with refits 0.02-0.07 ms. Debug flags `-PhalcyonNoEntities`, `-PhalcyonNoRefit` |
| 2026-12-19 | Entity and hand geometry share the entity capture draws; masks 8 (entity) and 16 (hand); hostile mobs are not used in test scenes | peaceful difficulty removes hostile mobs at random times |
| 2026-12-19 | Ray tracing hooks stay branched over when `-PhalcyonAccel` is off until 2.7, then move into mixins applied by a config plugin | the off state is a developer comparison (ray tracing is required for players), cost is nil after JIT, and 2.7 touches the settings and mixin setup anyway |
| 2026-12-19 | The shading table stores (area number, byte offset) and the primary pass looks up each area's current vertex buffer address every frame | an area's buffer is replaced when it grows; stored addresses read freed memory (device lost) |
| 2026-12-19 | Primary rays cull back faces on chunk instances; entities, hand and far tiles stay two sided | the raster culls them; 7.1% -> 1.4% depth mismatch in the forest |
| 2026-12-19 | Ray mip level uses `LOD_BIAS = -1` (swept: 0 gave 2.2%, -1 gave 1.4%, -2 worse) | closest to the raster's sampler (it adds -0.5 itself) |
| 2026-12-19 | The 2.2b cut stays: with it on or off, every depth comparison count is identical in open, forest, village, water, underground | no visible surface lost in the five scenes; cliff, ravine and ocean still unchecked (no coordinates) |
| 2026-12-19 | Ray tracing frame hooks are mixins in `halcyon.accel.*`, applied only with `-Dhalcyon.rt.accel`; the device layer, profiler hooks and `WaterVolumeCheck` stay in upstream files | a switched-off feature is not compiled in; the device layer is a product requirement decided by the driver |
| 2026-12-19 | The Halcyon button and its pages exist only when a category has content; the preset selector is built (`HalcyonPresets`, tested) but hidden until a preset-driven option exists | at the end of M2 only the Debug page exists, and a selector that sets nothing would mislead |
| 2026-12-19 | The Debug page (debug view selector) is shown only while the ray tracing frame work runs; `-PhalcyonPrimary` and `-PhalcyonDebugView` stay as dev flags | user decision after 2.6 |
| 2026-12-19 | Off view meshing runs only with `-PhalcyonAccel` (it did whenever the card supported ray tracing) | it is ray tracing frame work and its hooks are conditional mixins; "raster baseline" now really means no off view meshing |
| 2026-12-19 | 3.1: shading is its own pass (`ShadePass`/`shade.comp`, own GPU timestamps) after the primary dispatch, not part of `primary.comp`; shared ray code in `rtcommon.glsl` | one job per module; the G-buffer reread costs far less than the pass's own ray work |
| 2026-12-19 | 3.1: the reference converges by averaging in an RGBA32F image (59 MB, reference view only); go/no-go is PSNR between two seeds, not a fixed frame count | judged by the noise actually left |
| 2026-12-19 | 3.2: Hillaire 2020 LUTs, in Earth km with one block = 6360/radius km (planet radius from `PlanetModel`, a Farfield stand-in); aerial perspective table deferred to M7 | the atmosphere scales onto the small planet with the published coefficients; haze over far terrain needs far terrain |
| 2026-12-19 | 3.2: moon is a second directional light at 1/60 of the sun, picked instead of the sun when the sun is down (one ray) | night stays readable and costs no extra ray |
| 2026-12-19 | 3.3: block light is next-event only (one sphere light picked per pixel from the nearest 64, clustered per 4x4x4 cell and colour, found by a lazy section scan); bounce rays must not add the emission they hit | no double counting, and the cost stays a single ray |
| 2026-12-19 | 3.4: shading pass is a path tracer (1 bounce shaded, 6 in the reference); GGX visible-normal lobes chosen by Fresnel share; default PBR from `Materials.classify`; leaves transmit 0.35 of the back-lit sun | one bounce measured 1.8 ms at 0.44x pixels, inside the envelope; the reference stays the yardstick |
| 2026-12-19 | Frame budget is judged at 1707x960 (FSR Quality's internal size, `-PhalcyonRes`), native 1440p is only a stress test | CLAUDE.md target is FSR Quality |
| 2026-12-19 | 3.3 fix: a cluster light samples one of its real emitter blocks, not a sphere at its centre | the centre can be in empty air and a big sphere zeroes every point inside it (dark discs, light from nowhere) |
| 2026-12-19 | Goal (user): in the end no limit on light distance or shadow distance, by optimising hard or by lights that cost almost nothing more as they grow; today's caps (64 lights, 64-block scan, 48-block bounce option) are steps | stated after 3.3 |
| 2026-12-19 | 3.5: specular uses split-sum albedo + multiple scattering compensation, diffuse is scaled by what the specular lobe does not reflect | the furnace showed 7-20% energy loss in the path tracer |
| 2026-12-19 | 3.6 metrics (MAE, RMSE, PSNR, SSIM) are written here from published formulas; no FLIP/LPIPS yet | no licence or model to track; perceptual metric revisited in M5 |
| 2026-12-19 | M4 draft plan written; version 1 scope unchanged: no caustics, no ice/snow subsurface scattering, no dispersion; optional cheap water shimmer as a debug flag | user, after the M3 question on translucent and refractive surfaces |
| 2026-12-19 | M4 approved with: 4.7 stays last; underwater view is basic inside 4.1 with a 4.1b split for hard edge cases; layer cap 4 is a dev constant | user |
| 2026-12-19 | Village water ray closed: water over air (two faces) and a thin pane (off-centre miss) | probe now names the block below; no renderer bug |
| 2026-12-20 | 4.1: water and glass are walked by the shade pass from the camera, not from the G-buffer; a crossing counts against the 4-layer cap on the way in only; Fresnel picks reflect or refract by probability | no weights, cap predictable, the G-buffer stays opaque-only for the denoiser inputs (4.4) |
| 2026-12-20 | Glass (also the cutout kind) and ice refract with their own IOR (glass 1.52, ice 1.31, water 1.333) on entry and exit; packed and blue ice stay opaque | the user asked for realistic refraction of anything light passes through; their textures are opaque in the game |
| 2026-12-20 | Many lights: light tree (B) is step 5.1 of M5, light reuse (C, ReSTIR) is 5.6 and conditional on the post-denoiser numbers; ReSTIR moves from "after version 1" into M5; 4.2 reserves reservoir slots, 4.4 separates block light | the user wants no light distance limit and flat light cost; B needs no new inputs and can move earlier (right after 4.4) if wanted; C needs motion vectors and the denoiser machinery |
