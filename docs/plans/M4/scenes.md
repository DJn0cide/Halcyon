# M4 4.0: scenes, baseline and the Village ray

Scene files in `bench/scenes/`, all rigged by chat commands at x 3896..3925, z -1730..-1695, y 199+ (cleaned up afterwards), `debugView` reference,
400 frames, warm-up 20 s. Photograph with `python tools/captures.py run <label> --m4 [--validate]` (set `M4_SCENES`), compare with `compare`.

| Scene | What it holds | Views | Time |
|---|---|---|---|
| `m4-pond` | 15x13 basin, 2 blocks of water on sand, wooden pillar through the surface, gravel patch | a (pitch 20), b (yaw -35) | 6000 |
| `m4-window-day`, `m4-window-night` | stone brick room, 5x2 glass window, two lanterns, table, red wool | a (through the window) | 6000, 18000 |
| `m4-glass-stack` | white wall behind 1..4 coloured panes by segment (red, +blue, +green, +yellow) and a black pillar | a | 6000 |
| `m4-ice` | water under an ice sheet over sand, gravel, lantern | a (pitch 40) | 6000 |
| `m4-underwater` | water-filled stone room, sea lantern, stone and gravel blocks; camera inside the water | a (level), b (up 55) | 6000 |
| `reference-water` (old `water`) | basins, waterlogged stairs and slabs, glass-free | pools, side | 6000 |
| `reference-village` | the Village for the one-ray question below | a | 6000 |

## Baseline (before 4.1), 2026-12-19
Images: `debug/lighting/reference/m4-before/` (11, not committed; contact sheet `m4-before-sheet.png`). Validation: 0 renderer messages in all 8 scenes
(the screenshot readback itself raises 3 per photograph: the swapchain image has no `TRANSFER_SRC` usage; `captures.py --validate` counts them apart).
What the pictures show today: glass shows its first layer only (the stack scene is one red slab: the rest is invisible), water is a flat tint with a sky
reflection but no refraction or absorption, underwater is a dark room with no fog, an ice sheet is a pale slab hiding the water below.

Cost, shaded view, 1707x960, one bounce, two runs each (frame ms avg / 1% low, shade pass ms, primary pass ms):
| Scene | frame | 1% low | shade | primary |
|---|---|---|---|---|
| m4-pond | 0.69 | 1.27-1.32 | 0.28 | 0.51 |
| m4-window-day / night | 0.90 / 0.90 | 1.8-1.9 | 0.51 | 0.75 |
| m4-glass-stack | 0.63 | 1.30 | 0.25 | 0.48 |
| m4-ice | 0.98 | 2.0 | 0.43 | 0.70 |
| m4-underwater | 1.67 | 3.2-3.4 | 1.12 | 1.53 |
| reference-water | 1.63-1.67 | 3.2 | 0.91 | 1.34 |
The worst baseline is underwater (1.7 ms): the camera sees a lot of box surface at close range. 4.1 adds rays through water and glass at every crossing;
the envelope check at the end of 4.1 uses these scenes plus Village and forest.

## The Village ray (closed)
`TraceProbe` compared 9,216 vertical rays with the game's own column scan: 9,214 agree, 1 has more and 1 fewer GPU crossings. The probe now names the
block below a disagreeing column. Both are legitimate:
- `x=3834.4 z=-1635.4`: gpu 2, expected 1: a single water block at y73 with **air below**: a lone water block has a top and a bottom face, the ray crosses both.
- `x=3880.4 z=-1673.4`: gpu 0, expected 1: a **cyan stained glass pane** (y85): a pane is 2/16 thin in the block centre, the ray at .4 misses it. The game
  column scan counts the block.
Nothing to fix; `behindT`, glass stacks and underwater rays are judged from the scene images in 4.1 (they are not covered by the probe's vertical grid).
