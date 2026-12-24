# M3 step 3.3: block light and emission

> **The light list, clusters and grid below were replaced on 2026-12-22 by the light tree: `../M5/lights.md`.** Still true: the light itself (sphere, window,
> power), `emissionColour`, what a camera sees of a lamp, and the notes about pads.

## What exists
- `rt/LightList.java`: the glowing blocks near the camera as a short list of sphere lights. Sections within 64 blocks of the camera
  (`-Dhalcyon.rt.blockLightRadius`) are scanned lazily on the render thread, at most 1 ms a frame: one palette test
  (`LevelChunkSection.maybeHas`) says whether a section holds any block with light emission; only those are walked block by block.
  Emitters buried inside a section (all six neighbours glowing or opaque, e.g. the inside of a lava lake) are skipped.
  The result is cached per section and dropped by the `blockChanged` hook (`LevelBlockChangedM`), so edits relight on the next frame.
- `rt/LightClusters.java` (pure, unit tested): emitters in the same 4x4x4 cell and colour become one **cluster**: centre weighted by
  level squared, bounding radius = 0.4 + the farthest member, intensity = power x sum of (level/15)^2, reach = highest level + 2 +
  radius, and the list of its real emitter blocks (position + weight). A lava lake of 256 blocks becomes 16 clusters. The cluster
  only decides which light is picked; the light that is *sampled* is one of its members.
- `Materials.emissionColour(state)`: colour of a light by block name (soul = blue, redstone = red, sea lantern = cyan, amethyst/
  portal = violet, glowstone/end rod/beacon = yellow-white, torch/lantern/campfire/fire/lava/magma/shroomlight = warm orange,
  everything else a warm white). What a camera sees on the block itself is its texture, not this colour.
- `shade.comp`, `blockLight(o, n)`: the nearest `cap` clusters (binding 16, per frame slot: 48 bytes a cluster, then 16 bytes a member,
  8192 members at most) are looped over per pixel, one cluster is picked by its estimated contribution (power x smooth window x
  cosine / distance squared; a one-pass weighted pick, no reuse between pixels), then one of its members by weight, and one
  visibility ray goes to a point inside the cone that member's 0.4-block sphere fills. Contribution = radiance of the sphere x solid
  angle x cosine x window / pi, divided by the pick probabilities (the member's weight cancels). Visibility rays stop 0.6 blocks short
  of the sphere so the lamp's own block does not shadow itself; a point nearer than that is not shadowed. Light is cut smoothly to
  zero at the member's reach, `1 - (d/reach)^4` squared.
- Emission seen directly: a camera ray that hits a glowing block adds albedo x 4 x (level/15)^2 (the G-buffer's material channel).
- Block light is next-event only: bounce rays (3.4) must not add the emission of what they hit as well, or it counts twice.
- Reference mode loops over up to 1024 lights (the cap is ignored); the shaded view uses `-Dhalcyon.rt.blockLights` (default 64,
  `-PhalcyonBlockLights=<n>`, 0 = none). `-Dhalcyon.rt.blockLightPower` (default 14, `-PhalcyonBlockLightPower`) is the intensity
  of a level-15 white block: a white wall two blocks from a torch gets radiance 1, 4 blocks 0.25, 9 blocks 0.04.
- Report fields: `lightsUsed`, `lightClusters`, `lightSections`, `lightScanMsPerFrame`.

## Numbers (native 1440p, time 18000 for the rigs, three runs)
| scene | lights | shade GPU ms | frame ms avg | 1% low |
|---|---|---|---|---|
| `lights-many` (81 lanterns in view), cap 0 | 0 | 0.461-0.462 | 1.146-1.149 | 2.28-2.31 |
| same, cap 64 | 64 | 0.948-0.950 | 1.689-1.695 | 3.33-3.44 |
| `gbuffer-forest` (day, 64 weak emitters near), cap 64 | 64 | 2.20-2.26 | 4.32-4.53 | 8.6-9.0 |
Cost of 64 lights where almost every pixel is lit by several: +0.49 ms (the plan's block light envelope is 0.5). Forest: +0.1 ms
(shade was 2.10-2.14 ms before). Scan 0.02-0.05 ms a frame. Validation 0 messages. Reference convergence of `lights-ref`
(two seeds, 400 frames): 51.7 dB. Rig `lights-rig` (torch, lantern, soul lantern, glowstone, sea lantern, lava, a pillar's shadow):
`debug/lighting/shots/lights-rig_*_18000_clear_after.png`. Both rigs are `rig` scenes that build and remove themselves.

## Gotchas
- **Fixed 2026-12-19 (user report: dark discs on floors, light coming from empty places, domes on a castle).** The first version
  sampled the cluster as one sphere at its centre: the centre of two lanterns three blocks apart is in empty air (light seemed to
  come from there), and a point inside that sphere returned 0 (a dark disc as wide as the cluster). The pad was not the cause. Fix:
  sample a real member block of the cluster, with no inside-the-cluster cutoff (only inside the 0.4 sphere of the member itself).
  Before/after: `debug/lighting/shots/lights-many_floor_18000_clear_{before,after}.png`; cost after: 64 clusters in a field of 81
  lanterns +0.53 ms at 1707x960 with one bounce (lights are also picked at the bounce vertex), forest +0.04-0.18 ms.
- A light's own block would shadow it: visibility stops `LIGHT_PAD` (0.6) short of the sphere. A full block (glowstone) fits
  (its face is 0.5 from its centre); look at lava and glowstone ceilings in 3.5.
- The list is the nearest lights to the *camera*, not to each hit point: a surface far from the camera and near a torch beyond
  the cap or beyond 64 blocks gets no block light. Fine up to the roadmap's range; a light grid would fix it (BACKLOG).
- Held items have a list of their own (`../M5/final-image.md`). Lights of other entities (a burning mob, a dropped torch), particles and moving block entities are not in the list (BACKLOG).
- Sections the camera has never been near are scanned when they come into range; the first frames after a teleport light only
  what is already scanned (budget 1 ms a frame).
