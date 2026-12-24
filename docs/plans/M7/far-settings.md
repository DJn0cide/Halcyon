# T6: settings for far land (2026-12-24)
Goal (`ModCreation/docs/far-terrain-plan.md`): distance, detail and threads for the player, a cheaper way for weaker cards, off costs nothing. **State: built and compiled, not run yet** (user: no tests for now).

## What the player sees
Halcyon settings, category **Far land**. Greyed out without ray tracing or without Farfield. Kept in `config/halcyon.json`.
| Option | Values | Default | Key, dev switch |
|---|---|---|---|
| Far land | Off, 256, 512, 1024, 2048, 4096 chunks | 4096 | `farDistance`, `-PhalcyonFarDistance=<chunks>` |
| Far detail | Automatic, Low, High, Ultra: every block to 256, 512, 1024 blocks | Automatic | `farDetail`, `-PhalcyonFarDetail=auto\|low\|high\|ultra` |
| Far caverns | On, Off | On | `farCaves`, `-PhalcyonFarCaves=false` |
| Far land threads | Automatic, 1 to 8 (one processor thread stays free) | Automatic: 3 of 8, at most 6 | `farThreads`, `-PhalcyonFarThreads=<n>` |

Automatic detail goes by what the driver reports: the largest heap on the card under 7 GB gives Low (RTX 2060 and the like), else High. `-PhalcyonFar=false` still leaves far land out altogether, as if Farfield were
missing. Test scenes: `@farDistance=`, `@farDetail=`, `@farCaves=`.

## How it works
- `FarQuality` holds the choices and turns them into a layout: tiles per square (8, 16, 32) and number of squares. The shaders took both from their parameters already (`dims.zw`); a square's side must stay a power of two.
- `FarLand` is laid out once. `FarPass.prepare` asks `FarLand.outdated()` each frame; if a setting changed it waits for the card, frees everything and starts anew. Off frees it, too, and tells Farfield to stop.
  Far land that had failed (out of memory with Ultra, say) gets another try then.
- At most 8 squares (`FarTile.CAVES` = 8 marks caves), so Low ends at 2048 chunks.
- Threads: `FarWorld.threads(n)`; those above the limit sleep. One that is at a tile finishes it.

## Memory, worked out from the sizes (above ground; not measured except High)
| | Tiles in a view | Video memory |
|---|---|---|
| Low, 2048 chunks | 400 | 57 MB |
| High, 1024 / 4096 chunks | 1216 / 1600 | 128 / 153 MB (measured: 152) |
| Ultra, 4096 chunks | 5632 | 448 MB |

## Still to do before T6 is closed
Run it: change every option in a world, loading time and frame time of Low and Ultra (`far-open`, `far-flight`, `far-cavern`), off against `-PhalcyonFar=false`, full test run. Then put the numbers into the tooltips
(`HalcyonPages.farLand`: Far detail says "not measured yet"). Loading on an FX-9370 (2 cores pinned). No setting for real chunks kept on disk (T4): about 1 KB a chunk, not asked for.
