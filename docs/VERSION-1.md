# Version 1 scope
Agreed 2026-12-17. Changing it is the user's call (`../CLAUDE.md`, Scope control). Order of work: `ROADMAP.md`.

## In
- **Path tracer:** fast, denoised, stable. Torch and lava light, glass, leaves, entities. Radiance cache; light and path reuse (ReSTIR) as an optional setting (user, 2026-12-22).
- **Roughness-shaped bounce light:** smooth surfaces send bounced light tightly around the reflected direction,
  rough ones spread it.
- **Moving foliage:** leaves, grass and plants sway; their shadows and reflections move with them.
- **Translucent foliage:** light shines through leaves, grass and flowers.
- **PBR materials:** defaults for vanilla and modded blocks without PBR textures; PBR resource packs (LabPBR: roughness, metal, emission, normals, height as parallax with self-shadowing) when a pack provides them; rough refraction through glass, ice and water from material roughness.
- **Sky:** precomputed physical atmosphere (Hillaire 2020). Horizon follows the planet curve, sky darkens with
  height, atmosphere thickness comes from world scale, haze over far terrain. Sun, moon, stars.
- **Water:** flat surface at any height, reflection, refraction, volume scattering, underwater view.
- **Far terrain (LOD):** data from Farfield, drawn by Halcyon. The whole singleplayer pipeline (F0 to F4:
  tiers, edits, chunk saving, storage, caves) is finished before Halcyon draws it.
- Upscaler, exposure and tonemapping, settings screen.

## Out
Full subsurface scattering (snow, ice, thick materials; only its material fields are reserved). Multiplayer far terrain and client-side upload (Farfield F5, F6), clouds, volumetrics, weather, particle lights/shadows/reflections.
(Nether and End are traced since 2026-12-24, by the user's word: `plans/M5/other-worlds.md`.)

## Planet curve and Geoforge
- In Geoforge worlds the curve is always on. No setting.
- Radius comes from the world (map size and scale) through Farfield's interface; never hard-coded. At default
  settings it is about 398,000 blocks: drop = distance² / (2 × radius), 0.05 blocks at 192 blocks away, about
  5,400 at 65,536. Until Farfield exists, the sky uses a stand-in dev value behind the same interface.
- Without Geoforge the game runs, Farfield is inactive: no far terrain, flat world and horizon.

## Finished means
- 60 fps average and 1% low at High, 1440p, FSR Quality, on the dev PC.
- Stability: the user tests it in real play, on their own time, and marks the milestone passed. No long stability
  runs by Claude.
- No obvious flicker or ghosting in the test scenes.
- An agreed error against the reference.
