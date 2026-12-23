# M5 step 5.8: radiance cache in the world

Status: **built** (branch `radiance-cache`, 2026-12-22). Before: `debug/radiance-cache/profile.md`. Old plan it started from: `Halcyon/docs/RADIANCE_CACHE_PLAN.md`.

## What it does
- Light arriving on block faces is kept in the world between frames. Where a bounce lands, the shading pass reads it instead of casting a lamp's and the sun's ray.
- It also holds the light of lamps **beyond the reach of the rays** (`TraceQuality.lightReach`), so lamps have no distance limit: added per block, soft, to the surface seen.
- Further bounces come free: an updated cell's own bounce ray reads another cell.

## How
| Part | Where |
|---|---|
| Table | `radcache.glsl`, `rt/RadianceCache.java`: 262,144 cells, about 20 MB, binding 26. Key: block (1, 2 or 4 blocks from 32 and 80 blocks away) and one of 6 directions |
| Reading | `rcRead` in `shadePath` where a bounce lands; the path ends there. Nothing known yet: today's rays, so a new place is never black |
| Update | `CACHE_UPDATE` of `shade.comp`: cells asked for last frame, at most 16,384 a frame: lamp ray, sun ray, one bounce ray, 3 rays to far lamps (1 while new). Read from 4 samples on |
| Far lamps | `farLamp` walks the light tree from the root, weighted by what `beyond()` the ray reach; `rcFar` reads it at the surface seen, blended up to half a cell sideways |
| Which far lamp | `viewShare` / `viewLearn`: areas of 8, 16 or 32 blocks remember which lamps and groups of them their rays reached (`view`, 2 MB) and pick by light x sqrt(share that arrived): 0.5 -> 3.8 % and 0.9 -> 10.6 % of the rays arrive in the dark tunnels |
| New cells | Start from the cell of another size at that place, if there is one. Until 256 far samples (48 of the other light) the 8 neighbours' counts, too. Updated before settled ones, which get at most half the budget |
| Sizes | Around 32 and 80 blocks (12 % either way) both sizes are used at random, more and more the new one |
| Changes | `LightList.blockChanged`. A lamp whose brightness changed: a cell that sees the lamp's place (one ray) forgets the more, the more of its light can have been that lamp's; one behind rock keeps 24 samples of bounced light and all of the far lamps'. Another block, a door: within 8 blocks, 12 samples are kept (48 of far lamps). **The time of day jumps** (`SkyPass.jumped`: the sun moved over 1.5 degrees, 100 ticks, between two frames; a time command or a night slept through): the update takes no samples that frame, all cells forget all but far lamps' light, the shading waits for it. The sun's normal course: short mean against long mean, and the newest sample must agree |
| Not from the cache | the surface seen (except far lamps), smooth reflections, mobs, the reference view |

Memory of a cell: 255 samples, 512 for far lamps (many, most of them hidden). One ray counts for at most about 128 times the light known at the place and beside it (`rcStep`).

**Setting:** Halcyon settings, Performance, **Radiance cache** (On by default; `halcyon.json` key `radianceCache`). Dev: `-PhalcyonRadianceCache=false`,
`-PhalcyonCacheBudget`, `-PhalcyonCacheStats` (cells asked, share of bounces that knew an answer), debug view `cells`, bench scene key `@cache=false`.
Core Vulkan compute only: nothing vendor specific.

## Results
Numbers in `debug/radiance-cache/profile.md`. 1440p, FSR Quality, bounces Full:
| | Before | Goal | Now |
|---|---|---|---|
| `cave-berry` frame | 8.7-9.0 ms | 8.3 or less | 6.6-6.9 |
| `cave-dark` shading | 5.2-5.6 ms | 4.0 or less | 4.1-4.2 (3.8 without the far lamps) |
| Forest shading | 3.0 ms | no more than +0.1 | 2.9 (off 3.0) |
| Light of the caves against 6 bounces, same reach | 80-88 % | 98 % | 94-96 % (cache alone) |
| Light against 6 bounces and no lamp limit | 32-40 % (48-block bounces) | - | 90 % (77 % in `cave-dark` with 48-block bounces) |
| Flicker `cave-berry`, plants / rest | 1.09 / 0.33 % | not worse | 0.19 / 0.21 % (the second varies 0.13-0.70 between runs) |
| Memory | - | 32 MB | about 20 MB |

- **Missed:** some of the light in the two big caves (3-7 % by brightness of the surfaces; the 10 % of `rq.py` counts the slight blur of the very bright berries heavily), and `cave-dark` by 0.1 to 0.2 ms. The simple halls are within 3 %, so the estimate itself is right;
  where the rest goes in the big caves is not known.
