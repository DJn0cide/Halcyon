# Optimisation round 4: 2026-12-22
| Change | Result |
|---|---|
| No CPU wait for texture uploads (`docs/base/uploads.md`) | forest 1% low 9.90 -> 5.51 ms, average 5.16 -> 5.00 (first measured against a flooded world; like for like on the drained one: 1% low 9.25 -> 5.38, average 4.81 -> 4.95, a later run 4.76: no change of the average) |
| Light list rebuilt only when a light, the camera (2 blocks), the origin or the cap changed (`LightList.java`; replaced by the light tree, `../M5/lights.md`) | 0.22 -> 0.014 ms CPU per frame, still camera |
| Primary pass: streamed fetch, 8x4 groups, `Tri` struct removed | **no gain** (0.705 -> 0.711 ms): 75 registers, it was never short of them. Kept: less code |
| Reference samples numbered by the reference itself | the same view gives the same picture whatever ran before |

Baselines from before 05:45 that show the test plaza are flooded (`docs/profiler/tests.md`).
