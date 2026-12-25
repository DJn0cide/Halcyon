# 4.6 Exposure and tone mapping (done 2026-12-21)

The shaded and reference views are now linear HDR until the last pass. Plan entry: `README.md` (4.6).

## Frame
shade (linear RGBA16F) -> `ExposurePass` -> upscaler (optional) -> `tonemap.comp` (exposure x colour, curve, sRGB) -> swapchain blit.
- Upscaler off goes the same way (`UpscalePass.Native`, render size = display size). The reference view is never upscaled.
- Not through it: debug views, `-PhalcyonSignals`, the white furnace (stays raw), `-PhalcyonNoPost=true` (cost ablation, upscaler off only).

## Exposure (`exposure.comp`, `ExposurePass`)
- 128-bin log2 luminance histogram of every second pixel (-14..8), mean of the 40th..95th percentile.
- `EV = clamp((log2(0.18) - avg) * 0.75, -5, +4) + bias`: 0.75 keeps night darker than day; +4 is the most it brightens.
- **White stays white:** from 1.7 EV over middle grey on (`WHITE`: a view full of cloud or snow) only 15 % of the rest is taken away. Without it a closed deck from above was grey.
- Adapts exponentially: 4/s toward darker exposure, 2/s toward brighter. CPU readback: only `S.dark` and the bench numbers.
- **Used to the dark** (`S.dark`, 0 to 1, read by the sky pass a frame or two later): 1 when the plain mean luminance (`S.glare`) is under 2^-8.8 and no lamp is in view, 0 over 2^-7.2 or when
  0.15 % of the view is lamp-bright (over 2^-3; the exposure's own mean leaves the brightest 5 % out, so it cannot tell). Seven seconds to get used, a third of one to lose it. Bench: `darkAdapted`, `glareLog2`.
- Writes two 1x1 R32F images: the tone mapper's exposure, and FSR 4.1's (that times `0.012`).
- **Moonless nights:** +4 is the limit there, too. `S.dark` (0 where no sky light reaches the camera) makes the sky pass draw the stars brighter instead (`../M3/astronomy.md`).
- Gotcha: at night the sky fills the histogram's lowest bin, so exposure sits at the +4 limit.

## Curve (`tonemap.glsl`)
Khronos PBR Neutral (keeps texture colours up to about 0.76, then rolls off). `-PhalcyonTonemap=aces` for the old ACES fit.

## Dev switches
`-PhalcyonExposure=<multiplier>` (fixed), `-PhalcyonExposureBias=<EV>`, `-PhalcyonTonemap=aces`, `-PhalcyonFsrExposureScale=<k>`,
`-PhalcyonFsrExposure=auto|<value>`.

## Settings (Halcyon button, **Post** page)
"Exposure": Automatic or Manual. "Exposure compensation": -3..+3 EV in quarter steps (added to the automatic value; in Manual, the
exposure is 2^compensation). Settings are saved in `config/halcyon.json` (`ui/HalcyonSettings`): upscaler, quality and the two exposure values.
A `-PhalcyonUpscaler`/`Quality`/`Exposure` flag wins over the file and is not written into it; bench runs ignore the file.

## Results (RX 9070 XT, 2560x1440 window, one run each)
- Post passes (exposure + tone curve, upscaler off): 0.31 ms GPU. Frame average, forest, two back-to-back A/B pairs: without 9.19 / 9.77, with 9.66 / 9.89 ms
  (the spread between runs is as large as the difference). FSR 4.1 Quality: 5.91 ms avg, 10.8 low, post + upscale 1.05 ms.
- Exposure per scene: forest 0.81, noon 0.84, underwater 1.0, lamp room 7, cave room 15, night 16 (the limit).
- Readable without real clipping (at most 0.11 % of pixels at 254+): noon, night, enclosed cave room (`m46-cave2`), lamp rig, underwater.
- **FSR 4.1 exposure re-sweep** (forest, 16x-blur mean error against the converged reference): k=0.005 3.3, **0.012 3.5**, 0.03 4.1, 0.1 5.6. Shadow bands at 0.012 are
  11/38/86 against 11/40/88 in the reference. Kept 0.012.

## Not tested
Moving camera and eye adaptation in play, lava and snow, the furnace (code path excluded, not rerun), other hardware.
