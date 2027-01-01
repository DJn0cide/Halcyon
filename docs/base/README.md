# Base: the VulkanMod fork

VulkanMod (LGPL-3.0) from upstream tag `0.5.5` (MC 1.21.1). Remote `upstream`; `main` started at that tag.
Upstream code is under `net/vulkanmod`; ours under `net/vulkanmod/halcyon` and `net/vulkanmod/mixin/halcyon`.
Mod id stays `vulkanmod`.

## Edits to upstream files (keep this list complete)
| File | Edit |
|---|---|
| `fabric.mod.json`, `Initializer.java`, `Vulkan.java`, `DebugScreenOverlayM`, `SystemReportM`, `VOptionScreen.java` | name Halcyon, credits, no logo and support link of VulkanMod. The mod id stays `vulkanmod`: other mods ask for it, and both can never be installed together |
| `Initializer.java` | `SlRuntime.makeFolders`: empty `halcyon/fsr` and `halcyon/dlss` at startup |
| `mixin/render/frame/MinecraftMixin.java` | a world opened from inside a frame (quick play) starts a new frame after loading: C2ME's OpenCL text drew into the one already sent and crashed |
| `mixin/texture/MTextureUtil.java` | priority 900 and `prepareImage` binds through the game's own `bind`: owo lib (needed by Deeper and Darker) hooks that call and crashed the start |
| `vulkan/Renderer.java` | `GpuTimers.frameBegin` before `mainPass.begin`, `frameEnd` before `mainPass.end`, `destroy` in `cleanUpResources` (the profiler is always on). The ray tracing calls are no longer here: `RendererM` (below) |
| `vulkan/Vulkan.java` | validation layers follow `-Dhalcyon.validation`; frees leftovers at exit; allocator gives device addresses |
| `vulkan/Renderer.java` | one render-finished semaphore per swapchain image (not per frame slot); a recorded frame is always submitted, also when the window was resized meanwhile (upstream dropped it: structures and far tiles recorded in it were never made, and tracing them lost the card, 2026-12-24) |
| `vulkan/Synchronization.java`, `Vulkan.java`, `Renderer.java`, `queue/GraphicsQueue.java`, `render/texture/ImageUploadHelper.java`, `texture/VulkanImage.java`, `memory/MemoryManager.java` | graphics queue uploads are retired per epoch instead of waited for at the end of the frame; image barriers include compute shaders; `VulkanImage.doFree` frees its mip views (`uploads.md`) |
| `vulkan/device/DeviceManager.java` | no device layers; `RtSupport.check`, ray tracing extensions and features; `CrashRecorder.choose` |
| `vulkan/Renderer.java`, `Vulkan.java`, `pass/DefaultMainPass.java`, `memory/MemoryManager.java` | `CrashRecorder` (below): `begin`, `step`, `made`, and `lost` in the exceptions' texts |
| `vulkan/memory/MemoryManager.java` | `freeLeftovers` |
| `vulkan/memory/MemoryManager.java`, `render/chunk/buffer/AreaBuffer.java` | a freed vertex segment stays reserved while a ray structure reads it (`AreaBuffer.stillTraced`, `rt/VertexPins`) |
| `render/chunk/SectionGrid.java` | `freeAllBuffers` tells ray tracing that all sections are gone (`AccelFrame.sectionsDiscarded`) |
| `gl/VkGlFramebuffer.java` | `destroyAll` |
| `vulkan/memory/buffer/VertexBuffer.java`, `IndexBuffer.java` | `RtSupport.geometryUsage()` added to the usage |
| `render/chunk/WorldRenderer.java` | `isSectionCompiled` requires `seen` (the `OffViewMeshing.update` call is `WorldRendererM`) |
| `render/chunk/RenderSection.java` | `seen` flag (`setDirty` waking `OffViewMeshing` and `reset` telling the scheduler are `RenderSectionM`) |
| `render/chunk/graph/SectionGraph.java` | sets `seen` on sections the walk reaches |
| `render/chunk/RenderSection.java` (again) | `release()`; `resetDrawParameters(type)` frees through `DrawBuffers.free` (upstream scaled the offset twice and freed nothing) |
| `render/chunk/buffer/DrawBuffers.java` | vertex buffers start at 16,384 vertices, not 60,000 to 250,000 (-110 MB at distance 12); `forEachRange(section, sink)` lists a section's (layer, vertex buffer, first vertex, count) ranges for ray tracing structures (reads the area number through `StableArea`; the upload and free events are `DrawBuffersM`) (G0) |
| `render/chunk/buffer/AreaBuffer.java` | reserved and used byte counts for the bench (the stable area number is `AreaBufferM`) |
| `mixin/render/BufferUploaderM.java` | none any more: the entity draw copy is `BufferUploaderAccelM` (priority 1100, Mixin refuses to inject into another mixin's overwrite otherwise) |
| `render/vertex/CustomVertexFormat.java`, `VertexBuilder.java` | terrain vertex 16 -> 20 bytes: `Material` element (ushort table row, ushort spare) at byte 16 |
| `render/vertex/TerrainBufferBuilder.java`, `TerrainBuilder.java` | write the material word per vertex; `setBlockAttributes` / `setFluidAttributes` set it from `Materials` |
| `vulkan/shader/GraphicsPipeline.java` | vertex input: `GENERIC` ushort x2 -> `R16G16_UINT` |
| `render/chunk/build/renderer/BlockRenderer.java`, `.../frapi/render/AbstractBlockRenderContext.java` | no ambient occlusion and no face shade while ray tracing is on (`Materials.bakedShading()`) |
| `render/chunk/build/renderer/FluidRenderer.java` | sets the fluid material; while ray tracing: no baked shade, no flipped second face (water counts once) |
| `render/chunk/build/renderer/BlockRenderer.java` (again) | while ray tracing: faces with no transparent texel go to the solid layer (`material/OpaqueQuads`), so rays skip the alpha test; cutout blocks' side faces stay put (grass overlays lie in the same plane) |
| `render/chunk/build/renderer/FluidRenderer.java` (again) | while ray tracing, lava stays in the solid layer |
| `render/chunk/build/renderer/FluidRenderer.java` (a third time) | while ray tracing, water's corners carry smooth normals instead of a colour (`WaterNormals.java`) |
| `render/vertex/TerrainRenderType.java` | `SOLID` is in both compact draw sets, so the raster pass draws those faces |
| `vulkanmod.accesswidener` | `SpriteContents.originalImage` (the texel check) |
| `render/chunk/build/task/BuildTask.java` | debug only: `WaterVolumeCheck.check` after the quads are written |
| `render/chunk/build/RenderRegionBuilder.java`, `RenderRegion.java`, `build/biome/BiomeData.java`, `render/chunk/WorldRenderer.java` | copies of blocks, light and biomes are shared by all sections built in one frame (`newFrame`), working arrays kept per builder thread |
| `RenderRegion.java`, `task/BuildTask.java`, `frapi/render/AbstractBlockRenderContext.java`, `build/biome/BiomeData.java` | each block is marked solid or not when a section is loaded: a solid block shut in by six others is not asked for its model (`buried`), a full neighbour hides a face without comparing shapes. Packed ice hides nothing, shapes that depend on the place are asked. Sections of one biome share one array; where the 8 cells around agree, that is the biome |
| `vulkan/VRenderSystem.java` (`calculateMVP`), `vulkan/shader/Pipeline.java` (`updateUniforms`) | same results without throwaway matrices and iterators, once per draw |
| `render/chunk/build/color/TintCache.java`, `render/chunk/build/task/TaskDispatcher.java` | a tint asked outside the cached block range comes from the level (Nature's Spirit reads y -64 at any height and crashed every builder); a section that throws is logged (first 5) and skipped, the thread lives on |
| `mixin/util/CubicSamplerM.java`, `WeightedRandomM.java` | ours: the game's sky colour and weighted model choice without throwaway objects, same results |
| `vulkanmod.mixins.json` | lists our `halcyon.*` mixins; the ray tracing ones are `halcyon.accel.*` |
| `mixin/MixinPlugin.java` | `halcyon.accel.*` mixins apply only with `-Dhalcyon.rt.accel` (see "Ray tracing mixins") |
| `config/gui/VOptionScreen.java`, `VOptionList.java`, `config/option/Option.java` | a screen can take its pages from a supplier; a Halcyon button when Halcyon has a category; options can be greyed out with a reason (`setDisabled`) |
| `build.gradle` | pack's Loader and Fabric API, Loom 1.19.7, suite and bench flags, unit tests |
| `gradle.properties`, `settings.gradle`, Gradle wrapper (9.9) | toolchain and names |

## Crash recorder (`halcyon/prof/CrashRecorder.java`, 2026-12-24)
When the card is lost (`VK_ERROR_DEVICE_LOST`, "driver timeout") the log says what it was doing, and the crash report's first line has the short version:
- **Steps of the frame** (`VK_AMD_buffer_marker`): the card notes when it begins a step and when everything before it has ended. What lies between the two in the oldest unfinished frame was running. New pass: one
  `CrashRecorder.step(cb, "name")` before it.
- **The driver's report** (`VK_EXT_device_fault`): kind of fault and address. The address is matched with the buffers that have one, by their maker's class; freed ones are kept until another takes their place.
- Whatever the driver lacks is left out (NVIDIA has no buffer marker). Always on; `-PhalcyonCrashRecorder=false` to compare. Cost 0.01 ms a frame (`far-coast`, `m4-cost-f`, two launches each). Tried by losing the card on purpose (a wrong address for
  far land's tables, 2026-12-24): names the light pass and the address. **Gotcha:** never ignore the result of a fence wait: after a loss the next `vkAcquireNextImageKHR` without a time limit froze the game.

## Build and run
- `./gradlew build -q` (JDK 21). `./gradlew test` for unit tests.
- Suite: `./gradlew runClient -PwithGeoforge` (needs `ModCreation/mod/build/libs/geoforge-0.1.0.jar`).
- Far land without Geoforge and the pack: `-PwithFarfield`; `bench.py` with `BENCH_MODS=-PwithFarfield`. `-PfarfieldNoise="x:z;x:z"` compares its guesses with real chunks (Farfield's `docs/any-world.md`).
- Garbage collector: generational ZGC, 10 GB (`-Pheap=16G` for more); `-Pg1` for Java's default (why: `docs/plans/M7/far-land.md`, gotchas).
- Validation layers: `-PhalcyonValidation=true`.
- Left out of the suite: Sodium, Iris and the other render mods (they cannot run on Vulkan).

## Ray tracing mixins (`mixin/halcyon/accel/`, since 2.7)
A feature that is switched off is not compiled in (CLAUDE.md). The frame work of ray tracing (on wherever the card can since 2026-12-24; `-PhalcyonAccel=false` turns it off, bench runs only have it with `-PhalcyonAccel`) hooks the
game only through mixins in `halcyon.accel.*`, which `MixinPlugin` applies only when `-Dhalcyon.rt.accel=true` is set at
launch: `RendererM` (structures before the main pass, depth capture, shutdown), `MainPassM` (late work after the pass),
`BufferUploaderAccelM` (entity draw copy), `DrawBuffersM`, `RenderSectionM`, `WorldRendererM`, `LevelBlockChangedM`
(section events, out of view meshing), `AreaBufferM` (stable area number, given back when the area is freed), `EntityHandM`, `EntityLevelM` (capture phases),
`FinalImageM` (the ray traced picture goes in before the interface), `EntityGlowM`, `ItemGlowM` (how much mobs and items glow).
Injections are `require = 1`: a wrong target stops the game at start, not silently.
What stays in upstream files on purpose: the device layer (`RtSupport`, `DeviceManager`, `Vulkan`, geometry usage on
`VertexBuffer`/`IndexBuffer`, the 20 byte vertex), because ray tracing support is a product requirement and is decided
by the driver, not by a flag; the profiler hooks (M1); and `WaterVolumeCheck` in `BuildTask`, a test hook with its own
flag that needs six locals. Everything else of `docs/base` is a read-only accessor or a counter.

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
- **LWJGL's stack** holds 64 KB a thread, and `VkInstance` lists every extension of the card on it: 76 KB on NVIDIA (RTX 4060, driver 621.47), so the game ended with "Out of stack space". `MixinPlugin.onLoad` asks for 512 KB.
- A minimised window never finishes loading.
- Opening an existing Geoforge world asks to confirm "experimental settings"; the bench answers it.
- A second launch while one is running fights over `run/`.
| `vulkan/Renderer.java` | `AccelFrame.record` after `GpuTimers.frameBegin`, outside the render pass, once per frame (a `flushing` flag skips the re-begin in `flushCmds`); `AccelFrame.shutdown` in `cleanUpResources` (2.4) |
| `render/chunk/buffer/DrawBuffers.java`, `render/chunk/RenderSection.java` | `AccelFrame.meshChanged(section)` after `upload`, after `free(section, type)` and in `reset()`: the scheduler's only inputs (2.4) |
| `mixin/render/BufferUploaderM.java` | `EntityCapture.capture(meshData)` before the draw in `drawWithShader`: a ray tracing copy of entity draws (2.5) |
| `render/VBO.java` | fetches the shared index buffer at every draw instead of keeping it: it is freed when it grows (5.12) |
| `vulkan/memory/buffer/index/AutoIndexBuffer.java` | `checkCapacity` doubles until it fits, not once (5.12) |
| `vulkan/pass/DefaultMainPass.java` | `AccelFrame.recordLate` between `endRenderPass` and the present transition: entity structures and the top level, outside any render pass (2.5) |
| `vulkan/Renderer.java` | `PrimaryPass.captureDepth()` in `clearAttachments` on a depth clear: the raster depth buffer is copied before the game clears it for the hand (2.6) |
| `vulkan/framebuffer/SwapChain.java` | colour image usage + TRANSFER_DST, depth + TRANSFER_SRC and _DST (picture blit, depth copy both ways); `getDepthAttachment()` (2.6) |
| `vulkan/Renderer.java`, `framebuffer/SwapChain.java`, `device/DeviceManager.java`, `Vulkan.java`, `mixin/debug/DebugScreenOverlayM.java` | frame generation (`docs/plans/frame-generation.md`): `swapchainIsWrong` in `beginFrame`, `beforePresent`; the old swapchain goes before another presenter takes over; more queues per family; `waitIdle` drains AMD's presenter, goes through Streamline when DLSS frame generation is there and is the only `vkDeviceWaitIdle`; the surface made again through Streamline; `DlssFrameGen.renderStarts`, `nextFrame` (Reflex sleeps right before the mouse is read), `afterPresent`; VSync off for DLSS; the F3 line |
| `render/chunk/buffer/AreaBuffer.java` | stable area number (`AreaAddresses`), set on every (re)allocation and cleared in `freeBuffer`; the primary pass follows reallocated buffers (2.6) |
| `render/chunk/buffer/DrawBuffers.java` | `forEachRange` also reports the area number (2.6) |
| `render/chunk/build/task/*`, `build/thread/BuilderResources.java` | a task keeps the place its section had when it was made (`at`); results for a section that has moved are thrown away (2026-12-29) |
| `render/chunk/RenderSection.java`, `buffer/DrawBuffers.java` | `hasMesh`: a section that never had anything uploaded needs no clearing (half of all sections in flight) |
| `render/chunk/build/biome/BiomeData.java` | a section with one biome only is not asked 64 times |

## Moving foliage (4.7, `docs/plans/M4/foliage.md`)
Upstream files touched: `QuadFacing` (new `FOLIAGE` range after `UNDEFINED`), `DrawParametersBuffer.FACINGS` 8, `DrawBuffers` (draws the
foliage range with and without face culling; `RangeSink` says which range is foliage), `TerrainBuilder.materialWord`, `BlockRenderer`
(sway bits and foot anchoring per vertex), `terrain.vsh`/`.json` of both terrain pipelines, `Uniforms` (`SwayClock`, `SwayRadius`).

## Profiler overlay (`docs/profiler/overlay.md`)
Upstream files touched: `Initializer` (registers its keys), `en_us.json` (key names), `build.gradle` (includes
`fabric-key-binding-api-v1`).
