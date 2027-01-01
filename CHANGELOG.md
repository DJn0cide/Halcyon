# Changes since 0.1.0

Only what is not released yet. At a release this text becomes the release notes, and the list starts empty again.

## Added
- Halcyon creates the folders `halcyon/fsr` and `halcyon/dlss` at startup, so you can see where AMD's and NVIDIA's files go.
- Frame generation (off by default): FSR 3.1 on any supported card, FSR 4 ML on Radeon RX 9000. It shows one made-up picture between every two real ones for smoother movement. It needs one more file from AMD, `amd_fidelityfx_framegeneration_vk.dll`.
- DLSS frame generation with NVIDIA Reflex for GeForce RTX 40 and newer, with a Multiplier setting on cards that can show more than one made-up picture. It needs five more files from NVIDIA. Not tested on a card yet.

## Fixed
- Under a pool or glass tank in the open air, the sky around it no longer turns into deep water, and land far away no longer goes black.
- Crash at startup with owo-lib, which mods such as Deeper and Darker need.
- Possible crash when a world opens while the loading screen is still being drawn, for example with a launcher's quick play and C2ME's OpenCL add-on.
