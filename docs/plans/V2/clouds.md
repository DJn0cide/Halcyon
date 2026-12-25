# W2 First clouds: the low layer, its shadows and its grey light (2026-12-25, branch `clouds`)
Design and plan: `docs/superpowers/` of Geoforge, `2026-12-25-weather-*`. How often and how big: Geoforge's `Weather` (`docs/files/Weather.md`). Numbers: `debug/clouds/profile.md`.
Only with Farfield, in a world with air. Nothing runs when no weather in reach has clouds.

## Who does what, in the order of a frame
| Part | Job |
|---|---|
| `CloudModel` | the air's 22 values to the clouds' 12 (cover, base, thickness, how restless, lid, rain, wind that carries them, lean); on the worker of `WeatherGrid`, into rows 64 to 255 of the weather's images |
| `CloudNoise`, `CloudShapes` | flat noise of the maps; the table of shapes, `clouds/shape.png`, made by `tools/clouds/shapes.py` or painted by hand (how: top of that file) |
| `cloud_noise.comp` | once: billows and small detail, 128 x 128 x 128 |
| `cloud_map.comp` | three maps of 512 x 512 around the eye (32, 128, 512 blocks a pixel): how strong the cloud is, base, thickness, shape. 32 rows a frame |
| `cloud_light.comp` | 256 x 256 x 32 slanted columns a map: how much cloud lies between a place and the sun or moon. 16 rows a frame into the volume not being read |
| `cloud_march.comp` | after far land: one ray in four of the half-size picture. Long steps, one back, then fine ones; ends at the land |
| `cloud_build.comp` | the other three from the last picture, by the cloud's distance and the wind, held within what the rays around see |
| `cloud_lay.comp` | over the picture before the upscaler, with the air before the cloud from the haze's grid |
| `cloud.glsl`, `cloudshade.glsl` | what cloud there is at a place; what light arrives at a place |

## How a cloud is made
Strength on the map (0.5 at a base's edge) -> lean with the wind, by height only -> billows and detail move the strength -> the table says from it, height, restlessness and lid how dense it is. The strength comes from
the cover: `0.5 + 0.24 * (noise - cut)`, so the share of the sky is exactly the cover. Two patterns of 30 minutes overlap, each carried by the steady wind: a place keeps its cloud, nothing is drawn out, nothing pops.

## Light
- Sun or moon: exactly along the slanted column (`cloudAbove`), two short steps near the place for the relief, two phases, and what has been scattered so often that it comes from everywhere (`1 / (1 + 0.11 * thickness)`).
- On the land, far land and in the haze: times `cloudShade`. The radiance cache follows by itself.
- **Grey sky** (`cloudGrey`): the share of cover over the camera replaces the open sky by an even grey one, `CloudPass.through` of all light. One number for everything in sight, fading out up through the cloud.

## Gotchas
- The parameters describe the volume of light read **this** frame: the finished one is swapped in at the start of the next (`swap`).
- A map pixel stands for the world place nearest the eye (it wraps), so nothing moves with the camera; the outer 4 % are never read, they may be old.
- Carving density at the edge makes blobs without outlines; move the strength.
- Includes go one level deep: `cloudshade.glsl` before `cloud.glsl`.
- The light's way is never flatter than 4 degrees (`FLATTEST`), or a column would leave the map.
- Tests: scenes `sky-*`; `@clouds=0` (none), `@clouds=2` (a ray for every pixel); fixed weather with `sx, sz, spot` makes a storm that stands alone. `-Dhalcyon.cloudSteps=2`: twice the steps, to compare.

## Left
W3: middle and high clouds, storm towers with anvils worth the name, clouds in water and mirrors, their own motion for the upscaler, a wider sun under thin cloud. W4 fog, W5 rain.
