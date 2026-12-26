# W2 First clouds: the low layer, its shadows and its grey light (2026-12-25, branch `clouds`)
Design and plan: `docs/superpowers/` of Geoforge, `2026-12-25-weather-*`. How often and how big: Geoforge's `Weather` (`docs/files/Weather.md`). Numbers: `debug/clouds/profile.md`.
Only with Farfield, in a world with air. Nothing runs when no weather in reach has clouds.

## Who does what, in the order of a frame
| Part | Job |
|---|---|
| `CloudModel` | the air's 23 values to the clouds' 20 (cover, base, thickness, how restless, lid, rain, wind that carries them, lean; the layers above, `whole-sky.md`); on the worker of `WeatherGrid`, into rows 64 to 383 of the weather's images |
| `CloudNoise`, `CloudShapes` | flat noise of the maps; the table of shapes, `clouds/shape.png`, made by `tools/clouds/shapes.py` or painted by hand (how: top of that file) |
| `cloud_noise.comp` | once: billows and small detail, 128 x 128 x 128 |
| `cloud_map.comp` | three maps of 512 x 512 around the eye (32, 128, 512 blocks a pixel): how strong the cloud is, base, thickness, shape. 32 rows a frame |
| `cloud_light.comp` | 256 x 256 x 32 slanted columns a map: how much cloud lies between a place and the sun or moon. 16 rows a frame into the volume not being read |
| `sky_picture.comp` | the whole sky for water, mirrors and the light on the land: `whole-sky.md` |
| `cloud_march.comp`, `cloudmarch.glsl` | after far land: one ray in four of the clouds' picture (its size: the Cloud resolution setting). Long steps, one back, then fine ones; ends at the land |
| `cloud_build.comp` | the other three from the last picture, by the cloud's distance and the wind, held within what the rays around see |
| `cloud_lay.comp` | over the picture before the upscaler, with the air before the cloud from the haze's grid. Against the sky by the card's own filtering |
| `cloud.glsl`, `cloudshade.glsl` | what cloud there is at a place; what light arrives at a place |

