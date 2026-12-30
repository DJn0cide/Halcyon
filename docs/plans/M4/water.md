# 4.1 Water and glass in the path tracer
Code: `shade.comp` (`transparentWalk`, `shadePath`, `waterTransmit`), `ShadePass.java` (flags bit 1 = camera in water, `layers`).
Dev flag: `-PhalcyonWaterLayers=<n>` (default 4; 0 = water and glass act as opaque surfaces again).

## What happens per pixel
- A pixel whose first hit is water or glass, and every pixel while the camera is in water, is re-traced by the shade pass itself (the G-buffer's
  first hit is not used): a **transparent walk** from the camera, at most 24 steps.
- **Water surface:** Fresnel (exact, unpolarised, IOR 1.333) picks reflect or refract (probability = F, so no weight); Snell refraction, total internal
  reflection falls out of the same formula. The medium toggles on `front` face (self-correcting if a surface is missed). Inside water the light is
  absorbed by Beer-Lambert from the material row (`exp(-sigma * distance)`, water sigma (100,20,8)/255 per block).
- **Glass and ice:** refract like water, each with its own index (`iorOf`: water 1.333, glass 1.52, ice 1.31, slime 1.4), on the way in and on the way out
  (the exit face is always traced, whatever the layer cap says). Front faces tint by the texture (`mix(1, albedo, alpha)`) and the medium absorbs by its row.
  Translucent surfaces without a medium (none today) pass straight and tint by alpha.
- A crossing counts against the cap (`layers`, 4) on the way in only; past the cap water and glass are skipped (the ray goes through).
- An opaque hit ends the walk with the full path (`shadePath`: sun, block light, bounces) started in the medium the ray is in, so the sun ray of the
  first vertex pays water absorption and glass tints too (`waterTransmit`). A miss shows sky and celestial bodies.
- **Since 2026-12-30** water's absorption is no fixed number: `../V2/water.md`. The row's sigma counts for glass and ice only.
- Sun rays of any vertex (also non-water pixels) pass through water and glass with the same absorption/tint, so a pool shades its floor.
- Furnace mode: no absorption, no tints; energy must stay 1.

## 4.1c: refraction for glass and ice, plain glass (2026-12-20)
- Plain `glass` and `glass_pane` are **cutout** blocks in the game: they live in the solid instance with an alpha tested texture (opaque frame, clear
  middle), so the walk never saw their middle. Now rows of medium glass are accepted whole by the primary pass and by the walk (`gDielectric` in
  `alphaPassSlim`, `alphaPass` in `primary.comp`), the primary pixel kind becomes glass, and the walk treats them as dielectrics. Frame texels with
  alpha > 0.5 stay opaque surfaces (shaded, reflecting, as in the game), so a glass block still reads as a block.
- `ice` and `frosted_ice` are translucent in the game and refract. `packed_ice` and `blue_ice` have opaque textures; since M5b they are frosted
  glass to the rays, too (see Frosted ice).
- Shadow rays (`waterTransmit`) still go straight (no caustics) but pay the Fresnel loss of every glass and ice surface.
- Scene `m4-refract` (glass, ice and blue stained glass cubes in front of a striped wall, three views); furnace 1.008; validation 0; cost within
  0.1 ms of the numbers above (window 1.23, ice 1.6, glass stack 1.33, underwater 2.75, water 2.08).

## Frosted ice (M5b, 2026-12-23, user request)
- Only what is seen **through** the ice is blurred; how smooth its surface is comes from the pack (or the table). A ray that enters turns by a random angle of width
  0.02 x 2^level (`frostTurn`): ice and frosted ice level 1 (0.04), packed 3 (0.16), blue 4 (0.32). The level sits in bits 2-4 of the material flags (`Material.FROST_SHIFT`).
- From level 3 on the ice is milky: part of the light (packed 0.30, blue 0.55) stops at the surface and shows its lit texture, or an iceberg would be black inside.
- Packed and blue ice: solid blocks to the game. Their faces go to the layer whose faces are asked about one by one (`BlockRenderer`), blocks beside them keep their faces
  (`AbstractBlockRenderContext`), the sun goes through as through leaves (`alphaPassSlim`, `gPlant`). A sun ray that met ice is traced again along the wider disc.
- With a resource pack the relief of the ice bends the ray first (`../M5/pbr.md`, `gClearN`), then it is scattered.
- For the denoiser a frosted view is light lying **on** the ice (normal and distance of its surface), under its texture (`End.skin`).

## Slime (2026-12-23)
- `slime_block`: the shell is a medium of its own (`Medium.SLIME`, index 1.4, green absorption, tinted by its texture like ice). The cube inside (the quads without a cull face) goes to the
  solid layer with its own row (`Materials.wordForCore`, `BlockRenderer.endRenderQuad`), so shadows, lamps and bounces see a solid cube. Only with ray tracing on.
  Honey is built the same way and still a plain clear block. Scene `slime`.

