# Halcyon rebuild: roadmap to version 1 (scope: `VERSION-1.md`)

Each milestone ends merged into `main`, documented and measured. Each gets its own detailed plan before code,
with its "done" test and what it won't do.

## M0 Foundation
- 0.1 Repo, licence files, docs tree, `.gitignore`.
- 0.2 Import VulkanMod `0.5.5` (MC 1.21.1); build with our toolchain.
- 0.3 Run it in a Geoforge world with the mod suite; list what breaks and fix blockers.
- Done: the suite plays on Vulkan, raster only.
- Open: `0.6.7+1.21.1` is released as a jar, but its source was not found in the public branches or tags.
  Ask upstream; move to it if the source turns up early.

## M1 Profiler and test bench
- 1.1 GPU time per pass, CPU time per step, average and 1% low, written to JSON.
- 1.2 Saved scenes; freeze time, weather and animations; one command runs a scene and writes the result.
- Detail: `M0-M1-plan.md`. No screenshots here; captures and image comparison move to M3.
- Done: two runs of the same scene agree within a margin we measure and write down. Raster baseline recorded.

## M2 The world on the GPU, then the settings screen
- Detail: `plans/M2/README.md`; contracts: `plans/M2/design.md`.
- Done: traced primary rays match the raster image; water volumes closed; build and update cost measured.

## M3 Path tracer, materials, sky and reference
- 3.1 Sun, sky (atmosphere and planet curve), block light. 3.2 Bounces (spread set by roughness) and PBR materials, with translucent foliage.
  Material table reserves scattering colour and distance for later subsurface scattering. 3.3 Reference mode
  (accumulation).
- 3.4 White furnace, Cornell box and test rooms. 3.5 Captures and image comparison (check the metric's licence).
- Done: reference images of every scene; furnace test passes.

## M4 Water, glass and real-time inputs
- 4.1 Water and glass. 4.2 Material and G-buffer contract. 4.3 Motion vectors and jitter.
- 4.4 Separate diffuse, specular and sun signals. 4.5 Upscaler behind an interface (FSR; check redistribution).
- 4.6 Exposure and tonemapping. 4.7 Moving foliage, with motion vectors.
- Done: a noisy but correctly upscaled frame, with every denoiser input verified.
- **Closed 2026-12-21** (`plans/M4/closeout.md`).

## M5 Many lights and denoiser (branch from `main`)
- Our own denoiser, vendor agnostic. Start from the findings in the old `docs/DENOISER_OVERHAUL.md` and `TRACER_AUDIT.md`. Lights: `plans/M5/lights.md`.
- 5.1 Light tree (no limit on light distance or count, flat cost). 5.2 Temporal. 5.3 Spatial. 5.4 Specular. 5.5 Sun shadows.
- Done 2026-12-22: 5.2 to 5.4 (`plans/M5/denoiser.md`). Open: 5.5 (soft shadows are there; this is only the denoiser knowing how wide a shadow's edge is. Only if edges look smeared or grainy).
- Done 2026-12-22: 5.7 repairs from the user's cave pictures (`plans/M5/repairs.md`).
- Done 2026-12-22: 5.1 light tree (`plans/M5/lights.md`): no cap on the count; a lamp still fades out at 2.4 blocks per light level (`light-reach`; before 16 blocks for a torch). Lamp reach is a setting (34 or 16 blocks).
- Done 2026-12-22: 5.8 radiance cache (`plans/M5/radiance-cache.md`): bounced light kept in the world, no limit on how far lamps shine.
- 5.6 Light reuse (ReSTIR) as a speed setting: planned, **moved to M8** (user, 2026-12-23; `plans/M5/restir.md`).
- 5.9 Reuse of bounced light (ReSTIR GI) and of whole paths (ReSTIR PT): **an optional setting**, off on the presets weaker cards use (user, 2026-12-22). After 5.6, whose buffers it shares; moves to M8 with it.
- 5.10 Rays where the noise is: more samples for new and noisy pixels, fewer on settled ones. After 5.8 (the cache changes where noise is).
- 5.11 GPU efficiency: the denoiser's round is done (`plans/M5/optimisation.md`). So is the shading pass's (full sweep 2026-12-23: sun and leftover bounces apart, 187 -> 96 registers). Open, each confirmed by a measurement or dropped: async compute overlap, packed history, a rasterised first hit (BACKLOG).
- Done 2026-12-23: 5.12 mobs out of view in shadows, reflections and bounced light, with a setting (`plans/M5/offview-mobs.md`).
- Order: 5.7, 5.1, 5.8, 5.12, then what 5.5, 5.10 and 5.11 still need by measurement. 5.10 in doubt: 16 times the lamp rays changed nearly nothing after the denoiser (`debug/restir/profile.md`).
- Done: within budget and an agreed error against the reference; thousands of lights in view at flat cost. Leave frame time free for far terrain.

## M5b Materials from resource packs (branch from `main`)
- Detail: `plans/M5/pbr.md`. 5b.1 per-texel material and normal maps (**done 2026-12-23**, with frosted ice). 5b.2 parallax with self-shadowing and silhouettes (**done 2026-12-23**). 5b.3 rough refraction: closed by the user 2026-12-23 (frosted ice, relief bends ice and glass, reflections take the pack's roughness). 5b.4 pack runtime and settings: done with 5b.1 and 5b.2.
- Done: pack off is identical to M5; pack on within budget, denoiser error target met with the pack on, test room reference images right by hand check.

## M6 Farfield (its own mod; `ModCreation/docs/far-terrain-design.md`)
- Built only now; until then M2's fake far tile stands in.
- **Current.** M6 and M7 are built together, data and drawing in turns: milestones T0 to T6 in `ModCreation/docs/far-terrain-plan.md` (approved 2026-12-23, T0 to T6 done, settings: `plans/M7/far-settings.md`; how it is drawn: `plans/M7/far-land.md`, its light: `plans/M7/far-light.md`).
- Scope: the whole singleplayer pipeline (F0 to F4: tiers 0 to 2, edits, chunk saving, storage, caves).
- Done: every F0 to F4 test passes. M7 does not start before.

## M7 Far terrain in Halcyon
- Draw Farfield's tiles, with the planet curve and haze.

## M8 Stability, performance, release
- 8.1 Light reuse (ReSTIR) as a speed setting (was 5.6; `plans/M5/restir.md`), then 5.9 on its buffers.
- Done: every "finished means" line in `VERSION-1.md`.

## V2 Weather and atmosphere, then water
W1 air: haze by the weather, with shadows (done 2026-12-25, `plans/V2/air.md`). W2 first clouds: the low layer with its shadows and its grey light (done 2026-12-25, `plans/V2/clouds.md`). W3 whole sky (done 2026-12-25, `plans/V2/whole-sky.md`). W4 fog and light shafts (done 2026-12-25, `plans/V2/fog.md`). Then W5 rain and storms, W6 finish; design in Geoforge's `docs/superpowers/specs/`.

## After version 1 (order to be decided)
Particle lights, shadows and reflections (`plans/M2/design.md`), full subsurface scattering, clouds and volumetrics, weather, more
post effects, Nether and End.
