# Far land: how it is drawn (T3 and the speed round after it, 2026-12-24)
Milestones: `ModCreation/docs/far-terrain-plan.md`. Why columns and not triangles: `Farfield/docs/drawing-test.md`. Farfield makes the tiles, Halcyon only asks for them through
`src/farfieldApi` (compile-only copies of `FarWorld`, `FarTile`, `FarView`: keep identical to Farfield's). Without the mod nothing of it is loaded (`FarPass.MOD`).

## Files (`src/main/java/net/vulkanmod/halcyon/rt/`, shaders in `assets/vulkanmod/halcyon/`)
| File | What it does |
|---|---|
| `FarPass` | the pass: after the denoiser, before the upscaler, only pixels whose ray hit nothing. Writes colour, depth and motion. Off under water. `mode` is for test scenes (`@far=0/1/2`; 2 draws far land over the loaded chunks too, to compare the two; 3 lays the squares out as for someone 20 blocks on: scenes `far-step-*` stand 20 blocks before a level change) |
| `FarQuality` | the player's choices, and the layout they give (`far-settings.md`) |
| `FarLand` | which tiles are wanted, uploads (3 MB or 0.7 ms a frame), the table of tiles, `report()` for the bench |
| `FarLayout` | one tile as arrays for the shader; layers nobody can look into are left out, the bed under water is kept |
| `FarColours` | a block's colours, top and sides, and where their pictures are (`far-textures.md`): mean of the texture times its own tint. Asks the block's colour rule through a fake world (`ASK`), so other mods' trees are right; leaves are darkened by their holes. The top byte: water (ice too: loaded ice is as clear), packed ice, leaves, grass, and how strongly it glows (light level times the pack's emission map) |
| `FarSeasons` | what the season does to plants, `far-seasons.md` |
| `NearMask` | one bit per chunk: does it stand in the ray tracing scene? Only then far land is left out there. Sections of pure air between the ground and what floats over it are not waited for: they may never be built, and a missing chunk near the camera made every ray search gaps (`far-lamps` 2.4 instead of 0.7 ms, 2026-12-25) |
| `RunPool` | places in the buffer of runs |
| `CaveCut.heights` | the highest solid block of each column of a loaded chunk, measured once for `NearMask`, `GroundMap` and `CaveCut` until a block changes there |
| `FarLamps` | light of lamps on the columns around them, worked out on its own thread when a tile or its neighbour arrives |
| `CaveSpace` | caves: open space to cross in one step, and light in a grid (`far-caves.md`) |
| `farparams.glsl`, `farlight.glsl` | what the shaders read; the light of a far hit, shared by `far.comp` and `shade.comp` |
| `far_sun.comp` | table around the camera: from which height on the sun clears far land; read by `shade.comp` |
| `far_air.comp` | grid of the haze and of the sky's light on a block's six sides (`../V2/air.md`) |
| `farwalk.glsl` | the walk through the columns, and where it may look (`farSee`) |
| `far_beam.comp` | before the pass: how far the rays of 8 x 8 pixels can go before any of them can meet land; `far.comp` begins there (below) |
| `far_walk.comp` | what each pixel's ray meets, 16 bytes a pixel for `far.comp` |
| `far.comp` | lights it; also gives water and glass that show mostly far land that land's motion |

