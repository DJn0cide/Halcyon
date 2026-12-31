# W1 Air: haze that follows the weather (2026-12-25, branch `air`)
Design and plan: `docs/superpowers/` of Geoforge, `2026-12-25-weather-*`. Built together with Geoforge's branch `weather` (its `docs/files/Weather.md`). Numbers: `debug/air/profile.md`.
Replaces the coarse table of `far_air.comp` (32 x 32 x 32). Colours, curve and the gentle beginning over loaded chunks are as before (`../M7/far-land.md`).

## Who does what
| Part | Job |
|---|---|
| `api/WeatherSource` | the state of the air, 22 values a place; other mods answer it (entry point `halcyon:weather`). No Minecraft class in it: Geoforge compiles against a copy, **keep both identical** |
| `WeatherGrid` | asks for three squares of 64 x 64 points (256, 1,024, 4,096 blocks apart), for the mark before and the mark after now (10 s), on its own thread; blends by the clock, or over 2 s after a jump |
| `HazeModel` | air to haze: how much, over which height it thins, from which ground on |
| `HazeAir` | the two marks as images on the card; where the squares lie (`farparams.glsl`, `weather`) |
| `HazeSun`, `far_sun.comp` with `HAZE` | from which height on the sun clears the land, 256 x 256 spots to the end of the reach; 32 rows a frame into the image not being read |
| `far_air.comp`, `airgrid.glsl` | the haze itself: 160 x 90 directions (haze quality High; `clouds.md`, Settings), 64 slices that widen with distance (90 blocks deep at 250, 1,400 at 16,000); looking down from high up part of them close in on the ground instead (`airslices.glsl`), plus the light on a block's six sides (in the open, and under the clouds: `whole-sky.md`) and what the sky needs |

## How it looks right
- **Shadows:** three looks a slice into the sun table, so mountains darken the haze behind them. Only the straight sunlight is shaded.
- **Sky:** its table holds plain air. The last layer of the grid says what to add and what share of the sky stays, or an edge would show where land meets sky.
- **Extra haze dims the sun** on its way down (`throughHaze`); what it takes comes back from all sides (`spread`), less for a low sun. Without this the glow grew too bright, and noon haze too dark.
- **Amount:** 4 times the sky's own dust on an ordinary day (60 % humidity), up to 14 times when damp, more over plants, windy sea and dry ground, half in frost. `HazeModel.ORDINARY` turns all of it.
- No weather known (no Geoforge, Nether, End): plain air as before, faded over 2 s.

## Gotchas
- Both weather images are cleared when they are made: the haze blends the two from the first frame on, and what the memory held before (inf, NaN) stayed in the upscaler's history as a black picture.
- `MIE_ABS` was 0.00444: that is scattering **and** absorption. Dust swallowed half of the light, thick haze looked like smoke. Now 0.000444; plain skies are a little brighter at the horizon.
- Damp counts only to 95 %: every other night the air at the ground is saturated, but in a shallow layer. That is fog (W4), not haze up to 1.5 km.
- **Rings on the sea from space** (user, 2026-12-31): the haze over the sea is a skin some hundred blocks thick, the slices there were up to a thousand deep. `airWay` finds where the ray meets the ground. Whoever reads the table by distance takes `airSlice`, never a formula of its own. Only from high up (blended in from 400 to 1,500 blocks): lower down the way to the ground jumps at eye level from one row of the table to the next, and that drew a line across the horizon.
- Includes go one level deep: `airgrid.glsl` is included by the shaders themselves.
- In fast flight a new grid was asked for every frame and never shown until `askedAnew` (`WeatherGridTest.flight`).
- Tests: scenes `air-ridge` (sun behind peaks), `air-noon`; `@weather=off` or `@weather=damp:0.95;wind:3;temp:12` (also `-Dhalcyon.weather=`): the same air everywhere.

## Left
Trees, houses, lamps and the finer grid near the camera: `fog.md`. Water and glass that mirror the sky show it without the haze's shadows. The sun on the ground is not dimmed by the haze.
