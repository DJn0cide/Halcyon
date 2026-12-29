# W3 The whole sky: middle and high clouds, clouds in water, soft light (2026-12-25, branch `whole-sky`)
Design and plan: `docs/superpowers/` of Geoforge, `2026-12-25-weather-and-atmosphere-design.md`, `2026-12-25-weather-3-whole-sky.md`. The low clouds and the order of a frame: `clouds.md`. Numbers: `debug/whole-sky/profile.md`.

## The two layers above
| | Middle | High |
|---|---|---|
| Height, y | 1,000, 110 thick (puffs 33: `middleTop`; higher ones look like columns from below) | 1,800, a sheet |
| Looks | fields of small puffs in rows, closing to a grey sheet as the air gets damper, as before a front | ice: fibres drawn out along the wind, hooks, thin veils |
| From the air | `HUMIDITY_MID`; closed wherever it rains | `HUMIDITY_HIGH` |
| Carried by | half low, half high wind | the high wind |

- `CloudModel.above`: the thresholds. In Geoforge's temperate lands the middle one shows 42 % of the time (33 % of it rains, 13 % are puffs), the high one 40 %; measured over 60,000 places and times, `debug/whole-sky/profile.md`.
- `VeilNoise`, `cloud_veil.comp`: the patterns, made once on the card in 17 frames: 16 directions of the wind, all sizes down to 8 pixels, so nothing glitters toward the horizon.
- Two channels each: threads and the soft bodies they lie in; puffs and the fields they stand in. Both must keep a mean of 0 and a spread of 1: `veilPreview` prints them, and the four `_SPREAD` numbers in `cloud_veil.comp` set them.
- **High clouds are see-through** (the user's wish): `highCloud` is a body times threads, 0.05 to 0.28 thick straight up. How thick and how thready changes from one part of the sky to the next.
- To tune: `./gradlew veilPreview -q -Pscenes="high:0.5 mid:0.3,rest:1,sun:8"` runs these shaders in 10 seconds without the game and writes `debug/clouds/veil.png` (`VeilPreview.java`, `tools/clouds/veil_preview.comp`). Its sky and light are made up: judge brightness in the game.
- `cloud_map.comp`, third map: strength of both, restless, the wind's direction. Patches of 24,576 and 49,152 blocks, so the cover is no even carpet.
- `veil.glsl`: how thick each is at a place. `cloudmarch.glsl`: both are worked out as a whole before the march and laid in where the ray passes them (`middleLayer`, `highLayer`). That costs almost nothing: 6 to 16 looks (fewer show as dots), not 100.
- Ice has a ring of 22 degrees round sun and moon (`ring`).
- `cloud_light.comp` starts every column with what the layers above take away: they shade the low clouds and the land.
- Fixed weather in scenes: `mid`, `top` (their humidity), `high`, `highz` (the high wind).

## The picture of the whole sky
`sky_picture.comp`, `skypicture.glsl`: the upper half of the sky with its clouds as the land under the camera sees it, 1024 x 1024 (the octahedron unfolded), one pixel in 32 a frame (its upper half, then its lower one), each mixed half with what it was. A soft copy of 64 x 64, its brightest spots held back.
- **Sharp:** water and mirrors near (`skyFrom`) and far (`farlight.glsl`). It also dims the sun, the moon and the stars there (`gSkyClear`).
- **Soft:** bounces, the radiance cache, the six sides of far land's light (`far_air.comp`, texels 8 to 13 of `AIR_SIDES`). So a grey sky is grey because its clouds are, and a gap in it lets blue light in.
- Seen from the ground under the camera, never from the camera: water below you mirrors the clouds' underside while you fly above them. Places on the clouds' other side get the open sky (`skyUnder`).
- The even grey of W2 (`cloudGrey`) is left for the frame before the first picture, for the haze's light from all sides, and when the ground itself lies above the clouds.
- That took 0.73 ms a frame at one pixel in 16 and 0.59 now; Clouds: Low always had this pace.

## Light and motion
- `sunWide` (`shade.comp`): behind thin cloud the shadow rays go to a patch of up to 6 degrees, so shadows soften before they vanish. A clear sky keeps its 0.27.
- `cloud_lay.comp` gives pixels that show mostly cloud the clouds' own motion, wind and all: the upscaler no longer smears them while you walk.

## Towers and storm tops
`tools/clouds/shapes.py`: `COLUMN` is a tower with heads all the way up, `NECK` a storm whose top spreads flat. Restlessness 0.5 to 1 blends them, so only real storms get the flat top (before, every tall cloud was a mushroom). `CloudShapesTest` holds neighbouring tiles close.
Near the eye `cloud.glsl` puts small heads (`SMALL_BLOCKS`) on the large ones, from the texel it reads for the fraying anyway: no cost.

## Gotchas
- An array of `vec4[2]` inside a function shares its type with one in the parameters, and validation refuses it (`cloudmarch.glsl`).
- `ShadePass`' descriptor pool counts its samplers from `types`: with a fixed number, two more images made the whole picture black, without a word from validation.
- The high layers wrap like the noise of the low ones: the eye's place may only be multiplied by whole numbers.
- With no low cloud in reach the volume of light still needs a height: 896 to 1,024 (`CloudPass.prepare`).
