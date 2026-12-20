# M5 step 5.7: PBR resource packs (draft 2026-12-20)

Roadmap: `../../ROADMAP.md` (M5). Scope: `../../VERSION-1.md` (PBR line widened by the user on 2026-12-20: packs are in version 1). Builds on:
`../M3/bounces.md` (material table, GGX), `../M4/README.md` (4.2 contract). The user has a vanilla PBR pack for tests.

## Why last in M5
The G-buffer already carries roughness, metal, emission and normal per pixel (from the table today), so the denoiser (5.2-5.5) works on the same
inputs whether they come from the table or from a pack. 5.7 only changes where the numbers come from; the denoiser's error test is repeated with the pack on.

## What exists
Material row per block state (`Materials.classify`: roughness, metal, emission, medium, flags), row id in the vertex material word, one atlas (`F.atlas`),
slim and full alpha tests, `coneLod`. No per-texel material data, no tangent frame, shading normal = geometry normal.

## Design
- **Format:** LabPBR 1.3 assumed (`_s`: red = perceptual smoothness, roughness = (1 - smoothness)^2; green = F0, 230-254 = metal; blue = porosity/subsurface,
  ignored (subsurface is after version 1); alpha = emission, 255 = none. `_n`: red/green = normal xy, z rebuilt; blue = AO, alpha = height, both ignored at
  first). First task: read the user's pack and confirm its format; other formats only if the pack needs one.
- **Atlas layers:** when the resource pack has `<name>_s.png` / `<name>_n.png` for a block texture, stitch them into two extra atlases with the *same sprite
  layout* as the colour atlas (same uv), filled with neutral defaults elsewhere, with mipmaps. One UV then addresses all three. A marker (decided in a spike:
  alpha value, or a per-sprite bit in a small table) tells "this sprite has pack data": without it the table row is used, so packs and defaults mix.
- **Shading:** per hit, roughness / metal / emission from the `_s` texel when present (table row otherwise, `Materials` stays the fallback and owner of the
  medium and flags); normal map applies to the **shading normal only** (BRDF and cosine), never to ray offsets or visibility (geometric normal), with the
  terminator problem handled by flipping a shading-normal reflection that points under the geometric surface. Tangent frame from the triangle's uv
  derivatives (already in `fetchTri`).
- **Where fetched:** primary pass (G-buffer, both layers); bounce hits fetch the `_s` layer only (no normal map at bounce vertices: cost). Reference mode
  uses both everywhere.
- **Mips:** roughness mips average smoothness; normal mips shorten the vector, and the shortening raises roughness (Toksvig) so distant normal maps do not shimmer.
- **Denoiser:** edge stopping uses the geometric normal; the shading normal only enters the lobe. Re-run the 5.2-5.5 error test with the pack on.
- **Emission from `_s`** replaces the block-level emission only for the *seen* glow; light sources for the light tree (5.1) keep block-level emission
  (a texel glow does not make a light).
- **Cost guard:** two extra texture fetches in the primary pass, one in bounce hits. Go/no-go below.

## Steps
1. Read the pack, confirm format, list which blocks have data. 2. Atlas layers and marker spike (success: 3 layers share uv for every sprite, vanilla
and modded). 3. Shading normal and per-texel material in the path tracer, furnace unchanged with pack off. 4. Pack on/off at runtime (resource reload).
5. Numbers, docs, captures.

## Go/no-go
Pack off = bit-identical to today (furnace and a capture compare equal); pack on: primary pass at most +0.3 ms and shade pass at most +0.3 ms at 1707x960
in the forest scene; reference image of a pack test room (smooth, rough, metal, emissive, normal-mapped bricks) looks right by hand check;
validation 0; denoiser error within the M5 target with the pack on; extra VRAM reported (two atlases).

## Toggle questions at 5.7
Halcyon graphics option "PBR resource packs" (on/off, default on when a pack provides data) and "normal map strength"; or debug flags only. Ask when it lands.

## Not in this step
Parallax/height, ambient occlusion maps, porosity (wet surfaces), subsurface from the pack, emission colour from textures for lights, other formats.
