# Nether, End and other worlds (2026-12-24, user request)

Branch `other-worlds`, on `final-image`. User: "for the nether, just ditch sky and sun, so dont trace them, rely only on GI and emission, and for the end, draw it as if we were in
space (so with no sky no atmosphere just sunlight", and "make sure farfield works with vanilla worlds, the nether and the end".

## What is around a world (`SkyPass.Around`)
| | When | What the shaders get |
|---|---|---|
| `AIR` | the world has daylight | the Earth's sky: `plans/M3/sky.md`, `astronomy.md` |
| `NOTHING` | no daylight (Nether, caves of mods) | sun, moon and stars of strength 0: no ray goes to them, a ray that leaves the world is black. Light comes from lamps, lava and what they bounce |
| `SPACE` | the End's sky (`dimension type "effects": "minecraft:the_end"`) | black, the sun at full strength without air to redden or spread it, stars and Milky Way, no moon |

- No air: `sky.geo.x` (the eye's distance from the planet's middle) is 1e6, `space()` in `skylookup.glsl` tells by it. The sky's tables are not computed, haze is off (`FarLand.haze`).
- The End's clock always stands at noon, so its sun stands high in the south (yaw 0) and only the season moves it. Stars show when the eye is used to the dark, as at night.
- The exposure leaves the black of space out, as from high above the land (`ExposurePass`, bit 1).

## Far land
Farfield has land for every world of a game on this machine, with or without Geoforge: its `docs/any-world.md`. `FarLand.here` asks for the world one is in. `-PwithFarfield` runs
Farfield without Geoforge.

- Without a sky (`NOTHING`) a lamp in far land counts under a roof too, reaches 32 columns instead of 20, and lights roofs and walls far above it (`FAR_ROOFED` in `farlight.glsl`): lava
  seas are nearly all the light there is. Nothing stands in the way of that light, so it is a guess where the loaded chunks have the real thing.

## Checked (RX 9070 XT, 1440p, FSR Quality)
- End: works, checked by the user in the game (2026-12-24). My own pictures of it show the loaded land in sunlight under a black sky; two others caught a loading screen.
- Validation 0 from our code in all of: Nether, End, vanilla Overworld with the pack and without Geoforge, a new Geoforge world, there and back between worlds.
- Frame: vanilla Overworld 3.3 to 4.2 ms, Nether 4.6 to 5.4, End 2.0 to 2.8, new Geoforge world 3.8.
- New Geoforge world: far land complete after 14 s; 101 s until the scene settles are the game's own chunks, made for the first time (second visit: 13 s).
- `halcyon-bench` was made by an older world version than the Geoforge of now (23): far land and its loaded chunks no longer meet there. Use `geo-fresh` for how they meet.

## Fixed on the way
- A screenshot of a minimised window read images that were gone and brought the driver down. The game takes one by itself for a new world's icon. Now it is black (`ScreenshotRecorderM`).
  The bench stands still while minimised. Tried with the window minimised for 15 s.
- Window images may be read (`SwapChain`, TRANSFER_SRC): screenshots no longer raise validation errors.
