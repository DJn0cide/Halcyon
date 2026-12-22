# Uploads and frame pacing (`vulkan/Synchronization.java`)

**Problem (found 2026-12-22):** animated textures and the light map upload on the graphics queue, 20 times a second. Upstream's
`endFrame()` waited for their fence before submitting the frame, and that fence sits behind the previous frame's GPU work: once per
game tick CPU and GPU ran one after the other. The 1% low was twice the average in every still scene.

**Now:** two kinds of uploads.
- **Graphics queue** (`addOrdered`): submission order plus the image barriers put them before the frame that uses them. No CPU wait.
  Command buffers and the staging buffer they read belong to an *epoch* (one per submitted frame, frames in flight + 1 of them) and are
  recycled when the ring comes round, when their fences have long been signalled.
- **Transfer queue** (`addCommandBuffer`: chunk vertices): no order against the graphics queue, so `endFrame()` still waits for them. They
  do not sit behind a frame, so the wait is the copy itself.

`waitFences()` still waits for everything (swapchain changes, `flushCmds`, a full staging buffer, recursive ticks).

## Gotchas
- `Vulkan.getStagingBuffer()` follows the epoch, not the frame slot: uploads recorded between two frames belong to the next submission.
- A temporary staging buffer (uploads over 64 MB) is freed through `whenUploadsDone`, not `scheduleFree` directly.
- Freeing an image waits for all uploads first (`MemoryManager.freeImages`): one may still be writing it. Rare, so the stall is accepted.
- Barriers to and from `SHADER_READ_ONLY` cover the compute stage: our passes read the atlas there. Upstream covered fragments only.

**Result:** forest, FSR Quality: 1% low 9.90 -> 5.51 ms, average 5.16 -> 5.00 (first measured against a flooded world; like for like on the drained one: 1% low 9.25 -> 5.38, average 4.81 -> 4.95, a later run 4.76: no change of the average).
