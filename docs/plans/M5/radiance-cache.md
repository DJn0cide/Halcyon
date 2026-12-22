# M5 step 5.8: radiance cache in the world

Status: **plan, waiting for the user's approval; no code yet** (2026-12-22). Starting point: the old `Halcyon/docs/RADIANCE_CACHE_PLAN.md`.

## Why (measured, `debug/radiance-cache/profile.md`)
- Every bounce ray that lands casts a lamp ray and a sun ray, and forgets the answer. That costs 0.43 ms in the forest, 1.53 in the lamp cave,
  1.65 in the berry cave, 1.79 in `cave-dark` (shading, FSR Quality). This is the most a cache can save; its own upkeep comes off it.
- One live bounce misses light: 1.5 % of the forest, 4 to 9 % of the caves, about a third of the lava hall (reference, 1 against 6 bounces).
- `cave-dark`: bounces on Full cost 5.57 ms, without light rays at the hits 3.78; the 48-block setting 3.50. So Full could come close to 48.

## Design
- **What is kept:** light arriving on a block face (not multiplied by the texture, so textures stay sharp), in a hash table on the GPU.
  Key: block position, face direction (6; plants one shared key), size level (1, 2, 4 blocks, coarser with distance). World space, wrapped as the light tree is.
- **Reading:** where a bounce lands (`shadePath`, b >= 1) the shader reads the cell instead of `directLight`, and the path ends there.
- **Not known yet:** a cell that is missing or has too few samples falls back to today's rays, and that result is its first sample. So a new place is never black.
- **Keeping it fresh:** a pass before shading updates the cells asked for last frame, within a fixed budget: one lamp ray, one sun ray, and one bounce ray that
  reads another cell. That last read is what gives all further bounces.
- **Changes:** a block or lamp change (`LightList.blockChanged`) marks the cells around it: they start over with a short memory. A short and a long average per cell
  catch what has no event (sun, doors, a wall opened far away).
- **Not from the cache:** the surface you look at (its own rays, sharp shadows), smooth reflections (blocks would show), hits closer than one cell (corners
  would leak), mobs, and the reference view, which stays the judge.
- **Hardware:** core Vulkan compute, 32-bit atomics, indirect dispatch. Nothing vendor specific, so RTX 20 cards need no fallback.

## Steps (each measured against the one before, kept only if it pays)
| Step | Work | Stop if |
|---|---|---|
| C1 | Table, keys, debug view that shows the cells | more than 32 MB, or cells collide visibly |
| C2 | Update pass with budget; bounce hits read it | it costs more than it saves in the caves |
| C3 | Changes: lamp on and off, blocks broken, doors | a lamp fades slower than today (1.05 after 20 frames) |
| C4 | Further bounces through the cache | light leaks through one-block walls |
| C5 | Lamps without a limit for bounced light, then for direct light (each cell remembers lamps it can see) | cave cost or grain rises |
| C6 | Tune budget and formats, full test run, docs, settings | |

## Goals
| | Now | Goal |
|---|---|---|
| `cave-berry` frame, bounces Full | 8.7-8.9 ms | 8.3 or less |
| `cave-dark` shading, Full | 5.57 ms | 4.0 or less |
| Forest shading | 3.0 ms | no more than +0.1 |
| Light of the caves against 6 bounces | 91-96 % | 98 % or more |
| Flicker, plants / everything else (`cave-berry`) | 1.08 / 0.32 % | not worse |
| Memory | - | 32 MB or less |

## Risks
- **Leaks:** a cell is as big as a block face, so light can bleed past thin edges. Test: dark room behind a one-block wall, lamp outside.
- **Lag:** two memories in a row (cell, then denoiser). Test: the lamp scenes, frames 4, 8, 20.
- **Blocky patches** in bounced light: read position jittered inside the cell; the denoiser smooths the rest.
- **Registers:** the shading pass is at 190 of 192. The read must replace code, not add to it, or the cache gets its own shader variant.

## Settings (the user decides)
- Proposed: **Radiance cache On / Off** (Performance page), On by default. Table size, budget and response stay internal unless a weaker card needs them.
- If Full bounces become nearly free, "Bounced light distance" can go.

## Out of scope
Caustics and water waves (in the old plan; waves are not in version 1), volumetrics. ReSTIR DI (5.6) is decided on the numbers after this.
