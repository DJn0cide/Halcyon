# Backlog
Parked ideas, one line each (date, idea). Reviewed between milestones only (`../CLAUDE.md`, Scope control).

| Date | Idea |
|---|---|
| 2026-12-23 | Block entities out of view (chests, signs) and your own body in first person are not in the ray tracing scene: no shadow, no reflection (mobs: done, `plans/M5/offview-mobs.md`) |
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
| 2026-12-19 | (done: ROADMAP 5.8) Radiance cache for bounce hits. Mirror hits still trace their own rays (blocks would show) |
| 2026-12-19 | (planned: ROADMAP 5.10) Adaptive sampling (sky early-out, variance gating, half-res GI): decide in M3/M5 once bounce cost is measured |
| 2026-12-19 | Visibility ray at a low sun costs +0.66 ms in the forest (native 1440p, gate 0.5): measure at the FSR internal resolution; levers: half rate shadow rays, opacity micromaps (query `VK_EXT_opacity_micromap` on the dev card), shadow rays from the raster's depth only for visible pixels |
| 2026-12-19 | Sky/bounce ray costs 1.8 ms in the forest at native 1440p (3.1): random directions do not trace coherently; candidates: shading at the upscaler's internal resolution, sorting or binning rays by direction, a shorter ray length, splitting sun and bounce shading rates |
| 2026-12-19 | Pixel jitter for the primary rays (reference anti-aliasing, and the upscaler in M4) |
| 2026-12-19 | Aerial perspective table (Hillaire froxel volume) belongs with far terrain in M7; at 200 blocks the scaled atmosphere gives ~2% haze |
| 2026-12-19 | Sky check against an independent reference (Blender sky texture, multiple scattering) in 3.5/3.6; moon phase shape; below-horizon stand-in (0.35 x horizon haze) until far terrain |
| 2026-12-19 | Block lights: lights of entities (burning mobs; held items are done) and particles, emission colour from the texture instead of the block name |
| 2026-12-19 | Bounces: sky seen from the bounce vertex (second bounce) is missing, about 1% in open scenes, more under canopies; measure in 3.5 and add an ambient term or a second sky ray if needed |
| 2026-12-19 | Bounces: specular highlights of block lights, LabPBR textures (planned: M5b, `plans/M5/pbr.md`; the user has a vanilla PBR pack for tests), glass and water in secondary rays (M4) |
| 2026-12-19 | Bounce cost levers, measured and ready: bounce rays stop at 48 blocks (-0.57 ms native), leaves opaque beyond 10 blocks for bounce rays (-0.55), no block light at the hit (-0.18); decide with the denoiser in M5 |
| 2026-12-22 | (done with 5.8) No limit on light distance: near lamps by rays (34 blocks, or 16), farther ones through the radiance cache (`plans/M5/radiance-cache.md`). Open: the last 10 % of light in very large caves |
| 2026-12-19 | Furnace residual in the forest: mean 0.976, 1% low 0.706 (reflections that go below the surface end the path, leaf cavities); +1-2% over in the open box (fit error of the split-sum). Look again if the reference shows dark spots |
| 2026-12-19 | Reference water view: surface animates between runs (MAE 3.5 floor); freeze water or accumulate against a fixed `waterSurface` time when M4 compares water |
| 2026-12-19 | Screenshot readback raises 3 validation messages per photograph (swapchain image lacks TRANSFER_SRC usage in `Screenshots.java` path); harmless, filtered in `captures.py --validate`; fix when the swapchain is touched |
| 2026-12-19 | User saw untextured blocks in the lit views; which ones is open - ask for a position. Mobs, held items and block entities have their textures since 2026-12-22 (M5 R6): it may have been block entities |
| 2026-12-22 | Mobs: outer layers that are half see-through (slime, ghosts) are solid to the rays; at most 255 textures and maps per frame (later ones are grey) |
| 2026-12-22 | Bench: now and then a scene waits minutes in SETTLING (209 s and 187 s on 2026-12-22, twice the full 600 s on 2026-12-21) with nothing in the log; the cause is open |
| 2026-12-22 | A mob seen in water or a mirror has no motion vector of its own there |
| 2026-12-20 | 4.1: bounce rays (diffuse and specular secondary rays) pass through water and glass as if absent; reflections of a pool in a bounce, light through a window onto the room by bounces, are missing | decide in 4.4 with the signal split |
| 2026-12-20 | 4.1b: camera straddling the water surface (meniscus), waterline half in and half out, water surface waves (normals are flat quads), glass panes do not bend, no eta-squared scaling | not built in M4, closed without it (user, 2026-12-21) |
| 2026-12-20 | PBR texture packs (LabPBR `_s`/`_n` atlas layers: roughness, metal, emission, normals, porosity) are in no milestone: version 1 only has default materials. Proposed home: a step after 4.2 fixes the material contract, or right after M5; needs the atlas to carry extra layers and the table to be filled per texel | decide with the user |
| 2026-12-20 | Diffuse lobe ignores roughness (Lambert); only the specular lobe spreads with roughness. A Burley/Oren-Nayar diffuse is possible if wanted | optional, ask |
| 2026-12-20 | Reflected sunlight from smooth blocks (scene `m4-mirror`): a gold block (roughness 0.25) gives only a soft glow at its base, a mirror-smooth one would give noise: the path diffuse ray -> smooth vertex -> sun lobe has about 1 in 1000 odds per sample. Needs guided sampling (aim from the shaded point along the sun's mirror image for the 3 axis normals, then check the hit is smooth and sunlit); about 1-3 rays per pixel; version 1 lists roughness-shaped bounce light | proposed to the user, waiting for go-ahead |
| 2026-12-21 | Frame generation: AMD's two versions built 2027-01-01 (`plans/frame-generation.md`); still open: DLSS frame generation (needs an RTX 40 or 50 to test) |
| 2026-12-22 | The raster can lose chunks for one frame while many chunks load (seen once, forest flight, 51 % of the picture; the rays were right) | not visible with ray tracing on; found by the depth comparison |
| 2026-12-22 | Rays miss new chunks for a moment when hundreds of sections are rebuilt every frame (`chunks-storm`: up to 2.35 % of the picture, worst wait 0.45 s) | far above normal play; look again if holes show in flight |
| 2026-12-23 | Rasterised first hit instead of primary rays: the raster draws the same terrain in 0.23 ms, the rays take 0.85 (forest). Needs water, foliage in the wind and entities to match the rays exactly | a project of its own |
| 2026-12-23 | Smooth ice under a glass wall shows a stronger mirror image live than in the reference (there before frosted ice, too; `ice-types-live`) |
| 2026-12-23 | Resource pack maps: the AO channel is not used yet (mobs and held items: done 2026-12-24, `plans/M5/pbr.md`) |
| 2026-12-24 | Glowing mobs and dropped torches are not in the light list: they only light what bounced rays carry (held items do since 2026-12-24, `HeldLights.java` could take them); enchantment glint is missing from the picture (`plans/M5/final-image.md`) |
