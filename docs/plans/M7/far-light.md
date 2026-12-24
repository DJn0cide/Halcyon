# Far terrain T3: light and stability (done 2026-12-24)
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

## What came out
RX 9070 XT, 1440p, FSR Quality, Halcyon denoiser. "Before" is the baseline above. Frame at the end (label `t3end`): `far-coast` 3.84 ms, `far-river` 3.94, `far-lamps` 3.77, `far-rim` 4.60,
`far-mirror` 6.29, `far-dusk` 4.34, `far-flight` 3.52; far pass 0.45 to 1.16, tables 0.04. Without far land nothing changes.
| Step | Result |
|---|---|
| S1 `far_sun.comp`, `farSun()` in `shade.comp` | 128 x 128 spots, a quarter of the rows a frame beside the shading, all of it when camera spot, tiles or loaded chunks change. A valley behind mountains at dusk is dark as in the far drawing (`far-dusk@far=2`) |
| S2 `farBeyond()` in `shade.comp`, `farlight.glsl` | `far-mirror` 6.03 to 6.29 ms, `far-rim` 4.31 to 4.60, `far-river` 3.61 to 3.94; under water (`m4-cost-under`) nothing. No grey line any more. Far lakes mirror far land, too; far water seen in water mirrors only the sky |
| S3 `FarLamps` | no measurable cost; 139 of 255 lit tiles used in `far-lamps`. A tower's lamp looks as when loaded (`far-lamps@far=2`) |
| S4 `farSteps()` in `farlight.glsl`, `throughClear()` in `far.comp` | restless pixels (`shimmer.py`) at the horizon of `far-walk-snow` 2.23 to 0.80, brightness the same within 2 %; mirrored land in `far-walk-lake` 3.9 to 1.1 % over 8. After a stop no trails (`breathe.py`: 0.00 and 0.07 %) |

- **Village tower:** not a fault. 4,520 distant structures logged, 162 of them in saved chunks: 158 have the same pieces at the same places, 85 of these at another height (mostly 1 or 2
  blocks: coarser ground). `far-village`'s village was saved before the structure fixes of 2026-12-22.
- **Lamps are found** where the sky or a neighbouring column sees them; a lamp under a roof throws nothing. Light goes through walls. Per column: colour and strength, height and distance of
  the lamps; the shader works out the rest. From 2-block columns on a lamp's reach and strength shrink, or one that a thinned template kept by chance would light a whole hill.
- **Gotcha:** a column's number is 4096 x tile + its place; mask it before taking x and z out of it (S4 first differed from tile to tile).
- **Gotcha:** the search for far land inside the loops of the two water walks took 46 registers from every pixel of water, also where it found nothing (+0.4 ms under water, +0.9 looking up).
  Both only note that the ray left and search after the loop: 237 to 179 registers, `far-mirror` 0.6 ms faster.
- Single far trees come out in another kind or colour from one start of the game to the next (seen in `far-river`): fixed after T3; where chunks exist the real trees stand (T4).
- **Gotcha:** `CAPTURE_PROPS` are separated by commas; with a blank the second one is silently lost (a "clean" validation run without validation).

## Not in T3
Far land in polished opaque blocks (metal): these rays still end at the sky.
Shadows of loaded builds on far land (T4: real chunks). Bounce rays through far land. Settings (T6).
