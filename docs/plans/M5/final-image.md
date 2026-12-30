# The final image: ray traced picture under the game's interface (2026-12-24)

What the player sees is the ray traced picture with hotbar, chat, menus and F3 on top. It is no longer a debug view: **Debug view** starts at "shaded" and stays as a developer
option ("off" = the game's raster picture). Bench scenes still start from "off" and name their view.

## Order of a frame
1. `LevelRenderer.renderLevel` starts: `FinalImage.worldBegins`. `covers` = the last frame's rays filled the screen, so the raster picture would be thrown away.
2. While it covers, `BufferUploader.drawWithShader` asks `Overlay.fate` about every mesh of the world and the hand:

| Fate | What | Done with it |
|---|---|---|
| RAYS | mobs, block entities, items, the hand | copied for the rays (`EntityCapture`), not drawn |
| KEEP | particles, rain, snow, block outline, cracks, name tags, sign text, leads, lightning, world border, fire before the eyes, a beacon's outer beam, a charged creeper's swirl | mesh and drawing state kept |
| DROP | sky, clouds, blob shadows, water mask, enchantment glint | nothing |
| DRAW | glow outlines (own target) | drawn as always |

3. `GameRenderer.render`, right after `renderLevel`: `FinalImage.afterWorld` ends the render pass, traces and puts the picture on the screen, writes its depth into the game's depth buffer
   (`final_depth.comp` into a buffer, then a copy; only when something was kept), and `Overlay.draw` draws what was kept, hidden behind what is in front of it.
   Twice: outlines and writing against the depth of what is behind water, then particles against the water's surface; those beyond it the rays see (`../V2/water.md`, "Particles").
4. The game draws its interface into the same target. The profiler's page still comes last.
Without a world the old place at the end of the main pass runs (`MainPassM`, `ranThisFrame`).

## Held items
- Captured with the hand's own projection turned into the world's (`EntityCapture.HAND_SCALE` 0.2): same place and size on the screen, but close to the eye, so it does not reach into walls.
- **They light the world** (`rt/HeldLights.java`, `heldLight` in `shade.comp`, 2026-12-24): glowing blocks, lava buckets and glow berries in the hands of players, mobs and armour stands within
  64 blocks, the nearest 8. As bright and as coloured as the block put down, with shadows; one ray at the surface seen, one where a bounce lands. Not in the light tree and not in the radiance
  cache, which would keep a trail. In a wall the light moves back to its face (or it would shine into the next room). Nothing without one; with a torch
  dark room 3.07 -> 3.33 ms, berry cave 6.71 -> 7.22, forest by day no change. Scenes `held-*` (`held-walk` moves), `moonless`.
- Lit, denoised and reflected like a mob (kind 5 = entity in the denoiser), with the pack's maps and glow (`pbr.md`).

## Limits
- What is drawn over the picture, particles apart, is not in reflections, casts no shadow and is lit by the game's own light values.
- Enchantment glint is missing: it needs the raster's exact depth.
- Depth is at the render resolution, so the edge of a particle behind a leaf can be a pixel off.
