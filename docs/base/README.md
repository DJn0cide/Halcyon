# Base: the VulkanMod fork

VulkanMod (LGPL-3.0) from upstream tag `0.5.5` (MC 1.21.1). Remote `upstream`; `main` started at that tag.
Upstream code is under `net/vulkanmod`; ours under `net/vulkanmod/halcyon` and `net/vulkanmod/mixin/halcyon`.
Mod id stays `vulkanmod`.

## Edits to upstream files (keep this list complete)
| File | Edit |
|---|---|
| `vulkan/Renderer.java` | `GpuTimers.frameBegin` before `mainPass.begin`, `frameEnd` before `mainPass.end`, `destroy` in `cleanUpResources` |
| `vulkan/Vulkan.java` | validation layers follow `-Dhalcyon.validation`; frees leftovers at exit |
| `vulkan/Renderer.java` | one render-finished semaphore per swapchain image (not per frame slot) |
| `vulkan/device/DeviceManager.java` | no device layers |
| `vulkan/memory/MemoryManager.java` | `freeLeftovers` |
| `gl/VkGlFramebuffer.java` | `destroyAll` |
| `vulkanmod.mixins.json` | lists our `halcyon.*` mixins |
| `build.gradle` | pack's Loader and Fabric API, Loom 1.19.7, suite and bench flags, unit tests |
| `gradle.properties`, `settings.gradle`, Gradle wrapper (9.9) | toolchain and names |

## Build and run
- `./gradlew build -q` (JDK 21). `./gradlew test` for unit tests.
- Suite: `./gradlew runClient -PwithGeoforge` (needs `ModCreation/mod/build/libs/geoforge-0.1.0.jar`).
- Validation layers: `-PhalcyonValidation=true`.
- Left out of the suite: Sodium, Iris and the other render mods (they cannot run on Vulkan).

## Validation
Clean since M2 step 2.0 (`-PhalcyonValidation=true`). Keep it that way: any message is a bug.

## Gotchas
- A minimised window never finishes loading.
- Opening an existing Geoforge world asks to confirm "experimental settings"; the bench answers it.
- A second launch while one is running fights over `run/`.
