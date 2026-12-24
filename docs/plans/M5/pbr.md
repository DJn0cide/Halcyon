# M5b: materials from resource packs (draft 2026-12-20)

Roadmap: `../../ROADMAP.md` (M5b, between the denoiser and Farfield). Scope: `../../VERSION-1.md` (PBR line widened by the user on 2026-12-20). Builds on:
`../M3/bounces.md` (material table, GGX), `../M4/README.md` (4.2 contract), `water.md` of M4 (the walk). The user has a vanilla PBR pack for tests.
Goal (user): take full advantage of PBR packs: per-texel material, normal maps, **parallax with self-shadowing**, **rough refraction** through glass, ice and water.

## Why after the denoiser, and why its own milestone
The G-buffer already carries roughness, metal, emission and normal per pixel, so the denoiser (M5) works on the same inputs whether they come from the table or a
pack; M5b changes where the numbers come from and re-runs the denoiser error test with a pack on. Four sub-steps with their own cost, too much for one M5 step.

## What exists
Material row per block state (roughness, metal, emission, medium, flags) in the vertex material word, one atlas (`F.atlas`), slim and full alpha tests, `coneLod`,
the water/glass walk (`transparentWalk`), shading normal = geometry normal, refraction through a perfectly smooth surface.

## 5b.1 Per-texel material and normal maps
- **Format:** LabPBR 1.3 assumed, to confirm against the user's pack first (`_s`: red smoothness, roughness = (1 - s)^2; green F0, 230-254 metal; blue porosity or
  subsurface; alpha emission, 255 none. `_n`: red/green normal xy, blue AO, alpha height).
- **Atlas layers:** `<name>_s` and `<name>_n` stitched into two extra atlases with the colour atlas' layout (one uv reads all three), neutral defaults elsewhere, mipmaps,
  a marker (decided in a spike) for "this sprite has pack data": packs and table defaults mix.
- **Shading:** roughness, metal, emission per texel; the normal map gives the **shading normal** (BRDF, cosine). Ray *starts* still offset along the geometric normal
  (robustness); visibility from height comes from 5b.2, not from the normal map. A shading-normal reflection that points under the geometric surface is mirrored back.
  Tangent frame from the triangle's uv derivatives (`fetchTri`).
- **Mips:** smoothness averages; normal mips shorten the vector and the shortening raises roughness (Toksvig), so distant normal maps do not shimmer.
- **Quality tiers (the cost lever):** which hits fetch what. Primary and mirror-like chains: all layers. Diffuse bounce vertices: `_s` always, normal map at High and up.
- **AO channel:** used only on indirect diffuse (bounce light into crevices), never on direct light (the tracer already computes occlusion); decided with numbers.
- **Go/no-go:** pack off is bit-identical to today; pack on at most +0.3 ms primary and +0.3 ms shade (forest, 1707x960); furnace unchanged; validation 0.

### Built (branch `pbr-packs`)
- **Format:** LabPBR 1.3 confirmed on the user's packs; green of `_n` points down the texture (+v). Files: `PbrAtlas` (two RGBA8 images laid out like the block atlas,
  own mips, Toksvig into roughness), `AtlasM` (filled when the block atlas is), `DirectoryListerM` (keeps the packs' `_s`/`_n` out of the game's atlases: they doubled the
  block atlas), `BenchPacksM` (bench runs have no packs unless `-PhalcyonPacks="a.zip;b.zip"`).
- **First hit:** roughness, metal, glow, F0 and normal per texel, written to the G-buffer (`primary.comp`; `gShadeNormal` is the ninth image). Light and lobes use that
  normal; ray starts, the cache and the denoiser's guide keep the surface's own. Plants and water keep their own normals.
- **Later hits:** roughness, metal, glow and F0, no normal map. Reflections off glass and ice take their roughness from the pack; under 0.1 they stay a mirror.
- **Found on the way:** the denoiser's limit on rare bright sheen measured metals against light they do not have (smooth metal went black): metals are exempt. What a mirror
  shows got direct light only when the cache was on, so everything in the shade was black in it: REST_PASS now adds one ray and the cache's answer. A bump may face the part
  of the sun that is below its own surface: no sun there (`gFace`), in the reference too.
