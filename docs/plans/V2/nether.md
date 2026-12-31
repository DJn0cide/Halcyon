# The Nether and the End
The user's words and the whole design: `docs/superpowers/specs/2026-12-31-nether-and-end-design.md` in the Geoforge repo. Step 1: smoke, lava. Step 2: the End.

## Smoke
A world without skylight and with a ceiling is full of smoke: thick over the sea of lava (32 blocks over the world's floor), thin under the roof, none above it.
- **How much:** `0.06 * exp(-2.1 s)` a block, s from 0 at the lava to 1 at the roof: one sees some 50, 140 and 400 blocks. `Smoke.java` and `SMOKE_THINS` in `smoke.glsl` say the same (`SmokeTest`).
- **Billows** (`smokeLumps`): two sizes of the clouds' noise, 683 and 171 blocks before they repeat, both rising (0.55 blocks a second, the small ones twice that), so they change shape. They fade out
  where steps are wider than they are. Both sizes divide 8,192 blocks, the width of the map of lava, so one number places all three.
- **Material:** keeps about half the light it meets, least of blue; sends it on mostly forward, so it is brightest looking down into the lava (`smokeForward`).
- **Biomes** around the camera, eased over seconds: basalt half again as thick, soul sand 0.6; a quarter of the fog colour the game gives the biome tints it, which covers biomes of mods.
- **Near (256 blocks):** `near_smoke.comp` in the near grid, lit by its rays (`AIR_RAYS`), which look at lamps and lava twice a frame here and keep 64 looks.
- **Far:** `cloud_march.comp` with `SMOKE`: the clouds' rays, history and laying. Its light has no rays: `smokeLit` goes by the map of open lava (`fog_ground.comp` with `LAVA`, 256 x 256 places of 32
  blocks, an eighth a frame) and the smoke below. Between 150 and 250 blocks the grid goes over to that light.
- **Mirrors and glass:** `smokeAlong`, closed form without billows.
- The map takes the fog map's place (`FogMap.view`), as no world has both.
- Setting **Nether smoke** (page Sky): Off, Light 0.45, Normal 1, Thick 1.8. Needs far land, like all fog. With "Fog and light shafts" on Low or Off there is no near grid and the march begins at the eye.

## Inside lava
`LavaPass` lays `lava_fog.comp` over the picture last before the upscaler, in any world, with or without far land. One sees a block, or five with Fire Resistance, in creative mode and as a spectator.
The glow swirls slowly; things in it are lit by it. What it hides is not shaded (`lavaHides` in `shade.comp`), and neither smoke nor the near grid is worked out.

## The End
No air, no haze; everything stands still. Dev: `-Dhalcyon.endSun=<height>,<from west to south>` (degrees).
- **Sun** 12 degrees over the horizon in the south-west, **moon** opposite, 25 up, three times as wide as in the Overworld, nine tenths lit, sending no light (`EarthPass.sky`).
- **The planet** fills 130 degrees below. Whoever made the world gives its ground (`api/PlanetPicture`, entry point `halcyon:planet`; asked in every world, so the picture is ready before the first visit);
  without one `earth.comp` makes a planet up from the seed.
  Geoforge paints it from the real biomes: top blocks and the share of ground under trees. Its colours are used as given; what they need against the blue air is done by the painter.
- **Lit once:** `earth.comp`, 96 rows a frame, then all smaller sizes: 3072 x 3072, evenly by angle from straight down, 50 MB, only while in the End. Radiance for a sun of 1.
- **Its air** is ours, four times as high and as much thinner. That is our air around a planet a quarter as large (`SMALL_PLANET` in `skycommon.glsl`), so the sky's own formulas serve.
- **Reading it:** `earthAt` in `skylookup.glsl`. It is bound where the sky's table would be, so no pass has a new binding. Eye and mirrors read size 0, light from everywhere size 7 (`EARTH_SOFT`).
- **Paid for by** what the End does not need: the haze's sun table stands still, and the tables of the air (`far_air.comp`) only run until the planet has come up. The same holds in the Nether.

## Traps
- Cells of the near grid that began in the dark stayed dark: the guard against one lucky ray compares with what was there and the sky, and here there is no sky. It has a floor now for smoke.
- One ray at a time in a cell shows as a weave when smoke fills the whole picture: a mean of nine places and a longer memory.
- The far smoke's light (`SMOKE_LAVA`) is matched to what the near grid's rays bring, in pictures (`fog=LOW` shows the far light from the eye on). The colour of lava lamps was too olive, the lava's own picture
  too red. Near light still varies by place: redder by netherrack, paler close to the lava.
- A function all variants of `shade.comp` need must stand outside the `UNDER`/`OPAQUE` branches: a variant that does not compile gives a black picture and no error in the summary.
- Test scenes: `nwoods`, `nsoul` stand on open ground. `nforest`, `nbasalt` have the eye in rock and are good for cost only.
- The smoke does not dim the light that lava throws on rock, near or far: only one of the two would have shown a seam.
- `openSky` asks whether a ray ends above the ground: never true below a floating island, so its underside stayed black. In a world without air, down is always open.
