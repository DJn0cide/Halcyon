# W5 Rain and storms, second version (design approved 2026-12-26)
Design: `docs/superpowers/specs/2026-12-26-rain-design.md` of Geoforge (rain is air first, drops second). The first version's drops looked like hard lines and dots and were rejected.
Steps, each ending with the user playing it: 1 falling layers, 2 rain mist + materials + rainbow + lightning, 3 splash mist, 4 wet ground. Sections below marked "first version" go with their step.

## Falling rain and snow (step 1: `precip.comp`, `RainPass`; setting "Rain and snow", High)
- While something falls, `precip.comp` is the display pass instead of `tonemap.comp`: upscaled picture, layers, exposure, tone curve. A dry day costs nothing. `RainBelowCloudsM` keeps the game's rain picture off.
- How hard: `WeatherSource.RAIN` at the camera, eased over 2 s; nothing below 0.05. Rain or snow per column by the biome.
- A layer is a distance from the eye (High 2, 4, 8, 16 blocks; Low 2 and 8). Upright planes fixed in the world, across x and across z, the two nearest blended, so walking moves them and none pops. One streak or flake in a cell of a plane.
- Wind shears the planes, about a height that follows the eye slowly, so a jump does not shift the rain. It is the plants' wind: each layer takes their gust (`swayGust` of `sway.glsl`) where the ray meets it, so rain in one direction leans more than in another. On top, waves of restless air push drops and flakes to and fro (flakes by a quarter block, in calm air too), and every column has its own fall speed (rain 6 to 11, flakes 0.75 to 1.75). Rain leans as if it fell 6 blocks a second (at most 45 degrees), flakes 1.25 (at most 63). The same gusts thicken and thin the fall in moving sheets.
- Hidden under roofs (a table of 64 x 64 open heights) and behind land; through glass and water the limit is what lies behind.
- Light: the near fog grid where it exists (sun shadow, sky, lamps: while something falls its rays look for lamps), else the sky's brightness and the column's lamp light. A drop shows what is around the place behind it, plus that light. A rain streak also bends the picture: across it, what is behind is read a few pixels aside (no refraction rays; one more read where a streak lies).

## Rain and snow in the air (step 2: `rainair.glsl`, `near_air.comp`, `curtains` of `cloudmarch.glsl`)
- Materials: rain sends light strongly forward (two lobes, a floor), snow nearly evenly, hides 1.4 times as much and has weak swathes. Snow by the temperature at the camera (all below -1 C, none above 2), one share for everywhere.
- Close by (256 blocks, the fog grid): by the rain or snow at the camera, 0.002 a block in heavy rain (0.7), falling to 0.0008. Under a thunderstorm the rain counts triple (`RainPass.misty`, `cloud_map.comp`), so its mist is some nine times as thick. It grows with the square of the intensity (`mistOf`): a drizzle hardly mists, a downpour twice as much; far off the same by the rain under each cloud (the cloud map's wet channel holds the rain itself). Sheets 10 to 16 blocks wide travel with the wind, with pulses running down them 9 blocks a second (`rainCurtain`). They are read at one place per stretch of a ray (22 and 70 blocks off): summed along the way they would even out. Thins out at the lowest clouds. Lamps, sky, sun and the bow light it.
- Where: out of doors wherever the sky is seen; in rooms within 48 blocks while the eye is within 8 to 24 blocks of the open height at its column (`RainPass.shallow`); not in caves. Follows "Fog and light shafts" (Off: none close by).
- Far off: shafts from the feet of wet clouds, as before in shape (16 looks at places fixed along the ray), now of the same materials; they begin at 256 blocks where the grid holds the rain. Darker than the sky behind (under their cloud), with shafts and gaps hundreds of blocks wide that lean with the wind, read once a ray at 1,500 blocks, so long steps do not average them away.
- The bow (42 and 51 degrees): close by and far off, only where the sun reaches the drops and in the share that is rain.
- Lightning: a strike is also a lamp in the near grid (`strikeLight`); the glow inside clouds and far mist stays in `cloud_lay.comp` (it must come after the frames are collected, or a flash smears).
- Numbers come to the shaders in `FarParams` (`rainAir`, `rainFall`, `strike`; `RainPass.air`), one frame behind.

## Splash mist (step 3: `precip.comp`, "Rain and snow" High)
- A first pass at half the picture's size (`SPLASH` variant, image `mist` of `RainPass`) walks the ray column by column, up to 32 blocks, through the 0.6 blocks above what each open column's rain hits. The display pass lays it over the picture, under the falling drops.
- Puffs: two layers of 2D value noise about 2 and 1 blocks wide, soft (never fully clear), carried by the plants' wind at its true speed; the finer also creeps, so shapes change in still air. No height and no time in the noise: a height made it fall, a time axis made it pulse between two looks.
- Snow drifts only from 6 to 11 blocks a second of wind, in streamers along it.
- Bright flecks where drops burst, within 24 blocks, on the pixel's own hit.
- The column table holds where rain hits inside the highest block (sixteenths: slabs, paths, water).
- Gotcha: a half-size march inside the display pass's 8x8 group saves nothing (one wave runs as long with 16 lanes as with 64): it needs its own dispatch.

# Kept from the first version (2026-12-25)
## Wet ground (`soak.glsl`, `RainPass.soak`; setting "Wet ground", On)
- How wet: rain at the camera's place now and every 30 s back to 5 minutes (`HazeAir.soaked`), so it wets in half a minute, dries in five, and is the same after a rejoin. Snow does not wet.
- Where: under open sky (a table of 256 x 256 open heights around the camera; further off all is open). Written into the G-buffer by `primary.comp`, so light, reflections and denoiser agree; flag 32 in the ids makes `shade.comp` read the pixel's own material.
- Darker and smoother; puddles on flat tops from noise; drops ring in them while it rains. Not mobs, water, glass, glowing blocks.

## Lightning (`Lightning.java`)
- The game's bolts (drawn by the game, with damage) and, from 200 to about 6,000 blocks, strikes of storms that are only seen and heard: a die per cell of 4,096 blocks and slot of 4 s against the storm's strength at up to three places of it, a function of place and time, so the same for everyone. One weather question a frame. By calculation: a storm all around (`/weather thunder`) strikes 0.8 times a second within 6 km, a storm 2 km across about every 20 s.
- Light comes after everything that collects frames: the glow inside the cloud in `cloud_lay.comp` (and the lamp in the near air, above), the open land and the bolt in `flash.comp` (only while one is lit). Land under a roof stays dark within the column table; farther off only when the eye itself is under open sky.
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