## How a cloud is made
Strength on the map (0.5 at a base's edge) -> lean with the wind, by height only -> heads and detail move the edge, in blocks: sideways through the strength (its fall a block is in map B), upward through the height; the foot of a heap stays flat, a deck hangs down unevenly -> the table says from it, height, restlessness and lid how dense it is. The strength comes from
the cover: `0.5 + 0.24 * (noise - cut)`, so the share of the sky is exactly the cover. Two patterns of 30 minutes overlap, each carried by the steady wind: a place keeps its cloud, nothing is drawn out, nothing pops.

**Detail is approved** (user, 2026-12-25, pictures of `look3`): `BILLOW_BLOCKS` 170, `TALL_BLOCKS` 420, `DETAIL_BLOCKS` 50, and the outline's firmness 2.4 in `cloudDensity`. Do not change them without asking.

## Light
- Sun or moon: a few places on the way to the next height the volume of light keeps, and exactly there the volume (`cloudAbove`): read between two heights it draws stripes, at sunset they lie 700 blocks apart along the light. Every step along the ray looks at other places on that way (`spot`), or the edges of shade are grainy. Two phases, and what has been scattered so often that it comes from everywhere (`1 / (1 + 0.11 * thickness)`).
- **A low sun** (more than 250 blocks along the light between two heights) needs more, or a tall cloud shows a stripe at every height: each look reads its own place in the maps (`cloudPlace`), and the way goes on to the next height, the first counting less and less as it comes near. Clouds Low leaves this out.
- **Dusk and dawn:** `lightAt` gives the sun by height and place, so the planet's shadow climbs up through the clouds, and far ones toward the sunset shine longest. The volume changes from sun to moon when a cloud at the top of all loses the sun (`CloudPass.turn`). Around that both lights fall on every cloud, by half its column instead of the volume (`own` is 0 at the change), so nobody sees it.
  The land loses the sun earlier: from then until the change `cloudShade` gives the mean of the cover (`onLand`, `cloudSpan.w`).
- **Mountains shade clouds:** the haze's table of land shadows (`hazeshadow.glsl`, `HazeSun`), read at every place that is lit.
- **Sky and ground** light a cloud from straight up, from the sides and from below; only the sky above made it beige by day and orange at dusk. Sky light is made half grey first, or thick clouds show blue streaks. A low sun shines full on the side of a heap, but grazes a layer.
- On the land, far land and in the haze: times `cloudShade`. The radiance cache follows by itself.
- **Grey sky:** since W3 from the picture of the whole sky (`whole-sky.md`); `cloudGrey`, one even grey for everything in sight, is what is left where there is no picture.

- Deep in a cloud (under `DEEP` of the light left) a sample is not lit anew: what the one before sent.

## Without an upscaler
Nothing collects frames then (`UpscalePass.collects`): the rays' noise and the fog's stays the same every frame, and at half resolution `cloud_lay.comp` blends over more rays, or thin edges show as dots. At three quarters and full it does not: that blur was most of why clouds looked low-resolution.

## Close by and behind leaves
- **Behind leaves:** a rebuilt cloud pixel without a distance of its own counted as standing before everything, so white clouds bled over leaves. `cloud_build.comp` now takes the distance of the clouds around, `cloud_lay.comp` lays none before the land without one.
- **Inside a cloud** (within 256 blocks): the near grid of the fog draws it (`near_air.comp`, build `CLOUDS`; `CloudPass.closeBy`), and `cloud_march.comp` begins where that ends. Close to the eye it is thinner and in wisps. `@clouds=3`: the old way, to compare.
- There the grid's rays bring lamps and whether a tree or a house stands before the sun (`gSunHere`), nothing else: how much cloud and mountain lies before it is worked out in `near_air.comp`, as it would count twice.
  Their places and directions come in even steps (Roberts' sequence), not by chance.

## Towers and the layers above are one cloud
- `cloud_map.comp`, `fedBy`: around a tower the middle layer closes (750 blocks), and from its head the high one spreads with the wind (above 6 in map C: the anvil, `highCloud`).
- `cloud.glsl`, `joins`: the heads of a tower grow where it passes the middle layer.
- `cloudmarch.glsl`: the middle layer is laid in pieces, before a tower and after it. As a whole at one distance it was cut off along every tower's outline.
- `veil.glsl`: its underside is ragged (`middleRags`) and its height wanders (`middleLift`, for flat looks only): one height is a ruler's line across the tower. Near towers it is as grey below as they are (`deep`).
- Light on towers is read at two heights of the volume along the ray of light and blended, or their sides show bands.

## Settings (page Sky)
`SkyQuality`; saved, `-Dhalcyon.cloudQuality`, `-Dhalcyon.cloudResolution`, `-Dhalcyon.hazeQuality`, bench keys of the same names. High is what everything here was made and measured with; costs: `debug/clouds/profile.md`.
- Clouds: Off; Low half the steps, without the second height; Medium 0.7 of the steps; Ultra a ray for every pixel of the clouds' picture.
- Cloud resolution: the clouds' picture per side of the screen's (of the upscaler's input): Half, Three quarters (default), Full. Under a sky full of clouds at 1440p the march takes 1.0 / 1.5 / 2.1 ms (`debug/cloud-sharp`). Rain curtains and far fog are on the same rays, so it sharpens them too. The march, build and lay shaders take `per`, screen pixels per cloud pixel.
- Haze: directions x looks for the sun on each piece of the way: Low 96 x 54, 1; Medium 128 x 72, 2; High 160 x 90, 3; Ultra 240 x 135, 5. The 64 distances stay, all lookups count on them.

## Rain and snow
Halcyon's own since W5 (`rain.md`): drops near the camera; rain, fog and the rainbow in the march of `cloudmarch.glsl` (`softUpTo`), one air with the clouds. The game's rain picture is off (`RainBelowCloudsM`).

## Gotchas
- **The eye's place in a noise wraps**, so it may only be multiplied by whole numbers: at 0.29 every tower changed its shape at each line of 1,024 blocks. The heads of towers have their own place, `cloudDrift.zw`, repeating after 3,520 (`CloudPassTest.headsKeepTheirPlace`).
- **Steps must not depend on the land's distance:** cut there they were short below the horizon and long above, and drew it as a line through a cloud.
- Clouds hang over `LOWLAND`, the low land for 8,000 blocks around, and climb a mountain by a fifth of its height (`CloudModel.CLIMB`). Over the mean height of the place they rose with it, and no peak ever came through.
- `cloud_light.comp` takes an even number of looks: what it keeps belongs to the middle of a layer.
- The parameters describe the volume of light read **this** frame: the finished one is swapped in at the start of the next (`swap`).
- A map pixel stands for the world place nearest the eye (it wraps), so nothing moves with the camera; the outer 4 % are never read, they may be old.
- Carving density at the edge makes blobs without outlines; move the edge. Moving it only sideways leaves smooth domes: strength hardly changes in a cloud's middle, so heads must push the top up as well.
- Heads are `1 - distance squared` to scattered points: round on top, sharp hollows. Plain distance gives cones. Towers read the same noise once more, 3.4 times as large.
- A storm covers 72 % of its sky, not all: cells beside each other. Fully covered, it is one block with the outline of the storm.
- `cloudHead` tells the march whether it is on a head or in a hollow: less light finds its way into hollows.
- Heads need headroom: where the table ends, a pushed-up top is cut flat. `room` in `cloud.glsl` lowers the whole shape by what the heads can add.
- The light far into a cloud is read from the next coarser map: from the finest, neighbouring columns of a tower differ and draw stripes down its side.
- To tune shapes: `./gradlew cloudPreview -q -Pscenes="fair tower"` (`CloudPreview.java`) draws the same clouds without the game, in seconds instead of a queue turn.
- Includes go one level deep: `cloudshade.glsl` before `cloud.glsl`.
- The light's way is never flatter than 4 degrees (`FLATTEST`), or a column would leave the map.
- Tests: scenes `sky-*`; `@clouds=0` (none), `@clouds=2` (a ray for every pixel); fixed weather with `sx, sz, spot` makes a storm that stands alone. `-Dhalcyon.cloudSteps=2`: twice the steps, to compare.

## Left
W6 finish. Fine diagonal hatching in clouds near the horizon (there without rain curtains, too). Far bright rims show a fine grain at half size: searching the edge to an eighth of a step, and more places in it, cost 0.1 ms and were no better.
