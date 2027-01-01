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

## How it works (DLSS, `DlssFrameGen` and `SlRuntime`)
**Never run on a card that can do it: needs a GeForce RTX 40 or newer.** What could be tried here was tried with `-PframeGenRehearse` (everything but the generator; Reflex's file loads on any card).
- **Files** (Streamline 2.14 or newer, next to the DLSS ones): `sl.dlss_g.dll`, `nvngx_dlssg.dll`, `sl.reflex.dll`, `sl.pcl.dll`, `NvLowLatencyVk.dll`. Without them nothing changes for DLSS.
- **Device:** each feature's wishes are kept apart, so a missing one for frame generation never takes the DLSS upscaler away. Its queues come first in a family (Streamline takes a run of them), AMD's after. The log line
  "DLSS frame generation wants:" says what the files asked for: first thing to read in a player's log.
- **Window:** the surface is made a second time through Streamline, which is how it learns the window (`SlRuntime.surface`).
- **Swapchain:** loaded (`slSetFeatureLoaded`) before a swapchain is made for it, unloaded before the next one that is not. Streamline's hooks then sit in the same swapchain calls the DLSS upscaler already uses. VSync is off: NVIDIA has none for it under Vulkan.
- **Each frame:** one token for Reflex, the camera, the upscaler and the generator. After present: new token, Reflex sleeps, then the mouse is read. Markers around simulation, recording and present.
  After the upscaler: camera, depth and motion; before the interface: the picture. They must stay as they are until present.
- **Menus:** mode off, memory kept. **Switched off:** memory freed with the swapchain.
- **Multiplier:** 2x up to what the card reports. Fixed steps only, NVIDIA's automatic mode is DirectX 12 only. The setting shows only where DLSS frame generation runs.
- **Trouble:** Streamline's status is read every frame; 30 bad ones in a row, or any error, turn it off until the game restarts, with the reason in the log.

### To check on an RTX card
1. The log: "frame generation: available", "up to Nx", no "stopped". 2. F3: shown fps = real fps x multiplier. 3. Picture while turning fast: block edges, hand, water, hotbar and chat. 4. Menus and back, window resized, switched off and on, FSR 3.1 in between.
5. Real fps with it on and off in the same place. 6. With the DLSS upscaler, Ray Reconstruction and an FSR upscaler. 7. VSync on in the settings: it must still run.

## Steps
1. Frame times before. 2. Queues. 3. Presenter and generator. 4. Setting, menus, F3. 5. Both versions in the game: picture, numbers, validation. 6. Docs, changelog; the user plays. 7. DLSS: built 2027-01-01, waits for a card.
