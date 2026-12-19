# 4.1 Water and glass in the path tracer
Code: `shade.comp` (`transparentWalk`, `shadePath`, `waterTransmit`), `ShadePass.java` (flags bit 1 = camera in water, `layers`).
Dev flag: `-PhalcyonWaterLayers=<n>` (default 4; 0 = water and glass act as opaque surfaces again).

## What happens per pixel
- A pixel whose first hit is water or glass, and every pixel while the camera is in water, is re-traced by the shade pass itself (the G-buffer's
  first hit is not used): a **transparent walk** from the camera, at most 24 steps.
- **Water surface:** Fresnel (exact, unpolarised, IOR 1.333) picks reflect or refract (probability = F, so no weight); Snell refraction, total internal
  reflection falls out of the same formula. The medium toggles on `front` face (self-correcting if a surface is missed). Inside water the light is
  absorbed by Beer-Lambert from the material row (`exp(-sigma * distance)`, water sigma (100,20,8)/255 per block).
- **Glass and ice:** front faces tint by the texture (`mix(1, albedo, alpha)`), a Fresnel share (IOR 1.5) reflects, the rest passes straight (no bending:
  panes are thin). Clear parts of a pane (alpha < 0.02) cost no layer.
- A crossing counts against the cap (`layers`, 4) on the way in only; past the cap water and glass are skipped (the ray goes through).
- An opaque hit ends the walk with the full path (`shadePath`: sun, block light, bounces) started in the medium the ray is in, so the sun ray of the
  first vertex pays water absorption and glass tints too (`waterTransmit`). A miss shows sky and celestial bodies.
- Sun rays of any vertex (also non-water pixels) pass through water and glass with the same absorption/tint, so a pool shades its floor.
- Furnace mode: no absorption, no tints; energy must stay 1.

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
