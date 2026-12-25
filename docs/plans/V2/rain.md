# W5 Rain and storms (2026-12-25, branch `storms`)
Plan: `docs/superpowers/plans/2026-12-25-weather-5-rain-and-storms.md` of Geoforge. Numbers: `debug/rain/profile.md`. Server side: Geoforge `docs/files/Weather.md`.

## Who does what
| Part | Job |
|---|---|
| Geoforge `LocalRain` | whether it rains at a place, for the game (farmland, fire, lightning, bees) and the client's rain level (sounds, splashes) |
| `RainPass`, `rain.comp` | drops and flakes within 13 blocks, over the picture before the upscaler; instead of the game's rain picture (`RainBelowCloudsM`) |

## Near rain
- How hard: `WeatherSource.RAIN` at the camera (`HazeAir.here`, fixed weather counts), eased over 2 s. Nothing below 0.05.
- Drops belong to the world: one or two lines in each column of 0.75 blocks, falling 13 blocks a second (flakes 1.1), in a space sheared by the wind, so nothing moves with the eye.
- A table of 64 x 64 columns around the camera: the height above which the sky is open (no drops below it: roofs, crowns), rain or snow by the biome, the lamps' light. Four rows a frame, all of it anew after 12 blocks.
- Lit by the sky's brightness (its soft picture), the sun or moon from behind, and lamps near the column.
- Cost: a drop is judged by where it can be on the screen before its column is read (flakes: swayed place, too).

## Curtains and rainbow (`cloudmarch.glsl`, `curtains`)
- Shafts below the feet of wet clouds, 16 looks between 64 and 16,000 blocks at places fixed along the ray, so nothing flickers. They trail behind their cloud as the wind leans it. Grey of the sky around, the sun or moon through the volume of the clouds' light, and the bow (42 and 51 degrees) where the sun reaches the drops.
- Only when some cloud in reach is wet (`fp.veilOn.w`): a dry day costs nothing.

## Wet ground (`soak.glsl`, `RainPass.soak`; setting "Wet ground", On)
- How wet: rain at the camera's place now and every 30 s back to 5 minutes (`HazeAir.soaked`), so it wets in half a minute, dries in five, and is the same after a rejoin. Snow does not wet.
- Where: under open sky (a table of 256 x 256 open heights around the camera; further off all is open). Written into the G-buffer by `primary.comp`, so light, reflections and denoiser agree; flag 32 in the ids makes `shade.comp` read the pixel's own material.
- Darker and smoother; puddles on flat tops from noise; drops ring in them while it rains. Not mobs, water, glass, glowing blocks.

## Lightning (`Lightning.java`)
- The game's bolts (drawn by the game, with damage) and, from 200 to about 6,000 blocks, strikes of storms that are only seen and heard: a die per cell of 4,096 blocks and slot of 4 s against the storm's strength at up to three places of it, a function of place and time, so the same for everyone. One weather question a frame. By calculation: a storm all around (`/weather thunder`) strikes 0.8 times a second within 6 km, a storm 2 km across about every 20 s.
- Light comes after everything that collects frames: the glow inside the cloud in `cloud_lay.comp`, the open land and the bolt in `rain.comp`. Land under a roof stays dark within the column table; farther off only when the eye itself is under open sky.
- Thunder comes late by the distance. The game's "Hide Lightning Flashes" takes the glow away, not the bolt.
- Bench: `flash:1,sx:..,sz:..` in the weather holds one flash (scene `rain-flash`).

## Gotchas
- A speed that does not fit the clock's wrap (3,600 s) makes all drops jump once an hour: the speeds are rounded to whole stretches.
- The snow scene needs a fixed temperature below 0 (`HazeAir.fixedFrost`): else the biome decides.
- Drops take the sky's brightness, not its colour: blue sky plus orange lamp made purple streaks at night that looked like invalid values.
- Sun and moon terms only while they are up: far below the land their light's table has no value.
- The three sky directions are three calls, not a loop: summed in a loop, the AMD driver made black drops at night (not a number).
- The column of a drop is looked up back along the lean from the camera-relative ray height, not the world height.
- A standing clock (`doDaylightCycle false`) has `WeatherGrid` ask the same moment anew every 10 s, so `/weather` still reaches the sky; with a running clock it arrives within about 20 s.
- Bench setup runs `weather clear`, which Geoforge holds: a scene without a fixed weather string sees the natural air thinned to fair weather, and nothing rains or snows into the world.
- The bench world keeps a platform high over part of the spawn: the ground under it is rightly dry (a straight edge in `rain-under`).

## Left
Lightning and rain seen moving (only single frames judged); an upscaler on; a server at a place where it rains.
