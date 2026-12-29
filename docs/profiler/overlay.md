# On-screen profiler

**Debug page -> "Profiler overlay"** (saved in `config/halcyon.json`; dev `-PhalcyonProfiler=true`, `-PhalcyonProfilerPage=0..5`).
Half-transparent panel, top right; **Page Up / Page Down** switch pages (rebindable, Controls -> Halcyon). Hidden with F1.

| Page | Shows |
|---|---|
| Frame | frame time and 1 % low, fps, GPU all passes, CPU renderer work |
| GPU raster and builds | chunk structures, foliage sway, sky, terrain, entities, water/particles/weather, interface |
| GPU ray tracing | entity structures, top level, primary rays, sky tables, shading + bounces, exposure/upscale |
| CPU | structure scheduler, entity capture, top level, pass recording (render thread, ms) |
| Scene | window and ray size, upscaler, view, bounces, instances, swaying structures, block lights |
| Memory | structures, scratch, sway copies, top level, entities, video memory, Java heap |

## How
- `prof/Prof` keeps the last 120 samples per key (600 for frame time); "-" means nothing arrived for a second.
- `prof/ProfilerOverlay.draw` runs from `MainPassM` **after** `AccelFrame.recordLate`, in the load-op render pass: the ray traced
  picture is copied over the finished frame, so a normal HUD element would be hidden under it.
- Raster spans come from `GpuTimers` (timestamps between parts; inside one render pass they overlap, so per-part values are
  approximate). Ray tracing spans come from `AccelFrame`'s timestamp pool (query 11 closes the primary rays).
- **Every compute pass on its own** in bench reports (`gpuMs`): `ImageStage` and `PrimaryPass` set a mark after each dispatch (`GpuTimers.mark`, up to 64 a frame), only while the bench or the profiler runs.
- **Budgets** are in `ProfilerOverlay` (green <= 80 %, yellow <= 100 %, red over). Only the frame values (8.3 working, 16.6 hard)
  are the project's; the per-part values are a split of 8.3 made with the overlay and can be changed freely.
- Sun, bounce and block light rays share one dispatch ("Shading and bounces"); timestamps cannot separate them.
