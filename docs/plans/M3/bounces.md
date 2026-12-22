# M3 step 3.4: bounces and PBR materials

## What exists (`shade.comp`, push constants `bounces`, `ablate`)
- The shading pass is a short **path tracer**. At every vertex: direct light (sun or moon, one shadow ray; plus one block light,
  see lights.md), then one ray to the next vertex. A ray that leaves the world adds the sky; one that hits a surface makes that
  surface the next vertex (closest opaque hit, slim alpha test, water and glass not in the mask: M4's). Vertices after the first
  surface: `-PhalcyonBounces` (default 1) in the shaded view, `-PhalcyonRefBounces` (default 6) in the reference view.
- **Lobe choice** per vertex: specular with probability `ps` = Fresnel share of the response (clamped 0.05..0.95, 1 for pure
  metal), else diffuse. Diffuse: cosine ray, weight = albedo x (1 - metal) / (1 - ps). Specular: GGX visible-normal sampling
  (Heitz 2018), weight = F x G1/G2 / ps, alpha = roughness squared (mirror clamp 0.002). A reflection that points into the
  surface ends the path.
- **Sun highlight**: the sun's shadow ray is shaded with diffuse + GGX (alpha clamped to 0.03 for the sun's finite disc).
- **Materials**: roughness, metal, emission, leaves flag come from the material table row (`Materials.classify`: leaves/foliage
  255, metals 64/140, polished stone and quartz 77, obsidian 30, ice 10/38, default 204). Defaults only; LabPBR textures fill the
  table later (not started: it needs the atlas' `_s`/`_n` layers).
- **Translucent leaves and plants** (flags 1 and 2; `Materials.isPlant`: bushes, vines, kelp, sugar cane, bamboo, glow lichen,
  dripleaf, hanging roots, spore blossom): a surface whose back faces the sun gets half of `LEAF_SHARE` (1/4 -> 1/8; 0 beyond 48 blocks or with "Light through leaves" off) x |n.l| x albedo x sun (0.6 until 2026-12-21, more than its own shadow let through; 0.35 x albedo^2,
  leaves only, until 2026-12-21). The ray starts behind the surface (`gPad`; before, beyond ~10 blocks it started in front and hit
  the leaf itself) and goes through water and glass. Only on surfaces seen directly (`gSeen`): at bounce hits it doubled the cost
  for ~1% of pixels.
- **Light through foliage** (`sunVisibility`; scene `canopy-light`; setting "Light through leaves", `halcyon.json` `leafLight`):
  the sun ray sees leaves and plants as they are, so holes give plain sun and outlines stay sharp. When a solid texel stops it, a
  **second ray** goes along a disc `leafScatter` (8) times as wide and passes such texels, keeping `LEAF_SHARE` (1/4; `TraceQuality`,
  `-PhalcyonLeafLight`) per layer with `LEAF_BLEED` (30%, `rtcommon.glsl`) of the leaf's hue; 3 layers pass. A second ray that finds a gap still gets one layer's dimming.
- **Shortcuts** (cost went from +1.52 to +0.27 ms of frame at FSR 4.1 Quality, forest; 1440p native +0.8 against +3.0 before):
  sun and block-light rays cull back faces (half the plant exits; leaf shadows are a bit more open and patterned), except on paths
  through water (`gNoCull`: the surface is met from behind); at bounce hits a leaf gives one flat layer with no
  second ray (`gFlatLeaf`; can leak sun if something solid stands behind that leaf). Beyond 48 blocks nothing gets through (`shade.comp` passes a share of 0: solid
  shadows; any transmission there washed out distant shadows). `alphaPassSlim` reports the geometry mask, so the
  water test no longer reads it twice.
- **Gotcha:** not sampling the leaf texture on the second ray saved 0.4 ms but counted holes toward the 3-layer cap: hard black
  patches under tall grass. Dropped. Live noise inside leaf shadows: unchecked.
- **Every traced ray but the sun's and camera's walk** now culls back faces too (bounce rays, forest: -0.24 ms at FSR Quality,
  -0.46 native), and cutout/translucent geometry carries `NO_DUPLICATE_ANY_HIT_INVOCATION` (-0.15 / -0.35 ms, mostly the camera
  rays). Pictures match in the reference view. Tried without effect: required subgroup size 32 or 64 on the shade pipelines.
- **Emission**: block light is next-event only, so a surface's glow is added to a path only when a *specular* ray reaches it
  (nothing counted it); a diffuse bounce that hits a lamp adds nothing (the light list did).
- Distances: bounce rays use the frame's ray length (`F.atlas.w`). Albedo at a bounce hit is read at a mip that grows with the
  distance travelled.

## Numbers (forest, time 6000, clear, shaded view, validation off)
| size | bounces | shade GPU | frame avg | 1% low |
|---|---|---|---|---|
| 2560x1440 | 0 (sun + lights only) | 0.73 | 2.8-3.0 | 5.6-6.2 |
| 2560x1440 | 1, diffuse only | 4.33-4.36 | 6.6-6.7 | 13.1-13.5 |
| 2560x1440 | 1, with GGX + leaves | 4.63-4.80 | 6.9-7.1 | 14.1-14.3 |
| 1707x960 (0.44x, FSR Quality's internal size) | 0 | 0.34 | 1.5 | 2.9-3.0 |
| 1707x960 | 1, diffuse only | 1.95 | 3.19 | 6.3-6.6 |
| 1707x960 | 1, with GGX + leaves | 2.10-2.24 | 3.3-3.5 | 6.6-7.1 |
Village 1707x960: shade 1.89, frame 2.95, 1% low 7.9. Open: 0.78, 1.32, 2.6.
Cost of one bounce at the FSR size: about 1.8 ms of shading; the envelope for it was 2.0 (+0.5 sun at the hit, +0.5 lights).
**Go**, at the upscaled size; at native it is over the working target (1% low 14 ms, under the 16.6 ms limit), which is not the
configuration the target is measured in. Remaining room at the FSR size: 8.3 - 7.1 = 1.2 ms for the upscaler, the denoiser (M5),
far terrain (M7), water (M4). That is tight: the cheaper paths below are ready.
Where the bounce cost goes (diffuse only, native forest, shade ms off the 4.33): no block light at the hit -0.18, no sun ray at the
hit -0.49, bounce rays stop at 48 blocks -0.57, leaves opaque beyond 10 blocks for the bounce ray -0.55, all four -1.48. The closest-hit
trace itself is the bulk (about 2.1 ms of the 3.6 a bounce adds). Flags: `-PhalcyonBounceAblate=<bits>` (1 no hit light, 2 no hit
sun, 4 ray stops at 48, 8 far leaves opaque), dev only, bounce vertex only.

## Bias of one bounce against six (reference view, forest, 1024 frames)
Six bounces vs six, two seeds: 37.9 dB. Six vs one bounce: 32.9 dB, mean absolute difference 2.0 / 255 (RMSE 5.8): the missing
energy of the second bounce and the sky seen from the bounce vertex is about 1% of the picture in an open, sunlit scene. It will
be larger under a canopy or in a cave; 3.5's test rooms measure it. Photographs `debug/lighting/shots/reference-forest_a_6000_clear_{6,1}bounce.png`.
Materials rig (iron, gold, copper, polished andesite, obsidian, packed ice, stone, leaves, quartz): `pbr-rig_row_2500_clear_after.png`.

## Gotchas
- A reflection sampled below the horizon of the shading normal must end the path, not be flipped: flipping brightens grazing views.
- `Surf.transl` is the leaves or foliage flag; moving foliage (M4) and subsurface scattering (after version 1) are separate fields.
- Specular light from block lights is not sampled (diffuse only): an iron block next to a torch shows the torch only if a
  reflection ray reaches the lamp. BACKLOG.
- `-PhalcyonRes=<w>x<h>` (build.gradle) sets the bench window: 1707x960 is the FSR Quality pixel count at 1440p.
- **Gotcha:** the sun ray used to stop on the first solid leaf texel it met (`TerminateOnFirstHit` ends on whatever is found first, not
  the nearest), so a leaf above a cave's stone roof counted as the hit: the second ray cost every cave surface under a forest 1.5 ms and
  its gap case let a blue-tinted 25% of the sun into the cave. Now the first ray only notes a leaf and stops at stone (opaque hit = 0).
  Cost: forest +0.2 ms shade; cave under forest +0.9 ms (was +1.5) with the setting on, pictures equal to off (`m46-cave2`).

## Stand-off at creases (dark cave seams, 2026-12-22)
A shading point stands `gPad` (0.01 + 0.002 t) off its surface along the normal **and `gPad` back toward the viewer** (`(n - dir) * gPad`,
for bounce vertices `(n - S)`, for walk end points `(n - d)`). Along the normal alone, a point at a crease (floor and wall) is within a
float's rounding of the wall's plane and can start inside the wall's block, where its rays meet no face (interior faces are culled) and
leave the world: dots of sky (bounce) or sun along the seams of a sealed dark cave, about 4 times as many at x = 96000 as at 3872.
- Test: scene `m4-cave-dark` (sealed room, random blocks, no light; pictures are black). Count bright pixels outside the crosshair: 70 per view before,
  0 after (sun-lit or bounce-escaped pixels marked white in a debug build of shade.comp: 110 per view before, 0 after).
- Not the cause (each tried): pad 4x, no back-face culling on the bounce ray, ray start distance. A larger tmin makes it worse.
- The back-lit leaf ray starts at `o - n * gPad * (2 + n.v)` so it still begins gPad behind the leaf.
- Look: leaf self-shadows move by up to a centimetre, so forest and village pictures differ by 30.8 dB PSNR from before (mean brightness within 0.3 of 255,
  no bias; two identical runs differ by 55 dB); the other pictures 39 to 46 dB.
- Gotcha: debug colours (8, 0, 0) come out near white (255, 249, 249) after the tone map: count them by `min(channel) > 235`, not by hue.
