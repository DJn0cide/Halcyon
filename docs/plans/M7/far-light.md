# Far terrain T3: light and stability (plan, 2026-12-23)
Goal (`ModCreation/docs/far-terrain-plan.md`): mountains shade the land near and far, far land in water and glass, far lamps by night, a calm picture in motion. All of T3 with the far
pass within 2 ms, flicker as low as near terrain. Branch `far-light`. How far land is drawn: `far-land.md`.

## Baseline (`main` 5bf7e09, RX 9070 XT, 1440p, FSR Quality, denoiser; label `t3a`)
| Scene | Shows | Frame |
|---|---|---|
| `far-dusk` (12300), `far-dawn` (400) | loaded land stays sunlit behind far mountains | 3.64, 3.69 ms |
| `far-mirror` (just above a lake) | the lake mirrors loaded chunks only, not the shore behind them | 6.03 |
| `far-rim` | grey line where loaded water ends | 4.31 |
| `far-lamps`, `far-night` (18000) | far lamps are dots that light nothing | 3.54, 2.94 |
| `far-walk`, `far-walk-snow` | terraces of far slopes become moving stripes (`breathe.py`) | - |

## Steps, each measured alone
1. **Sun over far land (S1).** Not a ray per pixel: a small table around the camera holds, per spot, the height from which the lower and the upper edge of the sun clear all far land.
   One march per edge along the height pyramid, leaving out chunks that are in the scene (their own rays do those). The shading reads it wherever it asks for the sun: surfaces,
   water, bounces, radiance cache. Between the two heights: penumbra, without noise. Below: no sun ray at all, so it saves time there.
2. **Far land behind water, glass and mirrors (S2).** A ray that leaves the loaded chunks goes on through the columns, with the light of `far.comp` (shared file). Water columns are
   clear to a ray that is in water: that closes the grey line. Its distance goes to the denoiser and to the motion of the pixel.
3. **Lamps (S3).** What a glowing block gives the columns around it, worked out once when a tile is laid out, kept per column. No rays.
4. **Calm (S4).** Where a step of the land is smaller than a pixel, a slope gets the mean light of its tops and sides by the share of each that is seen, instead of whichever the ray met.
   Then trails and flicker in flight, and the missing village tower.

## Not in T3
Shadows of loaded builds on far land (T4: real chunks). Bounce rays through far land. Settings (T6).
