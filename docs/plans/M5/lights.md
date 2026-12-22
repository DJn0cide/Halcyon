# M5 many lights (draft 2026-12-20): light tree (5.1) and light reuse (5.6)

Roadmap: `../../ROADMAP.md` (M5 "Many lights and denoiser"). Starts from `../M3/lights.md`. Goal (user, 2026-12-20): **no limit on light distance or
shadow distance, and a light count whose cost stays flat** (thousands of emitters in view, lava lakes, glowstone caves, lit villages), instead of
switching lights off by distance. Today's caps (64 lights, 64-block scan) are temporary.

## Why they exist today (lights.md)
1. Per pixel a loop over the nearest 64 clusters: cost grows with the light count. 2. The list is the lights nearest to the *camera*, not to the shaded
point. 3. The CPU scan covers 64 blocks around the camera (1 ms a frame). 4. One light sample per pixel: more similar lights means more noise.
One shadow ray per sample is already flat; selection and noise are the problem.

## 5.1 Light tree (option B), first step of M5
- **Source:** emitters per loaded chunk section, kept by events (section built or loaded, block changed, section unloaded), not by a camera scan. Reach =
  every loaded chunk; beyond that lights belong to Farfield (M7; record it, do not solve it here).
- **Tree:** octree over section-aligned cells (leaf = today's 4x4x4 `LightClusters` with real members; levels above up to the loaded extent, about 6 above a
  16-block section at render distance 32). Node (32 bytes): power (sum of level^2 x colour), power-weighted centre, bounding radius, child offset and mask.
  Centres are stored relative to the node's cell origin (precision; same 1,024-block rebase rule as the TLAS).
- **Sampling:** stochastic descent from the root: at each node pick a child with probability proportional to power x cosine bound / max(d^2, radius^2) for the
  *shaded point*; pdf = product of the choices; then a member of the leaf by weight, one visibility ray to its sphere (as now, `tmax` = distance to the light,
  no cap). Far lights merge into coarse nodes by themselves, so there is no distance limit and cost is about the tree depth. The smooth reach window
  `(1 - (d/reach)^4)^2` is dropped at the go/no-go if the numbers allow (decision recorded then).
- **Updates:** a changed emitter updates its leaf and the path to the root (log N); dirty ranges are copied to the per-frame slot buffer; nothing is rebuilt.
- **Reference mode:** same tree with more samples; a brute-force loop over all lights stays as the *check* (scene `lights-many-ref`: tree and brute force
  converge to the same image).
- **Step L0 (can run any time, first thing in 5.1):** measure the scaling of today's code at 64, 256, 1024, 4096 lights in view (`-PhalcyonBlockLights`):
  loop time, ray time, noise (reference vs shaded PSNR). Decides what the tree must beat.
- **Go/no-go 5.1:** 4096 lights in view cost at most today's 64 plus 0.5 ms at 1707x960; no scan radius or distance cap; tree vs brute force over 50 dB;
  placing or breaking a torch relights the next frame, update under 0.2 ms CPU; validation 0; memory of the tree reported (budget 16 MB for 100k emitters).
- **Toggle question at 5.1:** light reach (debug flag), light count cap (debug flag), whether any Lighting preset entry is needed.

## 5.6 Light reuse, ReSTIR DI (option C), conditional
Built only if, after 5.1-5.5, the denoised frame misses the M5 error target because of light noise (the go/no-go reads the numbers). Shares the temporal
(5.2) and spatial (5.3) machinery of the denoiser.
- Per pixel one reservoir (light member, weight, sample count: 16 bytes, two copies for history; at 1707x960 about 52 MB, counted in the VRAM budget).
- Candidates: 4 from the tree; temporal reuse by the motion vector (4.3) with a normal and depth test; 1-2 spatial neighbours; visibility only for the
  winner (still one shadow ray per pixel); sample count clamped (20x rule); disocclusion falls back to fresh candidates.
- Bias: unbiased variant first (extra visibility rays off), biased only if the cost needs it; both checked against the reference.
- Needs: motion vectors and jitter (4.3), reservoir slots reserved in the G-buffer contract (4.2), block light as its own signal (4.4).
- **Go/no-go 5.6:** light noise after the denoiser within the agreed error at 4096 lights; added cost under 0.6 ms at 1707x960; no ghosting behind moving
  entities (held torch, burning mob: those lights join the tree through the entity-light entries of BACKLOG).

## Not in this plan
Entity and particle lights (BACKLOG; they need per-frame tree inserts), emission colour from textures, area lights bigger than a block face, lights in Farfield tiles (M7).

## RIS note (2026-12-21)
Plain RIS (several tree candidates, unshadowed BRDF x radiance target, shadow ray only to the winner; est. +0.2 ms, no history) was offered for 5.1 and kept in 5.6 by decision. If 5.6 is dropped, revisit RIS alone: it needs no motion vectors.
