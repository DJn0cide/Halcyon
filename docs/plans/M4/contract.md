# M4 step 4.2: material and G-buffer contract (2026-12-20)

What every per-pixel target holds, in which format, who writes it, who reads it. Written before 4.3 (jitter, motion), 4.4 (signals), 4.5 (upscaler) and M5 (denoiser)
wire to it; change this file in the same commit as any target. Code: `rt/GBuffer.java` (the one list of images), `primary.comp`, `shade.comp`. Pass details: `../M2/gbuffer.md`.

## Rules
- **Position and depth are the surface plane** of the hit (never a parallax- or refraction-displaced point): raster depth match, FSR depth, motion vectors and
  denoiser edge stopping all use it. Displaced data (M5b) lives only in shading normal and material.
- **Samples are jittered (4.3):** primary rays go through the pixel at `F.jitter` (Halton, pixels); every target describes that sample. Motion vectors are
  the camera/object motion with the jitter removed; the upscaler gets the jitter offset separately.
- Normals octahedral (RG16_SNORM); distances in blocks; uv-unit motion; albedo is demodulated (texture x vertex colour, no lighting).
- Size = the main framebuffer today; with FSR the targets are the internal size (1707x960 at Quality 1440p), the upscaler owns the output size.
- A target nobody reads is removed. A reserved target has a name here and no allocation.

## Targets written by the primary pass (now)
| Target | Format | Holds | Readers |
|---|---|---|---|
| hitT | R32F | distance of the first surface, -1 sky | shade, debug, motion, (4.3, M5) |
| behindT | R32F | distance of the first opaque hit behind water/glass, -1 none | debug `solid`, (4.4) |
| albedo | RGBA8 | demodulated colour of the first surface | shade (hand), denoiser guide (M5) |
| normal | RG16_SNORM | geometric normal, octahedral | shade, denoiser guide |
| material | RGBA8 | roughness, metal, emission/15 | denoiser guide, debug |
| ids | R32UI | kind (8 bits) \| material row (16 bits, <<8) \| flags (8 bits, <<24) | shade (kind, row), debug |
| motion | RG16F | previous-frame position of this point, uv units (camera, entities, hand, through-surface rule: `motion.md`; moving foliage 4.7) | upscaler (4.5), temporal (M5) |
| debug | RGBA8 | the selected view | screen blit only |
Kinds: sky 0, terrain 1, water 2, glass 3, entity 4, hand 5, far 6 (7 reserved). Plain (cutout) glass is kind glass.
**Flags (ids bits 24-31):** bit0 foliage, bit1 leaves (both alpha-tested, denoiser trusts them less), bit2 emissive, bits3-4 medium (0 none, 1 water, 2 glass,
3 ice), bits5-7 reserved (5b: has pack data, parallax displaced, rough transmission).

## Written by the shade pass (4.4 done 2026-12-21: `signals.md` has the final layout, six RGBA16F targets with modulation colours; the table below was the proposal)
| Signal | Format | Holds |
|---|---|---|
| diffuseRad | RGBA16F | direct + indirect diffuse radiance divided by albedo (demodulated) |
| specularRad | RGBA16F | specular radiance divided by the split-sum response; alpha = hit distance of the specular ray (for reprojection) |
| sunVis | R8 | sun visibility of the primary vertex (soft where the sun lobe is) |
| blockRad | RGBA16F | block light radiance, separate so many-light noise is treated alone (M5 5.1/5.6) |
| composed | RGBA16F | the recombined frame; recombining the four must equal it (PSNR over 60 dB, 4.4 go) |
Estimated memory at 1707x960 (1.64 M pixels): primary targets 56 MB (today: 126.6 MB at 2560x1440), signals 41 MB, denoiser history about 82 MB (M5): not measured.

## Reserved (named, not allocated)
- `shadingNormal` RG16_SNORM: normal after the normal map (M5b); equal to `normal` until then.
- `reservoir[2]` 16 bytes each: light member, weight, sample count (M5 5.6, conditional; 52 MB at 1707x960 with history).
- `packData` flag in ids bit5 (M5b): the marker of a sprite with pack data.

## Transparent pixels (decision, from 4.1 numbers)
One layer: the G-buffer describes the **front surface** (water or glass) and behindT; the radiance of the pixel comes from the walk in the shade pass (it traces
its own, `docs/plans/M4/water.md`). Cost of a second stored layer was not justified by 4.1 (worst scene 2.7 ms already). Consequences, to settle in 4.4 and 4.3:
- Denoiser guides for a transparent pixel are the front surface's; 4.4 writes the signals of the **seen-through opaque vertex** (the walk's end) into the signal
  targets so the denoiser filters what light did, not the glass.
- Motion "through" a surface (4.3): reproject the walk's final opaque hit as if the surface were absent (an approximation, wrong under strong refraction; measured
  in the 4.3 reprojection scene and recorded).

## Debug views (every channel can be looked at)
`albedo`, `normal`, `depth` (hitT), `material` (roughness r, metal g, emission b), `kind`, `motion`, `solid` (behindT), `instance`, `flags` (r foliage/leaves, g emissive,
b medium: new in 4.2), `rasterz`, `depthdiff`, `sunvis`, `shaded`, `reference`. `jitter` (4.3a, `motion.md`), 4.4 adds one view per signal.
