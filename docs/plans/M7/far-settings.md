# T6: settings for far land (2026-12-24)
Goal (`ModCreation/docs/far-terrain-plan.md`): distance, detail and threads for the player, a cheaper way for weaker cards, off costs nothing. **State: done.**

## What the player sees
Halcyon settings, category **Far land**. Greyed out without ray tracing or without Farfield. Kept in `config/halcyon.json`.
| Option | Values | Default | Key, dev switch |
|---|---|---|---|
| Far land | Off, 256, 512, 1024, 2048, 4096, 8192 chunks | 4096 | `farDistance`, `-PhalcyonFarDistance=<chunks>` |
| Far detail | Automatic, Low, High, Ultra: every block to 256, 512, 1024 blocks | Automatic | `farDetail`, `-PhalcyonFarDetail=auto\|low\|high\|ultra` |
| Far caverns | On, Off | On | `farCaves`, `-PhalcyonFarCaves=false` |
| Far textures | Off, 2x, 4x render distance | 2x | `farTextures` (`far-textures.md`) |
| Far texture resolution | Full, 1/2, 1/4 | 1/2 | `farTextureHalved` |
| Real far land | Off, When idle, Always: when Farfield makes the real chunks up to 128 chunks around the player (its `docs/ahead.md`) | Always | `farAhead` (0 to 2), `-Dhalcyon.farAhead=` |
| Far land threads | Automatic, 1 to 8 (one processor thread stays free) | Automatic: 3 of 8, at most 6 | `farThreads`, `-PhalcyonFarThreads=<n>` |

Automatic detail goes by what the driver reports: the largest heap on the card under 7 GB gives Low (RTX 2060 and the like), else High. `-PhalcyonFar=false` still leaves far land out altogether, as if Farfield were
missing. Test scenes: `@farDistance=`, `@farDetail=`, `@farCaves=`, `@farAhead=`.

## How it works
- `FarQuality` holds the choices and turns them into a layout: tiles per square (8, 16, 32) and number of squares. The shaders took both from their parameters already (`dims.zw`); a square's side must stay a power of two.
- `FarLand` is laid out once. `FarPass.prepare` asks `FarLand.outdated()` each frame; if a setting changed it waits for the card, frees everything and starts anew. Off frees it, too, and tells Farfield to stop.
  Far land that had failed (out of memory with Ultra, say) gets another try then.
- At most 10 squares (`FarQuality.MOST_LEVELS`; `FarTile.CAVES` = 16 marks caves): enough for 8192 chunks at every detail.
- Threads: `FarWorld.threads(n)`; those above the limit sleep. One that is at a tile finishes it.

## Measured (2026-12-24, `far-open` at noon, 1440p FSR Quality, a launch each; memory above ground)
| | Tiles | Video memory | Frame | Whole view loaded |
|---|---|---|---|---|
| Off | 0 | 0 | 1.85 ms | |
| Low, 4096 chunks | 448 | 61 MB | 2.93 ms | 30 s |
| **High, 4096 chunks (default)** | 1600 | 152 MB | 3.07 ms | 34 s |
| High, 8192 chunks | 1792 | 165 MB | 3.13 ms | 35 s |
| Ultra, 4096 chunks | 5632 | 448 MB (786 with caverns) | 3.21 ms | 51 s |

- Loading times are with the unfinished worldgen 20 of another session's Geoforge build; with worldgen 19 the default took 8 to 10 s. The rough first look is there after 5 to 6 s in every row. With one thread the default took 62 s.
- **8192 chunks** changes 0.1 to 0.2 % of the picture from the ground: at the default world scale the planet's radius is 398,000 blocks, land that far off lies about 21,600 blocks below the horizontal. From 6000 blocks up it is 2 to 4 %. It is for flying very high.
- Every distance, detail and the caverns were switched in one launch with validation: nothing from our code. Full test run `far-settings` clean; `far-coast` 3.89 ms, the version before these settings 3.90.

## Gotchas
- `level` and `origin` in `farparams.glsl` have `FarQuality.MOST_LEVELS` places; `FarLand.put` must skip the unused ones, or every address after them is wrong (it was, for any layout without 8 squares, until 8192 came).
- `far_sun.comp`: "nothing in the way" must lie below all land, not below the eye. At eye - 400 the loaded chunks were black from about 500 blocks up (user, 2026-12-24).

## Not done
Loading on an FX-9370 (2 cores pinned). No setting for real chunks kept on disk (T4): 150 to 200 bytes a chunk, not asked for.
