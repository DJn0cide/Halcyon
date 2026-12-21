# Optimisation round: where the trace time goes (measured 2026-12-21, nothing optimised yet)

RX 9070 XT, forest `m4-cost-f`, 2560x1440, upscaler off, sway 48, one run each (base run twice: shade 8.07 / 8.18 ms).

| Switched off | Shade ms | Saved | Picture unchanged if done properly? |
|---|---|---|---|
| nothing | 8.07 | | |
| the whole bounce | 1.64 | 6.5 | no |
| the sun ray's water/glass walk (`waterTransmit`) | 5.77 | 2.3 | yes where no water is crossed |
| block lights | 7.47 | 0.6 | grid: yes or better |
| block light visibility ray only | 7.99 | ~0.1 (noise) | |
| bounce ray capped at 48 blocks | 7.35 | 0.7 | no |
| cutouts opaque beyond 10 blocks | 7.49 | 0.6 | no |

Primary rays 1.7 ms, exposure 0.3 ms, everything else under 0.3 ms. In this scene 64 of 152 light clusters are looped over at
each path vertex. Temporary shader edits for the water and block ray rows; the other rows use existing dev switches.
