# M5 5.12: mobs out of view (built 2026-12-23, branch `offscreen-mobs`)

The game draws only what the camera sees, and entities reached the ray tracing scene through those draws. A mob behind you had no shadow, no reflection
and blocked no bounced light. Culling works per 16-block section, so a mob close behind you was often there already.

## How
- `rt/OffViewMobs.java`: after the game has issued its own entities and block entities (`EntityLevelM`, second `checkPoseStack` of `renderLevel`), every
  entity it did not draw is rendered into buffers of our own: one per render type, so all mobs with one texture make one mesh. Text, lines and glint go nowhere.
- `BufferUploaderAccelM` takes these meshes at the head of `drawWithShader` and cancels the draw: nothing extra reaches the screen.
- Left out: the camera's own entity (your body in first person) and what the game would not draw from this distance either (`Entity.shouldRender`).
- No motion vectors for them (`EntityCapture.follow` skipped): those are for what the camera sees.
- **Refit only with the same entities in the same order** (`EntityCapture.members`): same-sized mobs swapping places would tangle the refitted structure.

## Setting
Halcyon settings, Performance, **Mobs out of view**: Off / Half distance / Full (default). `halcyon.json` key `offViewMobs` (OFF, HALF, FULL), dev
`-Dhalcyon.rt.offViewMobs`, bench scene key `@mobs=off|half|full`.
- **Full:** every mob the game would draw if you turned round, so nothing changes when you turn.
- **Half:** of those, the ones within half the **simulation distance** (or half the render distance when that is shorter). Not half the render distance as
  such: the game stops drawing a cow at about 100 blocks (render distance 12) to 135 (16), so half of 16 chunks (128 blocks) would save next to nothing.

## Cost (1440p, FSR 4.1 Quality; `debug/offscreen-mobs/profile.md`)
About 5 us of processor time per mob, 9 with full armour. 135 mobs behind the camera: +0.1 to 0.2 ms a frame, because the graphics card is the slower one.
Nothing without such mobs. 600 armoured stands: +4.4 ms, the case the setting is for.

## Gotchas
- `m5-offview` (shadows) and `m5-offview-crowd` (cost) keep their mobs two sections behind the camera, as nearer ones are often drawn anyway (depends on the
  pitch); `m5-offview-mirror` (glass) looks straight ahead, where one section is enough. Compare with `@mobs=off`.
- More than 65,536 vertices need 32-bit indices: `EntityCapture.bigIndex`, full size from the start. Growing the shared quad index buffer freed it while the
  sky's meshes (`VBO`) still used it: a crash. `VBO` now asks for the current buffer at every draw.
- One `/fill` takes at most 32,768 blocks; a larger one fails without stopping the scene, its cleanup included.

## Not done
Chests, signs and other block entities out of view; your own body in first person; a mob seen in a mirror still has no motion of its own there.