- **Lamps** (`LampColour`, branch `pbr-glow`): the light a block casts has the colour of the glowing texels of its textures (first frame, all quads of its model, tint
  included) times how strongly they glow (sum of e^2 / sum of e), times the square of its light level. The size of the glowing part does not count, or a torch would light
  nothing. What is seen on the block: colour x emission x level^2. No emission map: the list of names (`Materials.emissionColour`), as without a pack. Blocks of light level 0
  whose texture glows (redstone ore) are seen glowing but light nothing around them.
- **Glass and ice bend light at their relief** (`gClearN` in `shade.comp`, both walks; Fresnel, reflection and refraction). Packs draw the relief of ice for its sheen, about a
  degree deep; it counts `CLEAR_RELIEF` = 4 times for refraction. The denoiser mixes a frosted view only between pixels whose bent normals agree (`onIce`).
- **Settings** (World page): "PBR resource packs" (off gives the two images back, switches while playing: `PbrAtlas.switched`), "Relief strength" 0 to 200 %. In test scenes:
  `@pbr=false`, `@relief=2`.
- **Cost:** +0.04 ms in the forest, +0.06 ms in the berry cave, about 140 MB; without packs as before. `debug/pbr-packs/profile.md`.
- **Not in it:** the AO channel, porosity (mobs and held items: below).

### Mobs, block entities and held items (branch `final-image`, 2026-12-24)
- `EntityMaps`: the `_s` and `_n` of whatever texture a mesh is drawn with, a single picture or an atlas (chests, beds, signs); read in the background, the plain material until then. Block-atlas items use the blocks' maps.
- The vertex's info word carries both maps' numbers in `entityTex` (256 per frame) and a glow level of 0 to 15, which is also the number of a material row (rows 1-15: plain material with that much light).
- Glow comes from the pack's emission channel, from textures the game draws fully bright (eyes, a warden's heart), from mobs that light themselves (`EntityGlowM`) and from items of glowing blocks (`ItemGlowM`).
- A mob that lights itself glows at half its level (a quarter of the light): a whole body as bright as a lamp was plain white.
- They light what is around them through bounced rays that happen to hit them, not as lamps the light tree knows: right close by, weak and slower to settle further away.
- **Not in it:** parallax; animated `_s`/`_n` play their first frame.

## 5b.2 Parallax with self-shadowing (user request)
What other games do (not documented officially; community analysis): Crimson Desert's surface detail is identified by community developers as *silhouette
parallax occlusion mapping* (SPOM), with tessellated displacement on some objects and visible stepping artefacts in places (sources in `docs/DECISIONS.md` entry).
Real displaced geometry (displacement micromaps) is vendor specific; we use shader-space tracing on flat block faces, which runs on every ray query GPU.
- **Height march at the hit:** the flat quad is the top of a height field (LabPBR height = depth below the surface, depth scale a setting, default 0.25 block).
  At a hit, march the ray through the field in tangent space (linear search, 8-32 steps by view angle and mip, then 4 binary steps). Output: displaced uv, displaced
  point, shading normal from `_n` at the displaced uv, material from `_s` there. Surface-plane position stays what the G-buffer, depth match and motion vectors use.
- **Self-shadowing (light interaction):** from the displaced point, march toward the light inside the field (soft term from the clearance, as in soft POM shadows)
  for the sun/moon and for the one sampled block light; this multiplies the direct light. The real shadow ray then starts at the point where that march leaves the
  surface plane, so it never hits its own flat quad. Contact shadows in bricks, cobble, bark follow the sun and every lamp.
- **Silhouettes (SPOM):** a ray that leaves the field through the face's edge without hitting it is carved away (rejected like an alpha-tested hole) at *exposed*
  edges only; wrapping inside a wall of equal blocks. Needs an "exposed edge" bit per face from the chunk mesher: **spike with a success number**
  (clean corners on a cobble wall in the test room); if it misses, plain POM (no silhouettes) ships and the miss is recorded.
- **Rays that see it:** primary rays and mirror chains always (within the distance fade); diffuse bounce vertices only at Ultra; shadow rays from lit surfaces use
  the *receiver's* field only. Distance fade: skip when the effect is under about one pixel (ray cone).
