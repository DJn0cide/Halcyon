# The two test sizes (`tools/tests.py`)

| Run | Takes | Holds |
|---|---|---|
| `tests.py step [scene ...]` | ~50 s (one scene) | one launch: `m4-cost-f` at FSR Quality, or the scenes given |
| `tests.py milestone <label> [--against <label>]` | ~9.5-10 min | 32 picture scenes with validation, 3 of them denoised and upscaled as played (`SEEN`); a check that the sun is white and nothing under water black; 9 cost scenes once (underwater added) + 20 s flight; white furnace (+ geometry probe); comparison |

`--samples N` sets the samples per pixel of reference pictures (default 256, was 400). 2048 for a ground truth worth keeping; it
breaks the time limit. Only compare pictures taken with the same count. Current baseline: `offview`.

**Denoiser quality:** `python tools/denoise.py <label> [--refs <label>] [scene ...]` (raw, denoised and reference pictures; PSNR, SSIM, light kept). A scene with
`@still=true` is photographed at the last pose of its movement without moving. `@denoiser=off`, `@view=reference` and `@upscaler=fsr4` combine.
Scene group `hall` = the dark hall scenes `m5-hall-*` (plans/M5/repairs.md); `--fsr`, `--samples N`, `--heat` (error picture), `--validate`. It also prints specks, flicker (`@burst=6`) and
lag (`@late=N`, counted from the frame the client sees the block change or the time jump). `time-jump`, `time-jump-cave`: noon, then midnight; `night-forest`: what it should become. `m5-mobs`: many mobs, a chest and a sign.

**Noise per surface:** `python -W ignore tools/surfaces.py <label> [--refs p0] cave-berry` (a minute with `--refs`): flicker, dots and error on water, plants, flat angles and the rest,
standing still and with plants waving. `--native`: without FSR. **What just came into view:** `python tools/reveal.py <label> [--refs <label>] [scene]`: light and error by frames in view while
turning (`cave-berry-turn` fast and dark, `cave-berry-move` slow and bright); `--again` only scores the pictures. Look at both: what helps the dark one can wash out the bright one.
**Shimmer in motion:** `python tools/shimmer.py <label> [scenes]`: 9 consecutive frames at full size while the camera goes on (`@moving=true`), each against the mean of its neighbours, per tenth of the
picture. For scenes with `shotMovePerFrame` (`far-walk`, `far-walk-snow`, `far-walk-lake`); `breathe.py` there shows how the picture settles after the stop.
**Light that comes and goes:** `python tools/breathe.py <label> [scenes]`: 40 photographs over some seconds with the world running and the automatic exposure (up to 16 times brighter in dark caves:
at a fixed exposure these spots do not show), each against the median. Goal 0.0x %. With `CAPTURE_PROPS=halcyonCacheAlarm=48`: false lamp alarms (about 1 % in `live-tunnel4` is alarms in plain view).
**Radiance cache while flying:** `python -W ignore tools/spots.py <label> [--refs <label>] [scene]` (half a minute with `--refs`): share of the picture in patches too bright or too dark at the
end of a flight (`cave-dark-fly`, `cave-berry-fly`; `*-dash` over three times as fast). Moving scenes need `gamemode spectator`: else the player drifts in the reference.
`surfaces.py`, `reveal.py` and `denoise.py` take 6-bounce references; extra `CAPTURE_PROPS` are passed on. **While the radiance cache is on the reference has no lamp limit**: references
of lamp scenes older than `rad-cache` do not compare. Scene key `@cache=false`, view `cells`, `-PhalcyonCacheStats` (`plans/M5/radiance-cache.md`).
Scene setting `wind=1`: plants wave by frame number, the same way every run, and end in the pose of the reference.

## What makes it fast (bench only; play is unchanged)
- Waits end on readiness: 2 s without chunk changes (`halcyon.bench.settleMs`), then 1.5 s, everything meshed and the structures idle
  for 30 frames. `OffViewMeshing.boost` = 8 while waiting, 1 while recording. Scene `warmupSeconds` is now only an upper bound of the 1.5 s.
