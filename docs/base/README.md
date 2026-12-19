# Base: the VulkanMod fork

VulkanMod (LGPL-3.0) from upstream tag `0.5.5` (MC 1.21.1). Remote `upstream`; `main` started at that tag.
Upstream code is under `net/vulkanmod`; ours under `net/vulkanmod/halcyon` and `net/vulkanmod/mixin/halcyon`.
Mod id stays `vulkanmod`.

## Edits to upstream files (keep this list complete)
| File | Edit |
|---|---|
| `vulkan/Renderer.java` | `GpuTimers.frameBegin` before `mainPass.begin`, `frameEnd` before `mainPass.end`, `destroy` in `cleanUpResources` |
| `vulkan/Vulkan.java` | validation layers follow `-Dhalcyon.validation`; frees leftovers at exit; allocator gives device addresses |
| `vulkan/Renderer.java` | one render-finished semaphore per swapchain image (not per frame slot) |
| `vulkan/device/DeviceManager.java` | no device layers; `RtSupport.check`, ray tracing extensions and features |
| `vulkan/memory/MemoryManager.java` | `freeLeftovers` |
| `gl/VkGlFramebuffer.java` | `destroyAll` |
| `vulkan/memory/buffer/VertexBuffer.java`, `IndexBuffer.java` | `RtSupport.geometryUsage()` added to the usage |
| `render/chunk/WorldRenderer.java` | calls `OffViewMeshing.update` once per frame; `isSectionCompiled` requires `seen` |
| `render/chunk/RenderSection.java` | `setDirty` wakes `OffViewMeshing`; `seen` flag |
| `render/chunk/graph/SectionGraph.java` | sets `seen` on sections the walk reaches |
| `render/chunk/RenderSection.java` (again) | `release()`; `resetDrawParameters(type)` frees through `DrawBuffers.free` (upstream scaled the offset twice and freed nothing) |
| `render/chunk/buffer/DrawBuffers.java` | vertex buffers start at 16,384 vertices, not 60,000 to 250,000 (-110 MB at distance 12); `forEachRange(section, sink)` lists a section's (layer, vertex buffer, first vertex, count) ranges for ray tracing structures (G0) |
| `render/chunk/buffer/AreaBuffer.java` | reserved and used byte counts for the bench |
| `mixin/chunk/LevelRendererMixin.java` | `blockChanged` tells `OffViewMeshing` |
| `render/vertex/CustomVertexFormat.java`, `VertexBuilder.java` | terrain vertex 16 -> 20 bytes: `Material` element (ushort table row, ushort spare) at byte 16 |
| `render/vertex/TerrainBufferBuilder.java`, `TerrainBuilder.java` | write the material word per vertex; `setBlockAttributes` / `setFluidAttributes` set it from `Materials` |
| `vulkan/shader/GraphicsPipeline.java` | vertex input: `GENERIC` ushort x2 -> `R16G16_UINT` |
| `render/chunk/build/renderer/BlockRenderer.java`, `.../frapi/render/AbstractBlockRenderContext.java` | no ambient occlusion and no face shade while ray tracing is on (`Materials.bakedShading()`) |
| `render/chunk/build/renderer/FluidRenderer.java` | sets the fluid material; while ray tracing: no baked shade, no flipped second face (water counts once) |
| `render/chunk/build/task/BuildTask.java` | debug only: `WaterVolumeCheck.check` after the quads are written |
| `vulkanmod.mixins.json` | lists our `halcyon.*` mixins |
| `build.gradle` | pack's Loader and Fabric API, Loom 1.19.7, suite and bench flags, unit tests |
| `gradle.properties`, `settings.gradle`, Gradle wrapper (9.9) | toolchain and names |

## Build and run
- `./gradlew build -q` (JDK 21). `./gradlew test` for unit tests.
- Suite: `./gradlew runClient -PwithGeoforge` (needs `ModCreation/mod/build/libs/geoforge-0.1.0.jar`).
- Validation layers: `-PhalcyonValidation=true`.
- Left out of the suite: Sodium, Iris and the other render mods (they cannot run on Vulkan).

## Ray tracing support (`halcyon/rt/RtSupport.java`)
Decided once before the device is created, from the driver's extensions and features (never GPU names). On: acceleration
structure, ray query and deferred host operations, buffer device address, and geometry buffers usable as build input.
Off: a toast on the title screen and a log line say why; the game is plain VulkanMod.
`-PhalcyonNoRt` forces the fallback.

