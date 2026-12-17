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
| `render/chunk/WorldRenderer.java` | calls `OffViewMeshing.update` once per frame |
| `render/chunk/RenderSection.java` | `setDirty` wakes `OffViewMeshing` |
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
distance is meshed, nearest first, 16 per frame, only while the builder threads are idle. Once a full pass finds
nothing it stops, until the camera changes section or a section is marked dirty.
At render distance 12: about 18,000 meshed sections instead of 250 to 1,000, and +460 MB of video memory.
`-PhalcyonNoOffView` turns it off (dev flag, to compare). Edits out of view are not yet tested (`edit` scene).

## Validation
Clean since M2 step 2.0 (`-PhalcyonValidation=true`). Keep it that way: any message is a bug.

## Gotchas
- A minimised window never finishes loading.
- Opening an existing Geoforge world asks to confirm "experimental settings"; the bench answers it.
- A second launch while one is running fights over `run/`.