- Lamp off (frames 4 / 8 / 20): 1.67 / 1.28 / 1.02; without the cache 1.74 / 1.34 / 1.05.
- Flying through the caves: error 3.7-3.8 %, no patches (before 2026-12-23: 12.4 and 5.8 %).
- Just come into view while turning: light 0.99, error 11.0 % (14.2 without the cache, against its own reference).
- **Found 2026-12-23:** most of the missing light in the berry cave was not the cache's: light rays took the gaps between leaves and vines for solid. `cave-berry` 0.864 -> 0.939 of the reference.
- Light scenes cost no more than without the cache (`lights-rig`, `m4-up-night`).

## Gotchas
- **Bright spots that fade slowly and a ring around the camera** (user's pictures, 2026-12-23) had five causes; scenes `cave-dark-fly`, `cave-berry-fly`, `tools/spots.py`:
  one rare bright ray set off the change detector and became the cell's light; new cells showed the mean of a few far rays, most of which miss; every cell of
  the next size started from nothing at the same distance; a cell not asked for in 200 frames forgot all but 8 samples; a glow berry vine that grew counted as a lamp that changed.
- Neighbours give what they **measured**, not what they show: shown light goes round among them and a lamp that went out lingers (1.16 instead of 1.05 after 20 frames).
- A cell already shown must follow a reset at once; waiting for 4 samples kept the old lamp's light for four frames.
- **Daylight that stays after `/time set`** (user, 2026-12-23): cells light each other, so it went round among them, 10 times too bright after 600 frames. Clearing the whole table
  cured it but made caves 12 % too dark for a while (far lamps start anew); scenes `time-jump`, `time-jump-cave`, `debug/darker-nights/profile.md`.
- A lamp change counts for two frames: in the first the light lists can still hold the old lamp.
- **Spots that flip on and off and a cave that "breathes"** (user, 2026-12-23), three causes; scenes `live-*`, `tools/breathe.py`:
  - **Rays through solid rock.** A cell's stored place is rounded; at the foot of a wall it fell into the next block, and `visibility()` ignores faces met from behind, so the ray left the rock
    and found any lamp. Places are now stored `RC_OFF` toward where they were seen from, and the cache's rays end at both sides of a face (`RAY_CULL`). A third of the arriving far rays there were false.
  - **`rnd()` could return 1.0** (32 bits as a float round up, once in 33 million draws): a pick then took nothing, divided by 0, and a cell held no number at all for ever.
  - **Every berry that grew** made all cells near it start anew at the same moment, rock between or not. Test: `-PhalcyonCacheAlarm=48` says a lamp changed every 48 frames though none did.
- Compare a dark place with the **reference** before tuning a filter: the denoiser seemed to make the spots (switching its guards off changed them), but the ledges should have been black all along.
- A bounce that lands on a place not known yet counts as lit like the cell itself; as black it made big caves darker (flying: light 0.947 -> 0.957).
- Tighter limits on one ray (a quarter of the mean) hid the false light, too, but kept new places 10 % too dark while flying.
- **The reference view has no lamp limit while the setting is on** (`TraceQuality.reach()`), or live would look too bright. Old references of lamp scenes do not compare.
- **The frame waits for the update's longest chain of rays**, not for the number of cells. Four rounds in a row for new cells cost 0.45 ms where shading is short.
- The update runs beside the shading pass without a barrier: one-word races are harmless, and most of the pass's time was waiting.
- A plant's diagonal normal falls on either of two axes: `rcPlace` has a margin, and plants read their own cell only. Without it plants flickered 3.2 %.
- Reading the same cells for far lamps from a point off the surface shows steps: `vo - (vn + V) * gPad`.
- One factor of "forget by share" too weak and a lamp that went out lingers: 1.14 instead of 1.05 after 20 frames.
- The opaque shading variant uses 200 registers (limit for one more wave: 192). Asking for far light first did not lower it. ROADMAP 5.11. Solved 2026-12-23 (96): the sun and the leftover bounces have passes of their own (`optimisation.md`).

## Tried and dropped
- Registers of the opaque variant: 195 even without the far light, so taking it apart does not get under 192.
- Bounces landing closer than half a block tracing their own rays: 12-19 % of them, slower, no better picture.
- 32,768 cells a frame: halved to cut the pass's cost.

## Left
- `cave-dark` with 48-block bounces has 77 % of the light: that is the setting, not the cache.
- Lamp reach of 16 blocks with the cache: 1.2 ms less in `cave-berry`, light 0.89 instead of 0.90; shadows of lamps 16 to 34 blocks away turn soft. Which one is the default is the user's decision.
- 5.6 (ReSTIR DI) on these numbers: only if near lamps, now the larger part of cave cost, ask for it.