- Exposure snaps during a shot (`ExposurePass.snapFrames`), so a picture does not depend on how long it waited.
- Recording: 3 s (1 s in picture scenes), flights 20 s. The geometry probe runs only with `-PhalcyonBenchProbe` (the furnace launch).
- One cost pass: two passes agreed within 0.02 ms. `m46-noon`/`night` left the cost set (sky only, 0.07 ms shade).

## Noise at 256 samples (two identical runs)
MAE under 2 and PSNR over 37 dB for most pictures; cornell 4.1 / 32 dB, underwater 2.2 / 37 dB, window day 1.7 / 39 dB.
Differences above that are changes.

## Gotcha
Another program on the PC can make the denoiser 40 % slower while shading times stay the same (2026-12-22): time old and new in turn, never against an older run.
A still scene now holds its camera every frame (the mouse had turned it in two runs); moving scenes still want hands off the mouse. A picture under 20 dB: look at it before blaming the code.
Use a fresh label: pictures of an earlier run stay in its folder and scripts that take the first file read those.

The test world is persistent: a scene whose `cleanup` misses a block its `rig` placed changes every later picture (`pbr-rig`'s quartz
sat one column outside and showed up in three scenes). Check the cleanup box covers every `fill`/`setblock`.
- **Water:** `m4-cost-ocean` once spilled over the plaza (a run killed before its cleanup) and flooded every picture from 2026-12-22 00:16
  to 05:45, `m5-start` included; costs of the cave moved too (shade 2.16 wet, 3.01 dry, same code). The scene is walled in now, and
  `plaza-reset` (first in every milestone) clears the plaza and lets 3,000 ticks run so stray water drains.
- A result file has `frameSeries`: every recorded frame in ms. The cave alone and the cave after the forest differ (3.64 / 3.01): compare
  runs with the same scene list only.
- Register pressure of the shaders: `-PhalcyonPipelineStats` on a run (any `tests.capture` with props `{"halcyonPipelineStats": "true"}`) logs the compiler's `numUsedVgprs` and `scratchMemUsageInBytes` per pipeline.

- `relief*` (parallax; `@parallax=0/1/2`, 2 with silhouettes) need the packs: `-PhalcyonPacks="FPBR_Pack.zip;Vanilla Mashup 1.4.1b.zip"`. `relief` and `relief-tunnel` are references, `-live` the
  same live, `relief-tunnel-move` walks past a sunlit wall (reference: `@view=reference@still=true`), `relief-edges` holds awkward neighbours (glass, ice, water, slabs, plants).
- `ice-types*` never with `alive=1` (so not in `breathe.py`): the lantern behind the wall melts the ice and the water runs over the plaza. `breathe.py` also mixes the views of a scene that has several.
- Resource packs: test runs start without any; `-PhalcyonPacks="a.zip;b.zip"` (files of `run/resourcepacks`, the last on top) starts with those.

**Window size:** test windows have no title bar (`WindowMixin.BENCH`). With one, Windows cuts a window as large as the screen to 2560x1421, and pictures of two sizes cannot be compared
(`captures.py compare` says so in its last line; `reveal.py` and the scratch scripts do not notice).

**Far land:** every launch of `tests.py` runs with `-PhalcyonFar=false`, so pictures stay comparable, except
one (`<label>-far`): coast, mountain, flight and the pictures the player sees. After a change to `farwalk.glsl` or `FarLand` add `PICTURES` to that launch (8 minutes): only that long a run found a lost card.
`@far=0/1/2` in a scene name: none, as in the game, over the loaded chunks too. The scenes `far-*` wait until every tile is there (10 to 20 s).
`far-above`: the loaded chunks from 1000 blocks up (they were black once). `far-cavern`, `far-cavern-big`, `far-cavern-lava`: big caves going on beyond the chunks; `far-dive` flies from the sky into one. `-PhalcyonFarCaves=false`: without them.
`far-tower-build` builds a tower of concrete at 0, 0, then in a new game `far-tower` (900 blocks) and `far-tower-6k`, last `far-tower-clear` takes it down again. `-PfarfieldJar=<file>`: another build of Farfield.
