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

## Rain and snow in the air (step 2: `rainair.glsl`, `near_air.comp`, `softUpTo` of `cloudmarch.glsl`)
- Materials: rain sends light strongly forward (two lobes, a floor), snow nearly evenly, hides 1.4 times as much and has weak swathes. Snow by the temperature at the camera (all below -1 C, none above 2), one share for everywhere.
- One rain, two ways of drawing it: the near fog grid for the first 256 blocks, the clouds' own march from there to the land (`softUpTo`: rain and fog take longer, growing steps of their own, walked up to whatever of the clouds comes next, so depth order holds). Both take the same density (`rainDensity` x `rainShafts`), the same sun through clouds and mountains, the same sky light (`rainAround` = `fogAround`), so no edge shows. Rain sends back less than cloud (`rainShade`), so curtains stand darker than what they hang from.
- Gotcha: a second march laid over the clouds' result drew the curtains in front of clouds that stood before them. Anything in the air goes into the one march.
- How much: `mistOf` (the square of the intensity: a drizzle hardly mists; a thunderstorm counts triple, `RainPass.misty`, so some nine times a heavy rain). Seen from far (200 to 1,200 blocks on) it is another curve: `curtainOf` is at least 2 smoothstep(0.03, 0.3), so a light rain (0.2) takes 1.4 times a heavy rain's old curtain, and `curtainShade` darkens it to 0.55. Rain falls from cloud of strength 0.15 up. Gotcha: lit like the air around, a curtain has the hazy horizon's brightness and cannot be seen however dense it is. Close by as at the camera; from 64 to 192 blocks over to what the cloud map has at that column, so a storm's edge is where its clouds are. 0.002 a block in heavy rain close by to 0.0008 from 160 blocks on, where a thunderstorm's nine-fold counts by its root (3 times): in full, nothing showed past a few hundred blocks. Gotcha: from high above, a humid scene puts the camera inside the cloud, and the picture is flat grey whatever the rain does.
- Shafts (`rainShafts`): three layers of value noise, hundreds, tens and a few blocks wide, stretched upright, falling 9 blocks a second, leaning with the wind, read at every cell and step; a layer finer than the spacing fades out. Gotcha: noise read once per ray at a set distance (the first try) drew rings straight up and down and painted streaks from height.
- Where: out of doors wherever the sky is seen; in rooms within 48 blocks while the eye is within 8 to 24 blocks of the open height at its column (`RainPass.shallow`); not in caves. Follows "Fog and light shafts" (Off: none close by).
- The bow (42 and 51 degrees): close by and far off, only where the sun reaches the drops and in the share that is rain.
- Lightning: a strike is also a lamp in the near grid (`strikeLight`); the glow on clouds, rain and fog of the march stays in `cloud_lay.comp` (it must come after the frames are collected, or a flash smears).
- Numbers come to the shaders in `FarParams` (`rainAir`, `rainFall`, `strike`; `RainPass.air`), one frame behind.

## Splash mist (step 3: `precip.comp`, "Rain and snow" High)
- A first pass at half the picture's size (`SPLASH` variant, image `mist` of `RainPass`) walks the ray column by column, up to 32 blocks, through the 0.6 blocks above what each open column's rain hits. The display pass lays it over the picture, under the falling drops.
- Puffs: two layers of 2D value noise about 2 and 1 blocks wide, soft (never fully clear), carried by the plants' wind at its true speed; the finer also creeps, so shapes change in still air. No height and no time in the noise: a height made it fall, a time axis made it pulse between two looks.
- Eddies a few blocks wide push the puffs about (more in restless air) and the plants' gusts thin and thicken them, so the mist never moves as one sheet.
- Strength goes with the square of how hard it rains, more under a thunderstorm (`splashStrength`). The game's own splash particles are not spawned while this draws (`RainBelowCloudsM`).
- Snow drifts only from 6 to 11 blocks a second of wind, in streamers along it.
- Bright flecks where drops burst, within 24 blocks, on the pixel's own hit.
- The column table holds where rain hits inside the highest block (sixteenths: slabs, paths, water).
- Gotcha: a half-size march inside the display pass's 8x8 group saves nothing (one wave runs as long with 16 lanes as with 64): it needs its own dispatch.

# Kept from the first version (2026-12-25)
## Wet ground (`soak.glsl`, `RainPass.soak`; setting "Wet ground", On)
- How wet: the share of the last 5 minutes it rained at the camera's place (`HazeAir.soaked`, every 30 s back), so the same after a rejoin. The ground follows slowly (`RainPass.soaking`): soaked in a minute of heavy rain, dry in five. Snow does not wet.
- Under a roof's edge (`openShare`): the share of open columns within two blocks, frayed by noise, so dry turns to wet over some blocks. A neighbour counts as roof only 1.6 blocks above the place, so a step does not dry the ground at its foot.
- Where: by open sky (a table of 256 x 256 open heights around the camera; further off all is open). Written into the G-buffer by `primary.comp`, so light, reflections and denoiser agree; flag 32 in the ids makes `shade.comp` read the pixel's own material.
- Darker and smoother; puddles on flat tops from noise; drops ring in them while it rains. Not mobs, water, glass, glowing blocks.

## Lightning (`Lightning.java`)
- The game's bolts (drawn by the game, with damage) and, from 200 to about 6,000 blocks, strikes of storms that are only seen and heard: a die per cell of 4,096 blocks and slot of 4 s against the storm's strength at up to three places of it, a function of place and time, so the same for everyone. One weather question a frame. By calculation: a storm all around (`/weather thunder`) strikes 0.8 times a second within 6 km, a storm 2 km across about every 20 s.
- Light comes after everything that collects frames: the glow inside the cloud in `cloud_lay.comp` (and the lamp in the near air, above), the bolt there too (it knows what lies before it, and draws from above the clouds as well). Gotcha: the glow goes by where the ray passes the stroke and takes its billows from the cloud around; by each pixel's own cloud distance it drew rings, with noise of its own a mottle, the open land in `flash.comp` (only while one is lit). Land under a roof stays dark within the column table; farther off only when the eye itself is under open sky.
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