- **Interaction rules:** cutouts (leaves, plants) and water/glass surfaces skip the march; the G-buffer depth stays the surface plane (raster match, FSR depth).
- **Go/no-go:** test room (bricks, cobble, bark, planks): hand check of depth, contact shadows moving with the sun, no light leaks at corners; cost: the march adds
  at most +0.7 ms in the forest and +1.2 ms in the worst room at High (budgeted by distance fade and step count; if over, steps drop first); validation 0.

### Built (branch `parallax`)
- **March:** every texel is a column with a flat top; the ray goes from texel to texel (`relief.glsl`, `reliefEnter` in `primary.comp`), so nothing is stepped over and edges are as
  sharp as the texture. 32 steps at most. Heights are lifted until the highest texel is at the face (`PbrAtlas.level`). Depth: "Relief strength" x 0.25 block, fading
  out before a texel is as small as a pixel (from about 21 blocks, gone at 38, 1440p FSR Quality). Steps lower than a pixel count as flat, or they draw dotted lines.
- **Which textures:** solid, not animated, square, 16 to 64 texels, texture at its own scale on the face. Others keep their normal map: plants, water, glass, ice, animated blocks, 128+.
- **Light:** sun, lamp and first bounce rays of the surface seen are followed through the same columns (`reliefBlocks`); place and axes travel in the G-buffer's `RELIEF` image.
- **Silhouettes** (`@parallax=2`): where the ray leaves the texture's rectangle, one ray of 0.07 block (`openEdge`) asks whether the wall goes on; if not, the pixel is traced on from there (at
  most twice). No bit from the mesher needed. They cost 0.02 ms on top.
- **Denoiser:** it knows only the face's normal, so columns' shaded sides took sunlit history and gaps went grey in motion. Pixels whose own relief keeps the sun off are a class of
  their own for direct light (`HOLLOW`, `denoise_common.glsl`; set by the sun's pass, sign of the bounce distance). Decided by the sun's middle; where the sun only grazes the face, not marked.
- **Off costs nothing:** all of it is in shader variants (`RELIEF`), the image is 1 x 1 then. Registers with it: first hit 125 (82 without), opaque shading 96 (96).
- **Setting:** World page, "Parallax": Off, On, On with silhouettes (default, the user's choice). "Relief strength" sets the depth; at 0 parallax is off too (`TraceQuality.deepFaces`).
- **Cost, on:** forest +0.24 ms (+0.43 at native 1440p), berry cave +0.19 ms, cobble tunnel (all relief) +0.14 ms. `debug/parallax/profile.md`.
- **Not in it:** what is seen through glass or water, in mirrors and in bounces stays flat; finer textures (a coarser level of their heights would do); lamp shadows inside the relief
  are softer in motion than in the reference.

## 5b.3 Rough refraction and rough glass (user request)
- A transparent surface's roughness (table row now; per texel from the pack's `_s` on the glass or ice texture) shapes **reflection and refraction**: in the walk,
  sample a microfacet normal h with the GGX visible-normal sampler (we have `sampleVndf`), take Fresnel at h, reflect or refract about h (Walter 2007), reject
  directions that end on the wrong side (reflect instead), weight by G2/G1. Roughness under 0.02: today's perfect path, no extra cost. Frosted glass and ice, a rough
  pond bottom seen through a wavy surface (later with `waterSurface`) come from the same code.
- Noise: one sample per pixel is noisy by design; the denoiser (M5, specular path) and reference mode carry it. Absorption and tint unchanged.
- **Go/no-go:** a roughness sweep (0, 0.05, 0.1, 0.2, 0.4) of a glass pane over a striped wall, in the reference view: blur grows monotonically, energy furnace stays 1.

## 5b.4 Pack runtime, settings, closeout
Resource reload with a pack on or off; Halcyon options (ask at the step): "PBR resource packs", "Parallax" (off, plain, shadows), "Parallax depth", "Normal map strength"; each
with its tooltip and measured level. Closeout: three-run spreads, denoiser error test with the pack on, captures of the pack test room.

## Not in M5b
Subsurface scattering from the pack (blue channel; the material table keeps its fields for after version 1; a cheap thin-translucency like leaves is a candidate if wanted),
porosity (wet surfaces), emission colour for light sources, true displaced geometry (micromaps), other pack formats.
