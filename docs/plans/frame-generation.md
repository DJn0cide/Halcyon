# Frame generation

Pictures made between the real ones, so motion looks smoother. Asked for by the user on 2027-01-01 ("fsr 3 fg, dlss's latest framegen, and ideally fsr 4's ml based fg"), approved the same day.

## Goal
- Setting **Frame generation**: Off (default), FSR 3.1, FSR 4 ML, DLSS. Separate from the upscaler, any mix works. DLSS also gets **Multiplier**.
- The interface stays sharp, menus show real frames only, F3 tells real and shown frames apart. The 60 fps target counts real frames only.
- Nothing of AMD's or NVIDIA's is shipped: the player supplies the files. Without the files, or with the setting Off, the game is exactly what it was.

## Approaches
1. **AMD's and NVIDIA's own presenters (chosen).** Their library takes the place of the swapchain, makes the frame while we present and spaces the pictures evenly. Gives the driver-assisted timing of new
   Radeon drivers and is the only way NVIDIA offers. Intrusive: it wants queues of its own and owns the swapchain.
2. Our own presenter with AMD's generator: no driver-assisted timing, and even pacing is the hard part. Dropped.
3. The driver's own (AFMF, Smooth Motion): nothing to build, but it knows neither depth nor motion and smears the interface. Dropped.

## How it works (AMD, `FfxFrameGen`)
- **Files:** `amd_fidelityfx_framegeneration_vk.dll` next to the other two (SDK 2.4). It holds generators 3.1.6 and 4.0.2 (ML: Windows 11, RX 9000) and the presenter 4.0.0. The ML one is listed only to a real device.
- **Device:** up to three more queues (present, acquire, async compute), made only when the file is there; timeline semaphores.
- **Swapchain:** `SlRuntime.createSwapchain` and the rest of its swapchain calls go to AMD's presenter while the setting is on. Turning it on or off makes the swapchain again.
- **Each frame:** after the upscaler: configure (frame number, interface-free picture, on/off), then "prepare" with depth and motion at render size. Once the world, the hand and the full-screen overlays (darkened edges, pumpkin: `FrameGenGuiM`) are drawn: copy of the picture before the interface.
  In present: AMD calls back, we dispatch the generator into the command buffer it hands us.
- **Off in menus** and on the title screen: the presenter stays, it just passes frames on.
- **No Anti-Lag:** AMD's Vulkan presenter does not tell it which frames are generated, and it holds the game back up to 200 ms (`debug/frame-generation/profile.md`).
- **Waiting for the device:** always through `Vulkan.waitIdle()`, which lets AMD's own thread finish first.

## DLSS (after AMD is played)
Streamline's `sl.dlss_g` with Reflex; multiplier up to what the card says; fixed steps only (the automatic mode and VSync are DirectX 12 only). Untested here: needs an RTX 40 or 50.

## Steps
1. Frame times before. 2. Queues. 3. Presenter and generator. 4. Setting, menus, F3. 5. Both versions in the game: picture, numbers, validation. 6. Docs, changelog; the user plays. 7. DLSS.