## Meshing out of view (`halcyon/rt/OffViewMeshing.java`)
Upstream meshes only what the camera can see; rays need the rest. With ray tracing on, every section within render
distance is meshed, nearest first, only while the builder threads are idle. Air sections are skipped. Once a full pass
finds nothing it stops, until the camera changes section or a section is marked dirty.
- **Below-surface cut (`CaveCut`):** beyond 8 chunks, a section the camera never saw, more than 8 blocks under the
  lowest ground of its column and the 8 around it, is not built; off while the camera is underground. Ground is the
  highest solid block, walked down from `WORLD_SURFACE` (the client's height maps stop at water and leaves). Ones built
  while near are freed beyond 10 chunks. `-PhalcyonCaveCut=<chunks>`, 0 = off. Holes can only be checked at 2.6.
- **1000 builds per second:** starting one copies chunk data on the render thread (about 25 us), and every arriving
  chunk dirties its neighbours. Unlimited, a fast flight cost 0.08 ms a frame. Above that pace the far side lags.
- **Block edits:** sections next to a changed block are started at once, past the idle wait and the limit (64 a frame).
  Flying, an edit behind the camera took 16 ms to mesh (worst 33) without this, 0.8 ms (worst 1.6) with it.
- **Entities:** vanilla skips those in unbuilt sections. A section only counts as built once the camera's sight walk
  has reached it (`RenderSection.seen`), or mobs in caves would be drawn.
At render distance 12: about 18,000 meshed sections instead of 250 to 1,000, and +460 MB of video memory.
`-PhalcyonNoOffView` turns it off (dev flag, to compare). Tested by the `edit` and `edit-flight` scenes.

## Materials and the terrain vertex (`halcyon/material/`, 2.3)
- `Materials`: the table (`Material` rows, deduplicated; a few dozen rows however many block states) and the block
  state -> row lookup, guessed from block class, registry name and light emission until LabPBR (M3). Row 0 is the
  default. Reserved, unread until M3: `translucency`, `scatterColor`, `scatterDistance`. Water and glass absorption
  are placeholders.
- Vertex = position 8, UV 4, colour 4, **material word 4** (row in the low 16 bits, 16 spare bits). Water and glass are
  never in a solid's layer (own render layers); leaves carry `FLAG_FOLIAGE | FLAG_LEAVES` for M4.
- With ray tracing on (`Materials.bakedShading()` false): no baked AO or face shade, and water gets one face per
  boundary. With it off (`-PhalcyonNoRt`) meshes are as upstream's; `-PhalcyonBakedShading` brings them back with rays on (debug). Colour keeps biome tint and the lightmap value.
- Water inset: faces sit 0.001 inside their block, so a ray measures N blocks of water to within about 0.002.
- Test: `-PhalcyonWaterCheck` (`WaterVolumeCheck`) casts a ray down every column of each freshly built section and
  compares its length inside water with the blocks; scene `water` builds pools (depth 1-4, stairs, slab, waterlogged
  stairs and slab) with its `rig`. JSON `waterCheck`: plain columns must match within 0.01.

## Validation
Clean since M2 step 2.0 (`-PhalcyonValidation=true`). Keep it that way: any message is a bug.

## Gotchas
- A minimised window never finishes loading.
- Opening an existing Geoforge world asks to confirm "experimental settings"; the bench answers it.
- A second launch while one is running fights over `run/`.
| `vulkan/Renderer.java` | `AccelFrame.record` after `GpuTimers.frameBegin`, outside the render pass, once per frame (a `flushing` flag skips the re-begin in `flushCmds`); `AccelFrame.shutdown` in `cleanUpResources` (2.4) |
| `render/chunk/buffer/DrawBuffers.java`, `render/chunk/RenderSection.java` | `AccelFrame.meshChanged(section)` after `upload`, after `free(section, type)` and in `reset()`: the scheduler's only inputs (2.4) |
| `mixin/render/BufferUploaderM.java` | `EntityCapture.capture(meshData)` before the draw in `drawWithShader`: a ray tracing copy of entity draws (2.5) |
| `vulkan/pass/DefaultMainPass.java` | `AccelFrame.recordLate` between `endRenderPass` and the present transition: entity structures and the top level, outside any render pass (2.5) |
| `vulkan/Renderer.java` | `PrimaryPass.captureDepth()` in `clearAttachments` on a depth clear: the raster depth buffer is copied before the game clears it for the hand (2.6) |
| `vulkan/framebuffer/SwapChain.java` | colour image usage + TRANSFER_DST, depth + TRANSFER_SRC (debug view blit, depth copy); `getDepthAttachment()` (2.6) |
| `render/chunk/buffer/AreaBuffer.java` | stable area number (`AreaAddresses`), set on every (re)allocation and cleared in `freeBuffer`; the primary pass follows reallocated buffers (2.6) |
| `render/chunk/buffer/DrawBuffers.java` | `forEachRange` also reports the area number (2.6) |
