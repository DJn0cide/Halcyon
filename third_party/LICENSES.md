# Third-party pieces
| Piece | Licence | Distributable | Obligations / notes |
|---|---|---|---|
| VulkanMod 0.5.5 (xCollateral) | LGPL-3.0 (`LICENSE`) | yes | publish the source of our changes; keep licence and credit |
| LWJGL 3.3.3 (vulkan, vma, shaderc) | BSD-3-Clause; bundled natives under their own (VMA MIT, shaderc Apache-2.0) | yes | keep notices |
| Fabric API modules (bundled) | Apache-2.0 | yes | keep notices |
| Gradle wrapper | Apache-2.0 | yes | build only |
| JUnit 5 | EPL-2.0 | not shipped | tests only |
| Geoforge content mods | various | not shipped | test suite only |
| AMD FidelityFX / FSR runtime (SDK 2.4+) | AMD custom licence (binary-only redistribution, no reverse engineering; samples MIT) | **no: not shipped, not downloaded** | the player supplies `amd_fidelityfx_loader_vk.dll` + `amd_fidelityfx_upscaler_vk.dll` into `halcyon/fsr/`; the docs point to AMD's official release only; the repo ignores the SDK copy and `halcyon/fsr/`; re-read the licence before any release that mentions it |
| NVIDIA Streamline / DLSS / DLSS Ray Reconstruction (Streamline SDK 2.14+) | Streamline: MIT; the DLSS libraries (`nvngx_*.dll`): NVIDIA RTX SDKs licence | **no: not shipped, not downloaded** | the player supplies the files into `<game dir>/halcyon/dlss/`; we wrote our own calls from the public headers (struct sizes, names), no NVIDIA code or shader in the repo |
| Khronos PBR Neutral tone mapper (`tonemap.glsl`, `pbrNeutral`, from github.com/KhronosGroup/ToneMapping) | Apache-2.0 (repository; its spec text CC-BY-4.0) | yes, adapted | keep the attribution; state changes (we clamp negatives) |