## 4.1d: texture sharpness seen through water and glass (2026-12-20)
- Bug: the walk fetched textures with the bounce rays' footprint guess (`log2(1 + 0.5 * segment length)`, at least mip 1 in the shaded view), so anything
  seen through water or glass, even a metre behind a window, was blurrier than the same block seen directly; leaves seen directly were not (they use the primary
  pass' ray cone), and a pixel the walk did not take (no glass hit) kept full detail.
- Fix: camera rays in the walk use the primary pass' ray cone with the total distance travelled (`gConeDist`, `coneLod` moved to `rtcommon.glsl`) for the
  texture and for the alpha test of cutouts (leaves, plain glass, plants), so texture detail through a medium matches the same block seen directly.
  Bounce, shadow and light rays keep their cheaper footprint guess (they are not seen directly).
- Scene `m4-texlod`: leaves and bookshelves with and without a glass wall in front.

## Not done (on purpose, see BACKLOG)
Bounce rays (diffuse/specular secondary rays) still ignore water and glass; no caustics, no dispersion, no radiance scaling by eta squared
(entering and leaving cancel); no waves on the surface normal (flat quads); meniscus and camera straddling the surface are 4.1b.

## Numbers (1707x960, one bounce, shaded; frame avg / 1% low ms; baseline from scenes.md)
| Scene | 4.0 baseline | 4.1 | shade pass |
|---|---|---|---|
| m4-pond | 0.69 / 1.3 | 0.89 / 1.85 | 0.48 |
| m4-window-day | 0.90 / 1.85 | 1.16 / 2.33 | 0.76 |
| m4-glass-stack | 0.63 / 1.30 | 1.35 / 2.72 | 0.94 |
| m4-ice | 0.98 / 2.0 | 1.55 / 3.1 | 1.03 |
| m4-underwater | 1.67 / 3.3 | 2.74 / 5.4 | 2.21 |
| reference-water | 1.65 / 3.2 | 2.11 / 4.23 | 1.35 |
The worst case (underwater, camera in a closed water room, every pixel walks) is 2.7 ms: a third of the 8.3 ms working target, 1% low 5.4 ms.
Underwater and glass-stack scenes were reshaped after the baseline (room opened to the sky for the Snell window, pillar moved in front of the wall),
so their baselines are approximate. Furnace (16 bounces, white sky): pond 1.006, ice 1.007, glass-stack 1.007, underwater 1.016 / 1.009 (look up).
The enclosed window room reads 0.96 (only a window lets the sky in). Validation: 0 renderer messages in all 8 M4 scenes.
Images: `debug/lighting/reference/m4-after41/` (compare with `m4-before`).

## Gotchas
- The glass pane has a front and a back face: counting both against the cap used up the layers on the first pane (stack showed 2 of 4 colours).
- Origins are offset 0.002 along the normal (reflect) or against it (refract); an opaque hit gets `0.01 + 0.002 * distance`.
- The walk needs the camera position from `F.camPos`; the camera's own water state comes from `Camera.getFluidInCamera()`.

## Refraction cost, 2026-12-22 (shade pass ms at FSR Quality; scenes `m4-cost-under|glass|ice|refract|pond|window|ocean`)
| Scene | shade | frame |
|---|---|---|
| m4-cost-under (camera in water) | 2.74 | 4.26 |
| m4-up-water (pool seen from above) | 2.41 | 3.88 |
| m4-cost-ice / glass / window / refract / pond / ocean | 1.31 / 0.98 / 0.93 / 0.72 / 0.45 / 0.91 | 2.8 / 2.4 / 2.3 / 2.1 / 1.8 / 2.5 |
- Taking `waterTransmit` out (the sun ray's loop of closest-hit rays through water) removes about half the shade time in the water scenes
  (underwater 2.84 -> 1.49, pool 2.51 -> 1.31, ice 1.39 -> 0.79), so shadow rays through water cost more than the walk itself.
- Folding it into the sun ray (collect Fresnel, tint and path length per water candidate, no extra rays; branch `water-sunray`) gave
  -0.4 to -0.5 ms in water scenes and +0.15 to +0.27 ms in dry ones (cave, lights, night): the shader's register use grows. Not merged.
- Reading triangle data per candidate is the cost, not the rays: a handler with no loads reached 1.5 ms underwater. A per-instance
  "pure water" flag from the CPU side (no loads in the shader) is the next step if wanted.
- Gotcha: shade.comp is sensitive to code shape. One cave scene moved 5.3 -> 3.2 ms with an unrelated edit; compare variants in one
  session, with the committed shader in the same run, never against numbers from another day.

### Stacked refractions, the user's spot (431 108 338 looking down, scene `m4-cost-stack`, 2026-12-22)
Water, glass and ice sheets cover nearly every pixel there, so almost every pixel walks through two or more refracting entries, and the
frame took 12.1 ms (shade 9.6 to 11 ms) against 6.6 ms of shade with the layer cap at 0. Ablations (shade ms): layer cap 0 6.6, 1 8.4, 2 9.8,
4 about 11, 8 11.2; walk end points not shaded 5.0; reflections off 9.6; walk of 8 iterations instead of 24 10.6; water transmittance
at the first vertex off 8.6. The end point's full path (sun, 256 lights, then a bounce ray with a second light pass) is what costs.
- `DEEP_WALK = 2` (shade.comp): an end point reached after two or more refracting entries is shaded without its bounce. Not in the
  reference render or the furnace test. Same-session A/B, shade ms (head -> now): stack 9.6-9.8 -> 6.7 (frame 12.1 -> 9.1), glass 1.37 -> 1.30,
  ice 2.19 -> 2.04, others and the dry scenes unchanged (forest 8.93, cave 3.04, pool 2.71, underwater 3.13).
- Look: the sky light that the bounce brought to shadowed texels seen through a stack goes (leaf shadows on the ground under it turn from
  brown-dark to navy-dark); sun and lights are unchanged. A cap of 1 entry reached 5.7 ms but also changes every pond and window.
- Not kept: starting the walk from the G-buffer hit (no gain inside the noise); folding water into the sun ray (branch `water-sunray`).
- Gotcha: a `SortTransparencyTask` for a section with no sort state threw in a builder thread (NullPointerException), which killed the thread;
  after a few the world stopped meshing and the bench hung with no output (it shows after rig scenes with glass). Now the task is cancelled.
