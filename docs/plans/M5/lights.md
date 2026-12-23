# M5 many lights (5.1 built 2026-12-22, branch `light-tree`): light tree (5.1) and light reuse (5.6)

Roadmap: `../../ROADMAP.md` (M5 "Many lights and denoiser"). Starts from `../M3/lights.md`. Goal (user, 2026-12-20): **no limit on light distance or
shadow distance, and a light count whose cost stays flat** (thousands of emitters in view, lava lakes, glowstone caves, lit villages), instead of
switching lights off by distance.

## 5.1 as built
- **Tree** (`rt/LightTree.java`, pure, unit tested): every glowing block of every loaded chunk. Octree over 16-block sections, flattened to lists of at most
  8 entries of 16 bytes: exact box, power, highest level. Positions wrap at 4,096 blocks, so the scene's rebase never touches it. No cap on the count.
- **Filling** (`rt/LightList.java`, render thread, 1 ms a frame at most between chunks): chunks that arrive (`ChunkLoadedM`) or change (`LevelBlockChangedM`),
  nearest first, plus a slow look around for chunks that left. Blocks buried between opaque or glowing ones are left out, across section borders too.
  Each frame slot gets only the pages that changed.
- **Cells** (`rt/LightCells.java`, `lightcells.comp`): three nested 32^3 grids around the camera (8, 16, 32-block cells). Per cell at most 40 entries (24 until R8) that can
  reach it: near lamps one by one, far ones as groups. Made on the GPU, only when a light changed or the camera moved 4 cells. 17.2 MB.
- **Pick** (`shade.comp` `blockLight`): one entry of the point's cell by estimated brightness, then down the groups by chance to one block; the light is
  divided by the odds; one shadow ray. Outside the grids it starts at the root. A group is rated from its middle and as if one lamp stood at its nearest
  corner, the larger counts (R8: from the middle alone a lamp touching the surface was picked far too seldom, bright dots). A pick against the odds counts at
  most `MOST_LIT` (25), 8 x what a lamp gives a surface it touches.
- **Reach:** a lamp of level L fades out at 2.4 x L blocks. Setting: Halcyon settings, Performance, **Lamp reach** (34 blocks, or 16 = 1.14 x L; `halcyon.json` key `lampReach`;
  `TraceQuality.lightReach`; dev `-PhalcyonLightReach=<blocks per level>`, 0 = never; bench scene key `@reach=`). Beyond it the radiance cache carries the light (5.8); with the cache off it ends there.
- Flags (debug): `-PhalcyonBlockLights=0` (none), `-PhalcyonBlockLightPower`, `-PhalcyonLightReach`.

## Numbers of 5.1 (1440p, FSR 4.1 Quality = 1707x960)
| Shading, ms | before | light tree |
|---|---|---|
| 64 / 256 / 1,024 lanterns in view | 0.35 / 0.47 / 0.76 | 0.36 / 0.48 / 0.69 |
| 4,096 lanterns | 1.51, only 924 of them lit (1.32 with the default cap of 256) | 1.11, all lit |
| `lights-many` | 1.25 | 1.04 |
| `lights-rig` | 0.63 | 0.69 |
| Forest / native 1440p | 2.83 / 6.11 | 2.85 / 6.14 |
| Cave `m46-cave2` / underwater / night / water | 3.19 / 2.21 / 0.70 / 1.83 | 3.20 / 2.22 / 0.73 / 1.86 |

Match to the reference: `lights-f4096` 20.9 -> 28.4 dB, `lights-f64` 33.3 -> 33.7, cave unchanged (40.4). Forest 1% low: same as before over 8 s recordings.
CPU 0.005 ms a frame standing still, 0.09 while flying with edits (worst frame 2.8). 80,000 to 98,000 glowing blocks loaded = 1.2 to 1.5 MB, cells 8.8 MB (17.2 since `light-reach`).

