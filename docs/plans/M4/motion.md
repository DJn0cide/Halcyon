# M4 step 4.3: jitter and motion vectors (2026-12-21)

Contract: `contract.md` (jitter and motion rules). Code: `rt/PrimaryPass.java` (`jitterOf`, UBO word 272), `primary.comp`, `shade.comp` (same ray setup), test `JitterMotionTest`.

## Done (4.3a)
- **Jitter:** `-PhalcyonJitter[=<phases>]` (debug flag; off = today's image). Frame n uses Halton(2,3) index (n mod phases)+1, minus 0.5, in pixels; 18 phases by default
  (FSR's rule 8 x (display/render)^2 at Quality). `F.jitter.xy` moves the primary sample inside its pixel in **both** `primary.comp` and `shade.comp` (the shaded sample
  must be the G-buffer's); `zw` carries the previous frame's offset for the upscaler (4.5). Matrices stay the game's, unjittered.
- **Motion is jitter free by construction:** the ray goes through the jittered ndc, so the hit point projects there with the unjittered current matrix; motion = previous
  projection of that point minus that ndc. Measured: forest, static camera, jitter on: the `motion` view is flat grey (0 pixels over 2/255 off, max 1).
- **Unit test:** the sequence stays in the pixel and visits all quarters; the motion formula in floats equals a double precision projection 1e6 / 2.5e6 blocks from the origin.
- **Views:** `jitter` (offset as colour, grey 0.5 = none), `flags` (4.2). Both are drawn by `primary.comp`; **views 12 and 13 only are drawn by `shade.comp`**
  (the 4.2 `flags` view was drawn by nothing until this fix: a view number above 11 needs its branch inside the `mode < 12 || mode >= 14` range).
- Tool: `CAPTURE_PROPS="halcyonJitter=18" python tools/captures.py run ...` passes Gradle properties (Python upper-cases `ORG_GRADLE_PROJECT_x` env names on Windows: ignored).
- Checks (light, one run each): shaded `m4-window-day` with jitter on vs off 38.8 dB, validation 0. `-PhalcyonWaterLayers=0` does not interact (the layer cap is in the walk, jitter only moves the first ray).

## Done (4.3b, 2026-12-21)
- **Since 2026-12-22 (M5 R6)** each captured vertex names its own place in last frame's list (`EntityCapture.follow`: per mesh and texture, quads matched from both ends,
  same UV and within a block), so a mob coming or going no longer drops every mob's motion. The next lines describe the first version.
- **Entity and hand motion:** `EntityCapture` keeps a copy of last frame's captured vertices per kind (`historyAddress`, 3 MB each, copied at the end of the primary
  pass in `recordHistory`, so no race with the next frame's capture). The primary pass looks up the hit triangle's previous corners (same prim, same barycentrics) and
  projects that point with the previous matrices: previous positions are already relative to the previous camera, so no camera delta. Used only when the vertex count
  equals last frame's (`historyMatches`); otherwise the camera-only vector. UBO words 288..320 (`histAddr`, `histInfo`).
- **Through water and glass:** the pixel follows the first opaque hit behind the surface along the straight view ray (`behindT`), or the sky direction when nothing
  is behind. The surface itself is not tracked (its own motion is the wave animation, 4.7/later).
- Checks (light, one run each): static entities scene (golem, cow, villager, allay, armor stand...) with a static camera: 78,632 entity pixels and 463,875 terrain pixels all
  within 1/255 of zero motion (a wrong triangle match would give large vectors); pond scene through water: flat, same bar; validation 0 on both (the first run found a
  leak of the history buffers at shutdown: freed in `EntityCapture.close`). Scenes `m4-motent-k` (kind) and `m4-motent-m` (motion) are the regression pair.

## Limits (open, each recorded)
- **Not measured:** a moving camera or a moving entity (no camera path in the bench; the unit test covers the camera maths). The entity lookup assumes vertex i is the same
  vertex when the count is unchanged: a mob entering and another leaving in one frame would give one wrong frame (rare; the denoiser's history test must reject it, M5).
- **Hand:** no hand pixels in the test scene (the held item did not appear in the kind view); its path is the same code, unverified.
- **Entity behind glass/water** gets the camera-only vector; the frame texels of plain glass (opaque frame) follow the view behind them, not the frame (thin, wrong only under motion).
- Depth-match counters get more edge mismatches with jitter on (the raster is not jittered): not measured.
- 6 MB of history buffers exist whenever the primary pass runs.
- **Swaying foliage (4.7):** the hit's sway weight (its vertices' sway bits, interpolated) times the difference of the sway at last
  frame's clock and this frame's is added to the previous position (`primary.comp`, `foliage.md`). Foliage seen through water or glass
  is treated as still.
