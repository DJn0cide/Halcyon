# M2 design: contracts that later milestones rely on

## Code layout (`net/vulkanmod/halcyon/rt`), one job per class
`RtSupport` (checks) · `SceneAccel` (entry point; sources implement `AccelSource`, built `Tlas`, helpers in `AccelUtil`) · `ChunkAccel`, `EntityAccel`, `FarAccel` · `Tlas` · `TraceProbe` (debug) ·
`Materials` (table) · `GBuffer` (targets, single source of the layout) · `PrimaryPass`, `DebugPass`.
Ray queries in compute shaders. No vendor paths. Unused features are left out of the shader build
(specialization constants). Subgroup size is queried, never assumed.

## Geometry
- Sources: chunks, entities, far tiles. Far tiles come from Farfield (tile added / changed / removed; 64x64 columns
  of vertical runs, block ids, biome tint) and are turned into triangles here.
- Instance masks: opaque, cutout, water, glass, entity, hand, particle (reserved). Water and glass never share
  geometry with solids.
- Foliage moves from M4 (4.7): keep it separable from static terrain (its quads in their own range of the section), so it can get its own geometry then. Its shadows and reflections move too, and it needs motion vectors.
- Static geometry: fast-trace + compaction. Entities: refit while vertex count is unchanged, else rebuild.
- World-space TLAS rebased on a 1,024-block grid; the camera offset goes to the shaders (camera-relative instance
  transforms would force a rebuild every frame). All distances 32-bit float (half floats end at 65,504, far terrain
  reaches 65,536).
- Two kinds of BLAS per section (small ones of a column are joined, see README 2.4 refinements; instance origin is then the column, each geometry has its own transform): solid + cutout + foliage range (opaque geometry flag on the solid part), and water + glass, so
  shadow and visibility rays can skip water by instance mask. Chunk BLAS read the chunk buffers directly
  (`R16G16B16A16_SNORM`, stride 20, geometry transform 32767/2048 and +4).
- Builds go through one scheduler with a per-frame budget, nearest first.
- Not everything within render distance is built: beyond 8 chunks, unseen sections below ground are left out while the
  camera is above ground (`README.md`, 2.2b). Later passes must not assume the ground is solid geometry all the way down.

## Materials
One table indexed by block state, shared by chunks, entities and far tiles: roughness, metal, emission, medium
(none, water, glass), absorption and tint, flags. Vertices grow from 16 to 20 bytes to carry the index.
LabPBR fills the table later. The roadmap needs room here now, unused until M3: translucency (foliage, 3.2) and
a scattering colour and distance (subsurface, after version 1). Bounce spread follows roughness (3.2), already a field.
Of the 4 new vertex bytes, 2 index the table and 2 stay spare (moving foliage may need a sway weight).
Built in 2.3: rows are shared (many block states, one row), so the table stays small; the vertex stores the row.

## G-buffer (written by the primary pass)
| Signal | Notes |
|---|---|
| demodulated albedo | no baked light or AO |
| geometric normal, shading normal | geometric for ray offsets and history |
| roughness, metal, material id, emission | from the table |
| view depth, hit distance | float32 |
| motion vectors | including sky and moving entities; jitter hook for M4 |
| surface flags | terrain, foliage, water, glass, entity, hand, in-water |
| ray cone width | picks the texture mip |

Water and glass: the pass records the surface and, behind it, the first opaque hit. Alpha test happens inside the
ray query; fully opaque triangles are separated so they skip it (opacity micromaps can plug in later).

## Reserved for M3 and later (interfaces named now, not built)
- `visibility(from, to)` returns RGB transmittance: opaque any-hit first, water and glass only if unblocked.
- A ray carries its medium. Path length inside a medium = sum of exit distances - sum of entry distances (+ end
  distance if it ends inside). Order of hits does not matter; needs closed volumes.
- Water scattering: one sample along the segment with its own ray to the sun, so volumes lit from the side work.
- Signals: diffuse (without first-surface colour) + hit distance, specular + hit distance, transmission, sun
  transmittance (RGB) + blocker distance. No ReSTIR, denoiser or history in the base.
- `skyRadiance(origin, direction)` for every miss; path transmittance for sun colour (atmosphere, clouds).
- `waterSurface(position, time)` gives height and normal for tracing, caustics and motion.
- Light list: capped, one light picked per hit, no reuse; accepts temporary lights. Reference mode ignores the cap.

## Particles (after M3, not in the base)
Drawn by the game over the traced image, lit cheaply (M3: Particle lighting Simple / Lit). Then three settings,
each **Off / 16 blocks / 32 blocks** from the camera:
| Setting | How | High default |
|---|---|---|
| Particle lights | glowing particles grouped into at most 16 soft lights; no extra rays | 16, if negligible |
| Particle shadows | particle structure tested by sun rays | Off until measured |
| Particle reflections | same structure, reflection and refraction rays only | Off (Ultra) until measured |
Sources that already are lights (torch flames) are not counted twice.
