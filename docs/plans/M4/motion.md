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

## Not done yet (4.3b, open)
- **Entity and hand motion:** entity vertices of the previous frame are kept (`EntityCapture`, valid when the vertex count matches, `prevCountMatches`), but the shader does not read
  them: entities still get the camera-only vector. Needs per-instance previous vertex address in the table plus the same triangle index.
- **Through water and glass:** rule from `contract.md` (reproject the walk's final opaque hit as if the surface were absent) is not written yet.
- **Moving camera numbers:** the unit test covers the maths; a measured walking-camera scene is not run. Edges of the depth match (raster is not jittered) get more
  mismatches with jitter on: not measured, expect it in the depth-match counters.
