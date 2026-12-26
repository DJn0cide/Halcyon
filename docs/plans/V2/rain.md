# W5 Rain and storms, second version (design approved 2026-12-26)
Design: `docs/superpowers/specs/2026-12-26-rain-design.md` of Geoforge (rain is air first, drops second). The first version's drops looked like hard lines and dots and were rejected.
Steps, each ending with the user playing it: 1 falling layers, 2 rain mist + materials + rainbow + lightning, 3 splash mist, 4 wet ground. Sections below marked "first version" go with their step.

## Falling rain and snow (step 1: `precip.comp`, `RainPass`; setting "Rain and snow", High)
- While something falls, `precip.comp` is the display pass instead of `tonemap.comp`: upscaled picture, layers, exposure, tone curve. A dry day costs nothing. `RainBelowCloudsM` keeps the game's rain picture off.
- How hard: `WeatherSource.RAIN` at the camera, eased over 2 s; nothing below 0.05. Rain or snow per column by the biome.
- A layer is a distance from the eye (High 2, 4, 8, 16 blocks; Low 2 and 8). Upright planes fixed in the world, across x and across z, the two nearest blended, so walking moves them and none pops. One streak or flake in a cell of a plane.
- Wind shears the planes, about a height that follows the eye slowly, so a jump does not shift the rain. It is the plants' wind: their gusts at the camera (`SwayWind.gust` = `swayGust` of `sway.glsl`, taken on over about a second) and their flutter. Rain leans as if it fell 6 blocks a second (at most 45 degrees), flakes 1.25 (at most 63). The same gusts thicken and thin the fall in moving sheets.
- Hidden under roofs (a table of 64 x 64 open heights) and behind land; through glass and water the limit is what lies behind.
- Light: the near fog grid where it exists (sun shadow, sky, lamps: while something falls its rays look for lamps), else the sky's brightness and the column's lamp light. A drop shows what is around the place behind it, plus that light. A rain streak also bends the picture: across it, what is behind is read a few pixels aside (no refraction rays; one more read where a streak lies).

# First version (2026-12-25)
## Curtains and rainbow (`cloudmarch.glsl`, `curtains`)
- Shafts below the feet of wet clouds, 16 looks between 64 and 16,000 blocks at places fixed along the ray, so nothing flickers. They trail behind their cloud as the wind leans it. Grey of the sky around, the sun or moon through the volume of the clouds' light, and the bow (42 and 51 degrees) where the sun reaches the drops.
- Only when some cloud in reach is wet (`fp.veilOn.w`): a dry day costs nothing.

## Wet ground (`soak.glsl`, `RainPass.soak`; setting "Wet ground", On)
- How wet: rain at the camera's place now and every 30 s back to 5 minutes (`HazeAir.soaked`), so it wets in half a minute, dries in five, and is the same after a rejoin. Snow does not wet.
- Where: under open sky (a table of 256 x 256 open heights around the camera; further off all is open). Written into the G-buffer by `primary.comp`, so light, reflections and denoiser agree; flag 32 in the ids makes `shade.comp` read the pixel's own material.
- Darker and smoother; puddles on flat tops from noise; drops ring in them while it rains. Not mobs, water, glass, glowing blocks.

## Lightning (`Lightning.java`)
- The game's bolts (drawn by the game, with damage) and, from 200 to about 6,000 blocks, strikes of storms that are only seen and heard: a die per cell of 4,096 blocks and slot of 4 s against the storm's strength at up to three places of it, a function of place and time, so the same for everyone. One weather question a frame. By calculation: a storm all around (`/weather thunder`) strikes 0.8 times a second within 6 km, a storm 2 km across about every 20 s.
- Light comes after everything that collects frames: the glow inside the cloud in `cloud_lay.comp`, the open land and the bolt in `flash.comp` (only while one is lit). Land under a roof stays dark within the column table; farther off only when the eye itself is under open sky.
- Thunder comes late by the distance. The game's "Hide Lightning Flashes" takes the glow away, not the bolt.
- Bench: `flash:1,sx:..,sz:..` in the weather holds one flash (scene `rain-flash`).

## Gotchas
- Cell widths and plane spacings are powers of two and the planes are counted from multiples of 64 blocks, so a drop keeps its place when the eye crosses one. The clock wraps at 2,048 s: every fall speed passes a whole number of 256 rows in it.
- Three sky directions are three calls, not a loop: summed in a loop, the AMD driver made black drops at night (not a number).
- Sun and moon terms only while they are up.
- The snow scene needs a fixed temperature below 0 (`HazeAir.fixedFrost`): else the biome decides.
- A standing clock (`doDaylightCycle false`) has `WeatherGrid` ask the same moment anew every 10 s, so `/weather` still reaches the sky; with a running clock it arrives within about 20 s.
- Bench setup runs `weather clear`, which Geoforge holds: a scene without a fixed weather string sees the natural air thinned to fair weather, and nothing rains or snows into the world.
- The bench world keeps a platform high over part of the spawn: the ground under it is rightly dry (a straight edge in `rain-under`).

## Left
Rain and lightning judged in motion by the player (captures are stills); looking straight up shows few drops; an upscaler on; a server at a place where it rains.
