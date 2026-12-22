# M4 step 4.4: per-lobe signals (2026-12-21)

Contract: `contract.md`. Code: `shade.comp` (`#ifdef SIGNALS`), `rt/SignalTargets.java`, `rt/ShadePass.java` (second pipeline, bindings 17-22, views), `ShaderSource.load(name, defines...)`.

**Since 2026-12-22 (M5):** direct and bounced diffuse light are apart (they were "block" and "diffuse"), and a denoiser switches the signals on.

**With a denoiser (2026-12-22, M5 R5)** water and glass pixels are written by `splitWalk` instead: indirect = seen through, specular = reflected (`../M5/denoiser.md`).

## What it writes (only with a denoiser, `-PhalcyonSignals` or a `sig*` view; otherwise the shader is the plain build, nothing allocated)
**Since 2026-12-22 packed:** four images, 28 bytes a pixel (46 MB at 1707x960): LIGHT = indirect, specular; DIRECT = direct, two ray distances; EXTRA; COLOURS = modDiffuse, modSpecular
(`packlight.glsl`; sun visibility is no longer handed over). Before: six RGBA16F targets, 79 MB. What each holds:
| Target | rgb | a |
|---|---|---|
| indirect | bounced light reached by the diffuse lobe / D, D = `albedo (1-metal) (1 - fv)` | distance of the bounced ray (0 = none; 10000 sky) |
| specular | specular-lobe radiance / S, S = `fv * comp` | distance of the first specular ray (0 = none; 10000 sky) |
| direct | the first vertex's sun (diffuse part) and block light / D | sun visibility of the first vertex |
| extra | radiance that is not path shaded: sky, glow, hand, the end of a glass walk if it is the sky or a glowing surface | |
| modDiffuse | D x walk transmittance | |
| modSpecular | S x walk transmittance | |
**Rebuild:** `pixel = modDiffuse * (indirect + direct) + modSpecular * specular + extra`. D and S are clamped at 1e-4 (the same clamped value demodulates and modulates).
- **Which signal gets what:** at the first vertex the sun's diffuse part, leaf back light and block light go to direct, the sun's GGX highlight to specular. Everything
  reached *through* the first bounce (later sun, later block light, sky, emission on a specular hit) goes to the lobe that was sampled (one path per pixel: the other lobe's
  indirect part is 0 that frame, as in any one-sample renderer).
- **Glass and water pixels:** the signals are those of the surface the walk *ends* on (the opaque hit seen through or reflected by the glass), with the glass tint and absorption in
  `modDiffuse`/`modSpecular` only, so the signals stay untinted. A walk that ends in the sky or a glowing surface writes `extra` and zero signals. Albedo/normal guides in the G-buffer
  are still the front surface's: where the walk reflected, they do not describe the end vertex (M5 edge stopping must know: `ids` kind water/glass).
- Block light at later vertices is folded into the lobe totals, not into `direct`.

## Views (drawn by `shade.comp`; 12, 13 and 16+; the primary pass draws up to 11 and 14, 15)
`sigdiff` (|aces(shaded) - aces(rebuilt)| x 32; black = exact), `sigdiffuse`, `sigspec`, `sigblock` (tonemapped signals), `sigvis`.

## Numbers (light test, one run each, 1707x960 unless said)
- **Rebuild error:** sigdiff on forest, window (day), window (night): mean 6.8e-5 / 1.1e-4 / 1.4e-6, max 6.1e-4 of full scale in every scene (half float rounding): PSNR at least 64 dB
  (go was 60). Validation 0 on all.
- **Cost (forest, shaded, 1 bounce): shade pass 3.37 ms off, 4.13 ms on (+0.75 ms, +22%)**; the first pair of runs: 3.26 / 3.98. The stores are not the cost: the build with the stores
  removed (`-PhalcyonSigNoStore`, dev) is 3.95 ms. The rest is shader state (registers/occupancy of the ray-query shader or the extra lobe maths): not isolated. Freeing the first-vertex parts early
  changed nothing (4.13 vs 3.98 within noise). Frame average 4.63 -> 5.42 ms, 1% low 9.2 -> 11.2 ms (the 1% low is noisy).
- **Watchpoint for M5:** the denoiser will want the signals always on, so +0.75 ms is part of its cost in the 8.3 ms budget; profile the register count (Radeon GPU Analyzer) before M5 5.2.
  Options if needed: R11G11B10 for extra/mod targets (halves their bytes, bandwidth is not the problem), computing the lobe colours in the denoiser from the G-buffer for non-walk pixels,
  splitting the walk and the plain surface into two entry points.

## Not done / open
- The tonemapped `sig*` views were checked by eye for block light only (window night: the room behind the glass, untinted, with the block light's noise isolated).
- Moving or animated scenes were not tested; the signals do not depend on motion.
