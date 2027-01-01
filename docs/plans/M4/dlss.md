# DLSS 4.5 and Ray Reconstruction (2026-12-24)

Upscaler interface: `upscaler.md`; denoiser interface: `../M5/denoiser.md`. First run on an RTX 4060 on 2026-12-31, played by the user ("flawlessly"); no picture or cost was measured by us. What was checked is at the end.

## What the player needs
NVIDIA's files are not shipped, not downloaded and not in the repo. From the Streamline SDK 2.14 or later (github.com/NVIDIA-RTX/Streamline/releases, folder `bin/x64`) into
`<game dir>/halcyon/dlss/` (dev: `run/halcyon/dlss`, or `-PhalcyonDlssDir=<folder>`):
- DLSS: `sl.interposer.dll`, `sl.common.dll`, `sl.dlss.dll`, `nvngx_dlss.dll`
- Ray Reconstruction as well: `sl.dlss_d.dll`, `nvngx_dlssd.dll`

`SlRuntime.makeFolders` (from `Initializer`, Windows only) makes this folder and `halcyon/fsr` at every start if they are missing; they stay empty until the player fills them.

## Settings
- Who never chose an upscaler gets FSR 4.1, else FSR 3.1, when AMD's files are there and it runs (`HalcyonSettings.chooseUpscaler`), otherwise none. DLSS is never picked by itself.
- Upscaler: **DLSS 4.5**. Quality: Native (DLAA), Quality 1.5x, Balanced 1/0.58, Performance 2x, Ultra Performance 3x. The model per mode is NVIDIA's default (preset 0).
- Denoiser: **DLSS Ray Reconstruction**, replaces Halcyon's denoiser and the upscaler's own pass in one go. Only with the DLSS upscaler; with another one Halcyon's denoiser runs, the choice is kept.
- Greyed out with the reason in the tooltip (files missing, card or driver refused) and falls back to Bilinear on an error. No list of card names and no check of the maker: Streamline's answer counts.

## How
- `SlRuntime`: loads `sl.interposer.dll` through its C exports (LWJGL `JNI.call…`, structs laid out by hand, sizes in the file), manual hooking. `slInit` before the Vulkan instance; its instance and
  device extensions and features are added when the card has them; `slSetVulkanInfo` after the device. Swapchain, acquire and present go through its proxies. Nothing is loaded and nothing changes without the files.
- `DlssUpscaler`: feature 0 (DLSS) or 1001 (Ray Reconstruction); tags colour, depth, motion (already uv units: scale 1), output and exposure = auto. Jitter sign: `-PhalcyonDlssJitterSign=1` flips it, the first thing to try if the
  picture shakes on a real card. `-PhalcyonDlssVerbose` prints Streamline's log.
- `RayReconstruction` + `dlss_guides.comp`: the noisy picture put together from the signals, colours of the two lobes, shading normal + roughness (Halcyon's roughness squared is alpha, NVIDIA's convention), distance of the reflected ray.
- Not in: frame generation (needs Reflex and a hooked present; cannot be tested here).

## Checked / not checked
| | |
|---|---|
| Without the files: pictures, validation (0 from our code) | checked, 2026-12-24 |
| Guide shader compiles; struct sizes against the SDK's headers | checked |
| Loading the DLLs (Streamline 2.14.16, RTX 4060, driver 621.47) | checked, 2026-12-31 |
| The refusal on an AMD card | not yet |
| DLSS (Ultra Performance) with Ray Reconstruction, 1440p, RTX 4060, 15 minutes of play | the user's eyes, 2026-12-31; jitter sign as built |
| Frame times and pictures against Halcyon's denoiser | not measured |

A tool that runs DLSS on AMD cards ("DLSS-NR on AMD" 0.9) is DirectX 12 only today; its Vulkan version may work here one day, as we ask Streamline instead of the card's name.
