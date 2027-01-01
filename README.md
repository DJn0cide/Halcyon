# Halcyon

![Water under a low sun, with clouds and hills, drawn by Halcyon](docs/images/water.webp)

A hardware ray traced renderer for Minecraft 1.21.1 (Fabric): path traced light, volumetric clouds and fog, real water, and land out to the horizon.

**Halcyon is a modified version of [VulkanMod](https://github.com/xCollateral/VulkanMod)** by xCollateral and contributors, who did the hard work of bringing Vulkan to Minecraft.
They did not make Halcyon: please report its problems here, not to them.

## Needs
- Minecraft 1.21.1, Fabric Loader 0.16 or newer, Java 21, Windows 64-bit (Linux and macOS are untested)
- A graphics card with hardware ray tracing: NVIDIA RTX 20 series, AMD RX 6000 series, or newer, with a current driver
- For far land: Farfield and Fabric API

Tested on a Radeon RX 9070 XT and a GeForce RTX 4060.

## Install
Put the jar into `mods`. It takes VulkanMod's place, so remove VulkanMod, Sodium, Iris, shader packs and other mods that change how the game draws.
Settings: Options > Video Settings > Halcyon. Advised Java arguments: `-Xmx10G -XX:+UseZGC -XX:+ZGenerational`.

## Upscalers (optional)
Their files belong to AMD and NVIDIA and are not part of Halcyon. Get them from the makers and put them into the game folder:
- **FSR**, AMD FidelityFX SDK 2.4: `amd_fidelityfx_loader_vk.dll`, `amd_fidelityfx_upscaler_vk.dll` into `halcyon/fsr`
- **DLSS**, NVIDIA Streamline SDK 2.14.16 or newer, folder `bin/x64`: `sl.interposer.dll`, `sl.common.dll`, `sl.dlss.dll`, `nvngx_dlss.dll`,
  and for Ray Reconstruction `sl.dlss_d.dll`, `nvngx_dlssd.dll`, into `halcyon/dlss`

## Build
`./gradlew build` with Java 21. The jar lands in `build/libs`. How it works: [docs](docs/README.md).

## Licence
[LGPL-3.0](LICENSE), as VulkanMod. You may use, read, change and share it. If you share a changed version, keep the credits, say that you changed it, and share its source under the same licence.
Credits for everything inside: [NOTICE](NOTICE).
