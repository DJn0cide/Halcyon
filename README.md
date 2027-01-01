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

## Upscalers and frame generation: FSR and DLSS (optional)
Halcyon works without them.
- **An upscaler** renders fewer pixels and scales the picture up, which gives you more frames per second.
- **Frame generation** shows made-up pictures between the real ones, so movement looks smoother. The game itself does not get faster, and the mouse answers a little later.

Their files belong to AMD and NVIDIA, so they are not part of Halcyon: you get them from the makers, as shown here. Windows only.

| Your graphics card | What to install | Frame generation you can use |
|---|---|---|
| AMD Radeon RX 9000 | FSR | FSR 3.1, FSR 4 ML (Windows 11) |
| AMD Radeon RX 6000 and 7000 | FSR | FSR 3.1 |
| NVIDIA GeForce RTX 40 or newer | DLSS, or FSR, or both | DLSS, FSR 3.1 |
| NVIDIA GeForce RTX 20 and 30 | DLSS, or FSR, or both | FSR 3.1 |
| Other cards with ray tracing | FSR | FSR 3.1 |

**DLSS frame generation has not been tested on a card yet.** If you try it, please [tell us how it went](https://github.com/DJn0cide/Halcyon/issues) and add the file `logs/latest.log`.

### 1. Find your game folder
It is the folder that holds `mods` and `saves`.
- **Minecraft Launcher:** press `Win + R`, type `%appdata%\.minecraft` and press Enter.
- **Modrinth App, CurseForge, Prism Launcher and others:** open your profile or instance and choose *Open folder*.

The files go into these two folders inside it. Halcyon creates them when the game starts with it for the first time:
```
your game folder
├── mods
├── saves
└── halcyon
    ├── fsr      <- AMD's files
    └── dlss     <- NVIDIA's files
```

### 2a. FSR (AMD)
1. Open [AMD's FidelityFX SDK 2.4, folder `Kits/FidelityFX/signedbin`](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK/tree/v2.4.0/Kits/FidelityFX/signedbin).
2. Click `amd_fidelityfx_loader_vk.dll`, then the download button at the top right of the file (*Download raw file*).
3. Go back and do the same with `amd_fidelityfx_upscaler_vk.dll`.
4. For frame generation, do the same with `amd_fidelityfx_framegeneration_vk.dll`.
5. Put them all into `halcyon/fsr`.

Take the files ending in `_vk`. Those ending in `_dx12` do not work here.

### 2b. DLSS (NVIDIA)
1. Open [NVIDIA's Streamline 2.14.16](https://github.com/NVIDIA-RTX/Streamline/releases/tag/v2.14.16) and download `streamline-sdk-v2.14.16.zip` under *Assets* (about 260 MB). Not the `aarch64` or `arm64ec` one.
2. Open the zip and go to `bin`, then `x64`. Do not use the `development` folder in there.
3. Copy these files into `halcyon/dlss`:
   - for DLSS: `sl.interposer.dll`, `sl.common.dll`, `sl.dlss.dll`, `nvngx_dlss.dll`
   - for Ray Reconstruction as well: `sl.dlss_d.dll`, `nvngx_dlssd.dll`
   - for frame generation as well: `sl.dlss_g.dll`, `nvngx_dlssg.dll`, `sl.reflex.dll`, `sl.pcl.dll`, `NvLowLatencyVk.dll`
4. For frame generation, also turn on *Hardware-accelerated GPU scheduling* in Windows: Settings > System > Display > Graphics, then restart the PC.

### 3. Turn it on
Restart the game and open Options > Video Settings > Halcyon > Picture.
- **Upscaler:** choose FSR or DLSS. Ray Reconstruction is under *Denoiser* on the same page.
- **Frame generation:** choose FSR 3.1, FSR 4 ML or DLSS. It works with any upscaler, or none. DLSS has a *Multiplier* as well, on cards that can show more than one made-up picture.

Frame generation is at its best from 60 real frames per second up, on a fast screen, with VSync off. It rests in menus. F3 shows the real and the shown frames per second.

**It is not in the list?** Hold the mouse over the setting: the text says what is missing. Usually the files are one folder too deep, or Windows added something to the name, such as `(1)`.

## Build
`./gradlew build` with Java 21. The jar lands in `build/libs`. How it works: [docs](docs/README.md).

## Licence
[LGPL-3.0](LICENSE), as VulkanMod. You may use, read, change and share it. If you share a changed version, keep the credits, say that you changed it, and share its source under the same licence.
Credits for everything inside: [NOTICE](NOTICE).
