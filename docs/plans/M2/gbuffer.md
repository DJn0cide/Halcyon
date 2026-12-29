# G-buffer pass and debug views (M2 step 2.6)

One ray per pixel from the camera against the live top level, written to the G-buffer, compared with the raster depth.
Code: `rt/PrimaryPass.java` (host), `rt/GBuffer.java` (images, the one place that lists them), `rt/FrameCamera.java`,
`rt/AreaAddresses.java`, shader `assets/vulkanmod/halcyon/primary.comp`. Runs only with `-PhalcyonAccel` plus
`-PhalcyonPrimary` or a debug view (debug flags until M3 lighting; see DECISIONS).

## Layout (2560x1440: 126.6 MB, estimate was 100-150)
hitT R32F (-1 sky), behindT R32F (first opaque hit behind water or glass), albedo RGBA8, geometric normal RG16_SNORM
(octahedral; the shading normal aliases it until M3 normal maps), material RGBA8 (roughness, metal, emission/15), ids
R32UI (kind | material row << 8 | flags << 24, M4 4.2: `../M4/contract.md`), motion RG16F (uv units; static world, entities in M4), debug RGBA8, raster depth copy.
Kinds: sky 0, terrain 1, water 2, glass 3, entity 4, hand 5, far 6. Ray cone width = pixel spread x t (no normal maps yet).

## Frame order
Main pass ends, then `AccelFrame.recordLate` (entity structures, top level), then `PrimaryPass.record`: depth copy was
taken earlier, counters cleared, one dispatch (8x8 groups), debug view blitted onto the swapchain image, counters read
back two frames later. Swapchain colour usage gets TRANSFER_DST, depth TRANSFER_SRC (docs/base).

## Facts worth keeping (each cost time)
- **The game clears depth before the hand.** The raster depth is copied in `Renderer.clearAttachments` on the first depth
  clear after `renderLevel` began (`FrameCamera.capture` calls `PrimaryPass.newFrame`). Hooks at the hand or at the end of
  `renderLevel` see a cleared buffer.
- **Infinite far plane:** ndc depth = 1 - 0.05/d, so depth 1 is infinity; rays are built at ndc z 0.5. Title-screen
  projections are not finite: the pass skips those frames.
- **Vertex data is read live from the chunk buffers.** The shading table (SceneAccel) stores (area number, byte offset),
  never an address: an area's vertex buffer is replaced when it grows. `AreaAddresses` gives every area a stable number;
  `PrimaryPass` writes each frame's table of current addresses (binding 15); a freed area reads 0 and the shader skips
  it (grey surfaces). Storing addresses crashed the GPU (`VK_ERROR_DEVICE_LOST`) at random and caused 30% depth mismatches.
- **So the vertices must outlive the structure.** A structure waiting for its rebuild is still traced; the game had given its old vertices to another
  chunk (scrambled chunks for a moment while flying), or freed the whole area (far terrain in flat grey, for ever, after lowering the render
  distance). `VertexPins` counts the segments and areas structures still use: `MemoryManager.freeSegments` and `AreaAddresses.recycle` wait for them,
  discarded sections drop their structures at once (`AccelScheduler.discardAll`, `meshChanged`). Area numbers are reused, or the table fills on long flights.
- **Leaves left behind in plain grey (2026-12-29):** a structure whose vertices are gone is traced for ever as grey if nobody drops it. Two ways led there: a section emptied while its structure was
  being merged into its area's (`AccelScheduler.emptied`, `handedOn`), and a section moved to another place while a builder thread still read where it stands: the mesh of one place came out at
  another (`ChunkTask.at`, `CompileResult.stillThere`: a result for a place the section has left is thrown away). `noVerticesWorstPercent` in the bench report (with `-PhalcyonDepthCheck`) says how much of a picture is grey.
- **Primary rays cull back faces like the raster does** (chunk instances only; entities, hand and far tiles are two sided). With the camera under water they do not: the surface above is seen from its back (`F.histInfo.y`, M5 repairs R9).
  Without it the ray hit the underside of leaf blocks through holes: 7.1% -> 1.4% mismatch in the forest.
- **Alpha test in the ray query** at the raster's mip level (ray cone, `LOD_BIAS = -1` found by sweeping; the sampler adds
  its own -0.5). Thresholds 0.1 to 0.5 give the same result (binary alpha), 0.5 for leaves, 0.1 for other cutouts.
- Depth comparison counters live in workgroup memory and are added once per group: per-pixel global atomics cost 2 ms.
- Clouds draw into the raster depth but are not in the scene: the bench turns them off while the pass runs.

## Depth match (bench JSON `accelLive.primary`)
Classes: both miss, match (0.15 + 0.5% of distance), mismatch, ray only, raster only. Report fields: `mismatchPercent`,
`differenceBuckets`, `mismatchWhere` (ray nearer/farther, by raster distance, front/back face, foliage or not),
`hitsByKind`, `gbufferMB`. Hand pixels are skipped. `noVerticesWorstPercent` (grey) and `wrongVerticesWorstPercent` (the vertices are not where the
ray hit) are the worst frame of the run and must be 0: scenes `chunks-shrink`, `chunks-storm` with `halcyonDepthCheck`, `halcyonCaveCut=4`.
Remaining differences: thin foliage (cross-quad plants and leaf texels at distance) where one side hits a texel the other
discards: 70% of the mismatch in the forest. Cause of the texel differences is not found (see BACKLOG).

## Debug views
`-PhalcyonDebugView=<name>`: albedo, normal, depth, material, kind, motion, depthdiff (green match, blue ray nearer, red
ray farther, yellow ray only, magenta raster only), solid (behind water), instance, rasterz, sunvis (M3: a visibility ray to a fixed sun; grey 0.1 = facing away), shaded and reference (M3 3.1, `shade.comp`, docs/plans/M3/shading.md). `PrimaryPass.setCamera` and the
scene field `rtCamera` look at the structure from another position. The Debug settings page gets the choice in 2.7.
