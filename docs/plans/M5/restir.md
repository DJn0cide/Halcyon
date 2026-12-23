# 5.6 Light reuse (ReSTIR) as a speed setting

Asked by the user (2026-12-23): ReSTIR in the options, for weaker PCs and for more FPS. Numbers behind this plan: `debug/restir/profile.md`.

**When:** M8, near the end of version 1 (user, 2026-12-23). By then materials (M5b) and far terrain (M7) are in, so its gain is measured on the final frame.

**Until then, so that it stays easy to add:**
- Light and texture colour leave the shading pass apart, as now; sun and leftover bounces keep passes of their own.
- With normal maps (M5b) neighbours differ in normal: a kept sample stores where its light comes from, not the finished light, so each pixel applies its own normal.
- About 80 MB of video memory stay free for it in the budget of M7.
- Measure R0 anew then: the numbers below are from before M5b and M7.

## The idea
ReSTIR on its own does not make a frame faster here: it adds work, and lamps are 0.2 ms (forest) to 1.5 ms (berry cave) of a frame. What saves time is **shading fewer pixels**; what
makes that look right is **pixels handing each other their light samples**. So: light is worked out for every second or fourth pixel, and reuse (ReSTIR) fills the rest.
What is seen first, textures, edges, the hand and mobs stay at every pixel: only light is shared.

## The setting (user: yes, in the options)
Halcyon settings, Performance, **Light reuse (ReSTIR)**: **Off** (default, today's picture) / **Balanced** (half the pixels) / **Performance** (a quarter). Works on every ray tracing card, no vendor code.
Saved in `halcyon.json`, bench scene key `@reuse=`. The reference view and the furnace ignore it. Needs the denoiser: with it off the setting is greyed out and says why.

## Expected (estimates on the RX 9070 XT, FSR Quality; shading only grows with the pixel count)
| | Today | Balanced | Performance |
|---|---|---|---|
| forest, frame | 3.7 ms | about 3.1 | about 2.8 |
| berry cave, frame | 5.1 ms | about 3.8 | about 3.1 |
After 0.3 ms for the reuse. A weaker card should gain the same share or more milliseconds; **not testable here** (no RTX 20 card).
Memory: 26 MB for lamps and about 50 MB for bounced light at half the pixels, FSR Quality.

## Milestones (each ends with numbers, and stops the plan if its gate fails)
| | Work | Gate |
|---|---|---|
| **R0 Scenes** | baseline `restir-before` for: forest still and walking, `cave-berry` still, turning and walking, lamp cave, lamp switched off, swimming mobs, pond; limits below written down | runs in a few minutes |
| **R1 Half the pixels** | a checkerboard that swaps every frame; the pixels to shade are packed into a dense dispatch; the denoiser takes the gaps from its history and neighbours. No reuse yet | forest at least 0.6 ms and berry cave at least 1.0 ms faster. If not, ReSTIR cannot help speed: stop and report |
| **R2 Reuse for lamps** (ReSTIR DI) | per shaded pixel one kept lamp sample (16 bytes, two copies): fresh pick + last frame's by motion vector + 1 or 2 neighbours, normal and depth tested, age limited; shadow ray for the winner only | flicker and turning error at half the pixels no worse than Off + 10 %; at most 0.3 ms |
| **R3 Reuse for bounced light** (ReSTIR GI) | the same for the point a bounce hit; it is the larger part of the cost and noise. Buffers shared with R2 | the same limits in the forest and `cave-dark`; at most 0.3 ms more |
| **R4 A quarter of the pixels** | Performance: one of each 2 x 2, taking turns; wider reuse | berry cave at least 1.7 ms faster than Off; a visible loss is allowed, spots and ghosts are not |
| **R5 The setting** | the option, tooltip, saving, switching while playing, fallback; unit tests | no hitch on switching beyond a new history |
| **R6 Finish** | full milestone run with validation, once per choice; docs, code map, numbers; ask about merging | Off costs and looks exactly as before |

## Limits against Off (every step)
Spots 0.0x % (`spots.py`, `breathe.py`); lamp off at most 1.10 after 20 frames; light within 2 % of the reference; mobs without trails; mirrors, water and glass as sharp as now (they stay at every pixel at first).

## Risks
- **Reused samples look alike**, and the denoiser takes neighbours for independent: blotches instead of grain. Age limit about 20 samples, spacing of the neighbours changed every frame; the filter's noise estimate comes from the kept weights.
- **A lamp that went out or a door that closed** lives on in kept samples: test the winner's shadow ray every frame, drop samples of changed blocks (the light list knows them).
- **Plants**: blades differ from pixel to pixel; they may have to stay at every pixel (costs part of the forest's gain).
- **Registers**: the shading shader sits at 96, the limit for full speed. Reuse goes into passes of its own.
- **Bias**: the version that keeps the brightness right first; the cheaper one only if the 2 % holds.

## Not in this plan
Whole path reuse (ReSTIR PT, 5.9): more picture, not more speed; it can use R2's and R3's buffers later. More rays only where noise is (5.10).