## Light
- Sun or moon by a ray through the columns up to a quarter of the reach (16,384 blocks); beyond it only the side's own shade (user). Planet curve hides nearly all of what lies further.
- All other light: the sky table, plus a guess of what the land around throws back. No bounce rays, so no noise, and the denoiser never sees it.
- Lamps: `far-light.md`, S3. Steps of a slope thinner than a pixel show the mean light of their tops and sides (`farSteps`).
- Water: mirror of far land and the sky, below it the bed of its own column through as much water as lies on it (`shade.comp`'s absorption).
- Haze: the sky's own air, one block = 16 m. It comes in gently, at distance t as much as at t² / (t + loaded distance), over the loaded chunks, too (user, 2026-12-24; `far.comp`, after the denoiser). None nearer than 12 blocks, none deep below ground (`FarLand.haze()`, a second from one to the other), none while far land is off. Mirrored and seen-through far land takes only the air beyond the surface (`airFrom`). What loaded water or glass shows of loaded land has the haze up to the surface only. **Not run yet**: look and cost unchecked.
- Textures, plants, the shade below trees: `far-textures.md`.
- `LEAF_*` were matched by eye, near against far drawing of one place (`far-village@far=1` and `@far=2`).

## Changing over
- A new view is drawn once all of its tiles are there; until then the old one stays. After a teleport (less than half kept) tiles show as they come.
- First every missing tile roughly (a sample every 8 blocks or more), nearest first, then the real ones, then the structures up to level 4 (`Tile.stage`).
- Tile 0 is an empty tile, for places without one.
- Below ground the big caverns are drawn in place of the land: `far-caves.md` (T5).

## Numbers (RX 9070 XT, 1440p, FSR Quality)
| Scene | Frame before | Frame now | Far pass, average / most |
|---|---|---|---|
| `far-open` | 1.91 ms | 2.97 | 0.99 / 1.26 |
| `far-high` | 1.53 | 2.62 | 1.01 / 1.29 |
| `far-village` | 2.88 | 3.65 | 0.77 / 1.05 |
| `far-cavern` | 5.20 | 5.31 | 0.12 / 0.19 |
| `far-coast` | - | 3.52 | 0.64 / 0.94 |
| `far-mountain` | - | 2.89 | 1.02 / 1.29 |
| `far-flight` (100 blocks a second) | 2.16 to 2.26 | 3.33 to 3.34 | 1.03 / 1.54 |

- After T3 a speed round (`debug/far-fast/profile.md`): the far pass costs 7 to 19 % less (`far-coast` 0.75 to 0.62 ms, `far-dusk` 1.00 to 0.81, `far-flight` 1.14 to 1.01), same picture. A ray above all land
  jumps straight down to it (`tops`: each tile's own highest block), a ray inside the loaded chunks skips them at once (`lens.y`: so many chunks to every side are in the scene), side and slope share one sun ray.
- **Beams (2026-12-29, `debug/blank-chunks/profile.md`):** one ray for 8 x 8 pixels, with the room they spread into as margin to the sides and downwards, crosses the empty air through the same
  tables of highest blocks (the four squares around it, so nothing beside it is missed) and stops before the first land any of the 64 can meet. Exactly the same picture. Saves 0.27 to 0.5 ms
  for 0.04 to 0.13. Not in caves, nor for the sun's rays. A square of a level with a finer one on it is empty there: `highest` has to ask the finer one, or the beam goes through hills.
- T3: `far-light.md`. 132 MB of video memory reserved (T2: 124). Processor: 0.05 to 0.08 ms a frame standing, 0.19 in flight.
- Loading, 6 threads: first 512 blocks 0.2 to 1.1 s, everything roughly 2.5 to 7.3 s (goal 5), everything in full 8 to 19 s. T2: all land 7 to 11 s, with structures 9 to 15 s, first view after the start of the game 15 to 16 s (goal 15).

## Left for later
- T4 (real chunks, builds, saved to disk) is all on Farfield's side, `docs/real-chunks.md` there; here only `NEWER` and `wants` in `FarLand`. Later: far land in polished metal. T6: settings, `far-settings.md`.

## Gotchas
- **Every index the shader reads through a buffer address must be valid: nothing checks it.** A ray that meets water a hair below its surface left `farUnder` unset, the colour table was read
  at a random place and the card was lost (`VK_ERROR_DEVICE_LOST`), always at the same scene of the full suite and in no short test. Validation says nothing about it.
- Never hold a lock a tile thread can hold: they have the lowest priority and may be put aside for 50 ms in the middle of it (a 48 ms hitch). Both sides use atomics and queues.
- **Hitches in flight were Java's garbage collector** (G1: 20 to 80 ms every 2 s, more so with the suite's chunk loading and saving; far land adds 4 % of the garbage). The dev client runs generational ZGC since
  2026-12-24 (`-Pg1` to compare): longest frame of `far-flight` 38 to 46 ms with G1, 15 with ZGC, average the same. A player's launcher needs `-XX:+UseZGC -XX:+ZGenerational` itself, a mod cannot set it.
- A shader pointer struct holding pointers needs `buffer_reference_align = 8`.
- `bend.w` is 1.5 times the reach (the corners of the outermost square).
