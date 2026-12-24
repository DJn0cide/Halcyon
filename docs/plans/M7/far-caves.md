# T5: big caverns beyond the loaded chunks (2026-12-24)
Goal: a large cavern goes on past the loaded chunks, dark where it should be. How the tiles are made: `Farfield/docs/caves.md`. How far land is drawn at all: `far-land.md`.

## How it works
- **Tiles of their own.** Level 16 + l (`FarTile.CAVES`) lies under level l of the land (l = 0 to 2: columns of 1, 2, 4 blocks, 2048 blocks to every side, 640 tiles). Rock all the way up with the
  openings in it. Asked for and drawn only while the camera is below ground (`FarLand.below`: 24 blocks under it, until 8 blocks), before everything else. Above ground nothing changes.
- **Walk** (`farwalk.glsl`, `farCave`): the table of highest blocks says nothing under a roof. In its place `CaveSpace.slabs` keeps, for squares of 2 to 32 columns, the two highest slabs in
  which all columns are open: a ray inside one crosses the square in one step. Drawn over the whole screen that is 6.5 ms a frame instead of 18.
- **Out of a cave** the land's own tiles are walked first; only a ray that meets their cut side deep under the top goes on in the caves (`farlight.glsl`, `farwalk.glsl`), so sky and land show through a mouth. By the code, no picture taken of it.
- **Light** (`CaveSpace.light`, `farCaveLit`): no sky, sun or haze. A grid of places (9 x 9 a tile, 20 blocks apart in height) holds the light of all lamps up to 128 blocks off that are not
  behind rock (looks through 8-block cubes of `open`). A tile at level 0 depends on 5 x 5 tiles, above it 3 x 3; it waits until those that are wanted are there. `FAR_CAVE_BOUNCE` 1.5 stands
  for what rock throws back, `FAR_CAVE_SIDE` keeps block edges visible. Both matched by eye and average light, `far-cavern@far=1` (loaded) against `@far=2` (far drawn over it).
- **Sky that leaked in:** a ray that finds nothing asks `openSky` whether it ended above ground. Chunks up to two beyond the render distance are drawn, but `GroundMap` measured only up to it,
  and unknown columns counted as open: blue floors at the edge of the loaded caves, also without far caves. Now it measures those chunks, and an unknown column is as open as the ray's start, or the camera.

## Numbers
RX 9070 XT, 1440p, FSR Quality, denoiser on, modpack. "Without" is `-PhalcyonFarCaves=false` (developer switch).

| | Without | With far caves |
|---|---|---|
| `far-cavern` | 5.13 ms | 5.55 |
| `far-cavern-big` (186 blocks high) | 6.28 | 6.35 |
| `far-cavern-lava` | 4.29 | 4.30 |
| `far-dive` (from the sky into a cavern, 20 s), average / longest | 4.30 / 13.4 | 4.39 / 13.8 |
| Video memory below ground | 152 MB | 248 to 280 |
| Caves there after a jump / in the first view after starting the game | | 1.0 to 1.5 s / 5 to 12 s |

Above ground up to 0.1 ms more: `far-coast` 3.71 to 3.74 ms (3.65 before), `far-river` 3.72 to 3.75 (3.67), `far-flight` 3.12 (3.12). The memory stays reserved once it was needed.

## Not shown
Tunnels somebody dug, the game's own small caves, underground rivers and lava tubes, pools of water. Light of far lamps does not reach loaded rock (as above ground).

## Gotchas
- **A camera inside rock sees through it** (back faces are culled) and looks like missing lava or floors. `Farfield`'s cave check runs in another world than `halcyon-bench`: take places for
  scenes from the saved bench world, not from there. Cost an afternoon of looking for a lava bug that did not exist.
- `farAt` holds the tile in its upper bits: mask it before taking the column out of it.
- The light of a tile must not reach beyond the tiles it asks (`around`), or the two sides of a border know different lamps and the border shows.
- Tile 0 (not here yet) counts as open in every slab. Walked column by column it cost 30 ms a frame for the 0.1 s until the first caves came.
- A bigger buffer of runs takes 3 to 9 ms to make: `FarLand.prepare` does it on a thread of its own, a tile that finds no room waits a few frames.
