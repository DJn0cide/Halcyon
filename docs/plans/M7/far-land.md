# Far land: how it is drawn (T3, 2026-12-24)
Milestones: `ModCreation/docs/far-terrain-plan.md`. Why columns and not triangles: `Farfield/docs/drawing-test.md`. Farfield makes the tiles, Halcyon only asks for them through
`src/farfieldApi` (compile-only copies of `FarWorld`, `FarTile`, `FarView`: keep identical to Farfield's). Without the mod nothing of it is loaded (`FarPass.MOD`).

## Files (`src/main/java/net/vulkanmod/halcyon/rt/`, shaders in `assets/vulkanmod/halcyon/`)
| File | What it does |
|---|---|
| `FarPass` | the pass: after the denoiser, before the upscaler, only pixels whose ray hit nothing. Writes colour, depth and motion. Off under water. `mode` is for test scenes (`@far=0/1/2`; 2 draws far land over the loaded chunks too, to compare the two; 3 lays the squares out as for someone 20 blocks on: scenes `far-step-*` stand 20 blocks before a level change) |
| `FarLand` | which tiles are wanted, uploads (3 MB or 0.7 ms a frame), the table of tiles, `report()` for the bench |
| `FarLayout` | one tile as arrays for the shader; layers nobody can look into are left out, the bed under water is kept |
| `FarColours` | a block's one colour: mean of its top texture times its own tint. Asks the block's colour rule through a fake world (`ASK`), so other mods' trees are right; leaves are darkened by their holes. The top byte: water (ice too: loaded ice is as clear), packed ice, leaves, grass, and how strongly it glows (light level times the pack's emission map) |
| `NearMask` | one bit per chunk: does it stand in the ray tracing scene? Only then far land is left out there |
| `RunPool` | places in the buffer of runs |
| `FarLamps` | light of lamps on the columns around them, worked out on its own thread when a tile or its neighbour arrives |
| `farparams.glsl`, `farlight.glsl` | what the shaders read; the light of a far hit, shared by `far.comp` and `shade.comp` |
| `far_sun.comp` | table around the camera: from which height on the sun clears far land; read by `shade.comp` |
| `far_air.comp` | table of the haze (32 x 32 directions, 32 distances) and of the sky's light on a block's six sides |
| `farwalk.glsl` | the walk through the columns, and where it may look (`farSee`) |
| `far.comp` | the pass itself; also gives water and glass that show mostly far land that land's motion |

## Light
- Sun or moon by a ray through the columns up to a quarter of the reach (16,384 blocks); beyond it only the side's own shade (user). Planet curve hides nearly all of what lies further.
- All other light: the sky table, plus a guess of what the land around throws back. No bounce rays, so no noise, and the denoiser never sees it.
- Lamps: `far-light.md`, S3. Steps of a slope thinner than a pixel show the mean light of their tops and sides (`farSteps`).
- Water: mirror of far land and the sky, below it the bed of its own column through as much water as lies on it (`shade.comp`'s absorption).
- Haze: the sky's own air, one block = 16 m. The loaded chunks have none, so it comes in gently: at distance t as much as at t² / (t + loaded distance).
- `LEAF_*`, `GRASS_COVER` were matched by eye, near against far drawing of one place (`far-village@far=1` and `@far=2`).

## Changing over
- A new view is drawn once all of its tiles are there; until then the old one stays. After a teleport (less than half kept) tiles show as they come.
- First every missing tile roughly (a sample every 8 blocks or more), nearest first, then the real ones, then the structures up to level 4 (`Tile.stage`).
- Tile 0 is an empty tile, for places without one.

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

- T3: `far-light.md`. 132 MB of video memory reserved (T2: 124). Processor: 0.05 to 0.08 ms a frame standing, 0.19 in flight.
- Loading, 6 threads: first 512 blocks 0.2 to 1.1 s, everything roughly 2.5 to 7.3 s (goal 5), everything in full 8 to 19 s. T2: all land 7 to 11 s, with structures 9 to 15 s, first view after the start of the game 15 to 16 s (goal 15).

## Left for later
- T4: trees where the real ones stand. Later: far land in polished metal. T6: settings; until then `-PhalcyonFar=false` (developer switch) turns it off.

## Gotchas
- **Every index the shader reads through a buffer address must be valid: nothing checks it.** A ray that meets water a hair below its surface left `farUnder` unset, the colour table was read
  at a random place and the card was lost (`VK_ERROR_DEVICE_LOST`), always at the same scene of the full suite and in no short test. Validation says nothing about it.
- Never hold a lock a tile thread can hold: they have the lowest priority and may be put aside for 50 ms in the middle of it (a 48 ms hitch). Both sides use atomics and queues.
- `cpuMsMax` in the bench includes the game's garbage collector: 20 to 40 ms pauses in flight, the same without far land.
- A shader pointer struct holding pointers needs `buffer_reference_align = 8`.
- `bend.w` is 1.5 times the reach (the corners of the outermost square).