**Longer reach (branch `light-reach`, 2026-12-22, asked by the user: the edge of a lamp's light was harsh):** all lamps stop at the same brightness, 2.4 blocks per light level
(a torch or glow berry 34 blocks, before 16). Shading in ms, old and new in turn; match and light against the new reach's own 1,024-sample reference:
| Scene | before | now | match (PSNR), light |
|---|---|---|---|
| forest `m4-cost-f` | 2.87 | 3.05 | - |
| lamp cave `m46-cave2` | 3.17 | 3.48 | 41.7 dB, 0.995 |
| very large cave `cave-dark` | 4.80 (48-block bounces 3.06) | 5.35 (3.50) | - |
| lava hall `m5-hall-lava` | 1.45 | 2.07 | 38.8 dB, 0.979 |
| berry cave `cave-berry` | 4.93 (48-block bounces 4.37) | 6.15 (5.61) | 28.6 dB, 0.981 (before 28.0) |

- **What made it affordable** (plain 2.4: +2.2 ms in the berry cave): the cells' list storage ran out (96 % of that picture had no list and walked the tree), so 2^20 entries now, and
  cells a finer grid covers get none; near lamps first in a list, far ones in groups, a pixel compares all near ones and about 6 far; where a bounce lands about 10 near ones, and one
  far shadow ray in three is traced (each counted for those passed over, so the light is right).
- **Flicker** of the cave (`tools/surfaces.py`): plants 1.08 %, rest 0.32 % (before 0.96 / 0.34).
- **Tried and dropped:** bounces that see only lamps within the old reach (lava hall loses 44 % of its light); skipping far lamps on the surface seen too (0.2 ms, but plants 1.75 %
  flicker, rest 0.53 %); far lamps shining through plants (0.3 ms, wrong shadows).
- **The black middle of a very large cave is not the reach:** it is "Bounced light distance" at 48 blocks. `cave-dark`: 94.6 % of the floor black, 2.4 % with Full (+2.1 ms there).
- Milestone `light-reach` (586 s, against `flat-water`): validation 0 of ours, furnace unchanged; pictures with lamps up to 1 % brighter. Forest 6.00 ms, native 10.12, lamp cave 5.75.
- **Setting at 16 blocks** (one session, switched live): berry cave 6.15 -> 4.58 ms, `cave-dark` with 48-block bounces 3.50 -> 2.65, forest 3.07 -> 2.88: cheaper than before `light-reach`.
- No limit at all: done in 5.8 (`radiance-cache.md`): the radiance cache carries what lies beyond the reach.

## Go/no-go of 5.1
- 4,096 lights at most 64 plus 0.5 ms: **missed**, plus 0.75 ms. The rays themselves cost more there (every point is lit), the pick is about half of it.
- No scan radius, no cap: yes. No distance cap: from the camera yes, per lamp no (see "Longer reach"; the user decides).
- Tree against brute force over 50 dB: **not shown**; there is no brute-force loop any more. Against the old code's references the brightness is within
  0.15% in every picture; the differences are grain and lamps the old cap left out (`plaza-reset`, `sky-sunset_e`).
- Update under 0.2 ms: yes on average. A removed lamp fades as before (+4 frames 1.61, +8 1.31, +20 1.05).
- Validation 0 of ours: milestone, flight with 20 edits, lamps off. Memory: 10 MB of 16.

## Tried
- No cells, down from the root for every point: picks hidden lava next to a lit room (21 dB against 40). Round bounds instead of boxes: 96 steps against 27.
- 12 entries per cell: 0.08 ms less in `lights-f4096`, but the match drops from 28.4 to 26.1 dB. 48: 0.12 ms more for 0.5 dB. Kept 24 then.
- After the berry cave (R8): 40 entries with the corner rating. `cave-berry` dots 460 -> 377 ppm against 24; shading forest 2.85 -> 2.88 ms, cave 3.06 -> 3.09,
  `lights-many` 1.04 -> 1.20, `lights-f4096` 1.11 -> 1.22, `cave-berry` 4.93 -> 4.85. Registers 190.
- Weighing the lamp ray against the bounce ray (MIS, both may find the lamp): 190 -> 203 registers, +0.28 ms, no gain once the pick was right. Dropped.
- Tracing light too dim to see only now and then: no gain in any scene, removed.
- **Registers decide:** the opaque shading build must stay at 192 or fewer. The lamp's ray before the sun's, the light worked out before its ray and only the
  picked number kept in the loops: 195 -> 190 registers, forest shading 3.05 -> 2.8 ms.

## Gotchas
- The server can send a chunk twice into the same chunk object; comparing objects misses it (`ChunkLoadedM`).
- The light statistics are reset with the shading pass's; before that they counted the world's loading too.
- `edit-flight` without `@view=shaded` draws without rays: it says nothing about lights.

## 5.6 Light reuse, ReSTIR DI (option C), conditional
**Replaced by `restir.md` (2026-12-23).** Kept for the reasoning.

Built only if, after 5.1-5.5, the denoised frame misses the M5 error target because of light noise (the go/no-go reads the numbers). Shares the temporal
(5.2) and spatial (5.3) machinery of the denoiser.
- Per pixel one reservoir (light member, weight, sample count: 16 bytes, two copies for history; at 1707x960 about 52 MB, counted in the VRAM budget).
- Candidates: 4 from the tree; temporal reuse by the motion vector (4.3) with a normal and depth test; 1-2 spatial neighbours; visibility only for the
  winner (still one shadow ray per pixel); sample count clamped (20x rule); disocclusion falls back to fresh candidates.
- Bias: unbiased variant first (extra visibility rays off), biased only if the cost needs it; both checked against the reference.
- Needs: motion vectors and jitter (4.3), reservoir slots reserved in the G-buffer contract (4.2), block light as its own signal (4.4).
- **Go/no-go 5.6:** light noise after the denoiser within the agreed error at 4096 lights; added cost under 0.6 ms at 1707x960; no ghosting behind moving
  entities (held torch, burning mob: those lights join the tree through the entity-light entries of BACKLOG).

## Not in this plan
Entity and particle lights (BACKLOG; they need per-frame tree inserts), emission colour from textures, area lights bigger than a block face, lights in Farfield tiles (M7).

## RIS note (2026-12-21)
Plain RIS (several tree candidates, unshadowed BRDF x radiance target, shadow ray only to the winner; est. +0.2 ms, no history) was offered for 5.1 and kept in 5.6 by decision. If 5.6 is dropped, revisit RIS alone: it needs no motion vectors.
