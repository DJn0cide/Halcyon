# M3 step 3.3: block light and emission

## What exists
- `rt/LightList.java`: the glowing blocks near the camera as a short list of sphere lights. Sections within 64 blocks of the camera
  (`-Dhalcyon.rt.blockLightRadius`) are scanned lazily on the render thread, at most 1 ms a frame: one palette test
  (`LevelChunkSection.maybeHas`) says whether a section holds any block with light emission; only those are walked block by block.
  Emitters buried inside a section (all six neighbours glowing or opaque, e.g. the inside of a lava lake) are skipped.
  The result is cached per section and dropped by the `blockChanged` hook (`LevelBlockChangedM`), so edits relight on the next frame.
- `rt/LightClusters.java` (pure, unit tested): emitters in the same 4x4x4 cell and colour become one sphere light: position =
  centre weighted by level squared, radius = 0.4 + half the cluster's longest side, intensity = power x sum of (level/15)^2,
  reach = highest level + 2 + radius. A lava lake of 256 blocks becomes 16 lights with the same total power.
- `Materials.emissionColour(state)`: colour of a light by block name (soul = blue, redstone = red, sea lantern = cyan, amethyst/
  portal = violet, glowstone/end rod/beacon = yellow-white, torch/lantern/campfire/fire/lava/magma/shroomlight = warm orange,
  everything else a warm white). What a camera sees on the block itself is its texture, not this colour.
- `shade.comp`, `blockLight(o, n)`: the nearest `cap` lights (binding 16, per frame slot, 32 bytes each) are looped over per pixel,
  one is picked by its estimated contribution (power x smooth window x cosine / distance squared; a one-pass weighted pick, no
  reuse between pixels), one visibility ray goes to a point inside the cone the sphere fills. Contribution = surface radiance of
  the sphere x solid angle x cosine x window / pi, divided by the pick probability. Visibility rays stop 0.6 blocks short of the
  sphere so the lamp's own block does not shadow itself. Light is cut smoothly to zero at its reach, `1 - (d/reach)^4` squared.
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
- A light's own block would shadow it: visibility stops `LIGHT_PAD` (0.6) short of the sphere. Clusters of several blocks use a
  bigger sphere, so the pad is only a first guess there; look at lava and glowstone ceilings in 3.5.
- The list is the nearest lights to the *camera*, not to each hit point: a surface far from the camera and near a torch beyond
  the cap or beyond 64 blocks gets no block light. Fine up to the roadmap's range; a light grid would fix it (BACKLOG).
- Lights of entities (a burning mob, a held torch), particles and moving block entities are not in the list (BACKLOG).
- Sections the camera has never been near are scanned when they come into range; the first frames after a teleport light only
  what is already scanned (budget 1 ms a frame).
