# Code map

## `/`

### `build.gradle`
Build, dependencies, run configs (suite, bench, validation).

## `src/main/java/net/vulkanmod/`

### `src/main/java/net/vulkanmod/Initializer.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `Initializer`
- L22 `onInitializeClient()`
- L48 `loadConfig(path)`
- L59 `getVersion()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/config/`

### `src/main/java/net/vulkanmod/config/Config.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `Config`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/Platform.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `Platform`
<!-- /auto -->

## `src/main/java/net/vulkanmod/config/gui/`

### `src/main/java/net/vulkanmod/config/gui/GuiElement.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `GuiElement`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/GuiRenderer.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `GuiRenderer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/OptionBlock.java`
Upstream VulkanMod.
<!-- auto -->
- L5 record `OptionBlock`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/VOptionList.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `VOptionList`
- L290 class `Entry`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/VOptionScreen.java`
Upstream VulkanMod.
<!-- auto -->
- L22 class `VOptionScreen`
<!-- /auto -->

## `src/main/java/net/vulkanmod/config/gui/widget/`

### `src/main/java/net/vulkanmod/config/gui/widget/CyclingOptionWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `CyclingOptionWidget`
- L105 class `Button`
- L166 enum `Direction`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/widget/OptionWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L26 class `OptionWidget`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/widget/RangeOptionWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `RangeOptionWidget`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/widget/SwitchOptionWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `SwitchOptionWidget`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/widget/VAbstractWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `VAbstractWidget`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/gui/widget/VButtonWidget.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `VButtonWidget`
<!-- /auto -->

## `src/main/java/net/vulkanmod/config/option/`

### `src/main/java/net/vulkanmod/config/option/CyclingOption.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `CyclingOption`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/option/Option.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `Option`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/option/OptionPage.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `OptionPage`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/option/Options.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `Options`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/option/RangeOption.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `RangeOption`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/option/SwitchOption.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `SwitchOption`
<!-- /auto -->

## `src/main/java/net/vulkanmod/config/video/`

### `src/main/java/net/vulkanmod/config/video/VideoModeManager.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `VideoModeManager`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/video/VideoModeSet.java`
Upstream VulkanMod.
<!-- auto -->
- L7 class `VideoModeSet`
- L71 class `VideoMode`
<!-- /auto -->

### `src/main/java/net/vulkanmod/config/video/WindowMode.java`
Upstream VulkanMod.
<!-- auto -->
- L3 enum `WindowMode`
<!-- /auto -->

## `src/main/java/net/vulkanmod/gl/`

### `src/main/java/net/vulkanmod/gl/GlUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `GlUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/gl/VkGlBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `VkGlBuffer` — TODO: This class is only used to emulate a CPU buffer for texture copying purposes  any other use is not su...
<!-- /auto -->

### `src/main/java/net/vulkanmod/gl/VkGlFramebuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `VkGlFramebuffer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/gl/VkGlProgram.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `VkGlProgram`
<!-- /auto -->

### `src/main/java/net/vulkanmod/gl/VkGlRenderbuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `VkGlRenderbuffer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/gl/VkGlTexture.java`
Upstream VulkanMod.
<!-- auto -->
- L19 class `VkGlTexture`
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/api/`

### `src/main/java/net/vulkanmod/halcyon/api/PlanetPicture.java`
API `halcyon:planet`: the ground of the planet below the End, from whoever made the world.
<!-- auto -->
- L10 interface `PlanetPicture` — The ground of the planet that hangs below the End, from whoever knows it: entry point "halcyon:planet".
- L15 record `View` — @param size places across; away: the eye's distance from the planet's middle, in its radii; half: angle to ...
- L18 record `Ground` — @param latitude of the middle, radians; rgba: four bytes a place, colour (sRGB, matt), then 255 where open ...
- L21 `prepare(view)` — Asked in every world, now and then: a good moment to begin making the picture and to keep it on the disk.
- L24 `ground(view)` — The picture for the world the player is in; null where there is none to come.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/api/WaterSource.java`
For mods that know the waves of the sea: trains, their strengths by place, limits by depth (entry point halcyon:water).
<!-- auto -->
- L7 interface `WaterSource` — The waves of the sea in the world the player is in, from whoever knows them: entry point "halcyon:water".
- L13 `ready()` — Can this world be asked now?
- L16 `seconds()` — The waves' clock, seconds: does not jump when the time of day is set.
- L19 `level()` — Height of the flat sea, y.
- L22 `trains(kx, kz, omega, phase)` — Radians a block along x and z and a second, and where each train starts: the height is the sum of strength ...
- L25 `shift()` — The moment the weather is asked for, to be given to #strengths: the weather's clock less the waves'.
- L28 `strengths(slot, shift, px, pz, out, from)` — How high each train is, blocks above the middle, at place (px, pz) * PLACE and moment slot * SLOT: TRAINS n...
- L31 `strengths(windX, windZ, rough, out, from)` — The same for a wind, blocks a second; rough: 0 steady, 1 from everywhere.
- L34 `limits(x0, z0, step, across, out)` — How high waves may get, trough to crest: across x across points from x0, z0 on, x first, step blocks apart;...
- L37 `limit(depth)` — The same for a place with so many blocks of water.
- L44 `calm(x, z, across, out)` — How high waves may get in cells of 8 blocks, across x across from cell (x, z) on, x first, with what stands...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/api/WeatherSource.java`
What a mod tells about the air (entry point `halcyon:weather`); Geoforge has a copy.
<!-- auto -->
- L8 interface `WeatherSource` — The state of the air in the world the player is in, from whoever knows it: entry point "halcyon:weather".
- L34 `ready()` — Can this world be asked now?
- L37 `seconds()` — The world's clock in real seconds at its normal pace; jumps when the time is set.
- L40 `fill(seconds, x0, z0, step, across, out)` — across x across points from x0, z0 on, x first, step blocks apart, VALUES numbers each.
- L43 `lava(x, z)` — Below which height, y, caves hold lakes of lava at a place; NaN: nobody knows.
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/bench/`

### `src/main/java/net/vulkanmod/halcyon/bench/AccelSpike.java`
G0 spike (-PhalcyonAccelSpike): one-shot build and compaction of a BLAS per section (solid+cutout, water+glass) and a world-space TLAS; logs `accel` by census group (steady/in-flight/peak), then frees all.
<!-- auto -->
- L48 class `AccelSpike` — G0 spike (docs/plans/M2, 2.4): build and compact a bottom-level structure for every meshed section, straigh...
- L55 class `Range` — One (layer, facing) vertex range of a section; dx/dy/dz place its section relative to the structure origin.
- L61 `Range(layer, buffer, first, count)`
- L68 `layer()`
- L69 `buffer()`
- L70 `first()`
- L71 `count()`
- L74 class `Item`
- L86 class `Group`
- L93 `flight(delta)`
- L98 `run()`
- L444 `merge(items, small)` — Joins small structures of one chunk column (same kind and census group) up to a triangle cap per structure.
- L483 class `ChunkSource` — The chunk structures as a scene source: one instance per built structure, mask by kind.
- L486 `ChunkSource(items)`
- L489 `name()`
- L492 `collect(out, rx, ry, rz)`
- L503 `add(to, g)`
- L513 `describe(g)`
- L531 `geometriesFor(item, Map<Long, addressOf)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/BenchReport.java`
Writes one run as JSON (docs/profiler).
<!-- auto -->
- L17 class `BenchReport` — Writes one run as JSON; read by tools/bench.py.
- L18 `write(scene, frames, Map<String, gpu)`
- L69 `stats(s)`
- L77 `round(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/BenchRunner.java`
Unattended scene run: join, set up, settle, warm up, record, quit.
<!-- auto -->
- L33 class `BenchRunner` — Runs scenes unattended in one game instance: open the world, then per scene set up, wait for chunks, warm u...
- L34 enum `State`
- L63 `active()`
- L68 `openWorld(title)` — From the title screen.
- L88 `load(i)`
- L100 `next(mc)` — The next scene of the list in the same world, everything a scene left behind put back.
- L123 `frame()` — Once per frame, at the top of Minecraft.runTick.
- L164 `confirmWarnings(mc)` — Our worlds use a custom preset, so the game asks "experimental settings, are you sure?": answer it.
- L176 `setUp(mc)`
- L211 `ready(mc, now)` — Everything meshed and in the ray tracing structures for READY_FRAMES in a row: a picture taken earlier can ...
- L224 `settle(mc, now)` — Wait until no chunk has arrived or been re-meshed for a few seconds.
- L248 `ping(mc, now)`
- L259 `sampleCpu()`
- L268 `startRecording()`
- L281 `remesh()`
- L293 `fly(mc, t)`
- L299 `finish(mc)`
- L317 `run(mc, command)`
- L322 `enter(next)`
- L328 `fail(why)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/EditProbe.java`
Bench: toggles blocks near the camera and times the remesh.
<!-- auto -->
- L18 class `EditProbe` — For scenes with "edits": toggles one block at a time next to the camera and times how long its section take...
- L27 `reset()`
- L37 `frame(mc, scene, now)`
- L50 `edit(mc, scene, now)`
- L70 `section(p)`
- L75 `restore(mc)` — Puts every edited block back, so the next run sees the same world.
- L82 `report()` — The bench JSON entry; null when the scene makes no edits.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/LiveAccelProbe.java`
Bench driver for the live scheduler: waits for idle, probes the live top level (far tile, forced rebase), cools down, writes the accelLive report.
<!-- auto -->
- L22 class `LiveAccelProbe` — Bench driver for the live scheduler (-PhalcyonAccel): at the end of warm-up it waits until the scheduler ha...
- L23 enum `Phase`
- L32 `LiveAccelProbe()`
- L35 `reset()` — Returns true when all steps are done.
- L47 `poll()`
- L137 `collectBoxes(mc)` — What the game says is near the camera: entities (not the player) and blocks with a block entity.
- L162 `result()`
- L165 `report()` — Statistics of the recording window plus memory by role.
- L203 `windowMap(sch, scene)` — Scheduler statistics since the last reset (the whole run for "fill", the recording window for "window").
- L264 `mb(b)`
- L265 `round(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/MemoryProbe.java`
Bench: per-second memory log.
<!-- auto -->
- L24 class `MemoryProbe` — For scenes with "memoryLog": once a second, what was freed, what the geometry buffers hold, what the alloca...
- L28 `reset()`
- L33 `frame(scene, now)`
- L64 `geometryBytes()` — {reserved, used} bytes of all chunk geometry buffers.
- L72 `report()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/Scene.java`
Scene file fields and loading.
<!-- auto -->
- L11 class `Scene` — One saved test scene (bench/scenes/*.json).
- L46 record `View`
- L61 `load(file)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/SceneSettings.java`
Per-scene runtime settings, so variants compare inside one game instance.
<!-- auto -->
- L19 class `SceneSettings` — Settings a scene changes for its own run ("settings" in the scene file), so variants compare inside one gam...
- L52 `SceneSettings()`
- L54 `apply(Map<String, settings)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/Screenshots.java`
Photographs a scene's views before recording (debug only).
<!-- auto -->
- L16 class `Screenshots` — Photographs a scene's "views" once warm-up is over, for the few steps whose change has to be judged by eye ...
- L24 `Screenshots()`
- L29 `reset()`
- L32 `frame(mc, scene)` — Call once per frame during warm-up; true when there is nothing (more) to photograph.
- L107 `moveMobs(mc, m, at)` — Puts every mob at its first position + frame * rate; ticks are frozen, so nothing else moves them.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/bench/SectionCensus.java`
Bench: meshed sections by what can reach them (surface, cave, sealed).
<!-- auto -->
- L22 class `SectionCensus` — One-off measurement (-Dhalcyon.bench.census=true): which meshed sections could a ray from the sky or the su...
- L26 `run()`
- L99 `flood(open, width, depth, height, sides)` — Cells of open connected to the top layer (and, with sides, to the four side walls).
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/material/`

### `src/main/java/net/vulkanmod/halcyon/material/EntityMaps.java`
Material and normal maps of the textures mobs, block entities and items are drawn with, read in the background.
<!-- auto -->
- L20 class `EntityMaps` — The resource packs' material and normal maps for everything that is not a chunk: mobs, armour, chests, held...
- L22 record `Maps` — Material and normal image; either may be null.
- L25 class `Entry`
- L33 `EntityMaps()`
- L36 `of(colour, id)` — The maps that go with a texture (its image and its number in the game).
- L48 `start(colour, id)`
- L76 `upload(p)`
- L86 `clear()` — The packs changed, or the setting: everything is read again when next drawn.
- L97 `count()` — How many material and normal maps are loaded (the bench report).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/material/LampColour.java`
Colour and strength of the light a block casts, from the glowing texels of its textures (resource packs), else by name.
<!-- auto -->
- L16 class `LampColour` — The light a glowing block casts, packed 0xRRGGBB (linear): with a resource pack the colour of the glowing t...
- L17 `LampColour()`
- L19 `of(state)`
- L32 `collect(state, sum)`
- L47 `add(sum, sprite, tint)`
- L58 `pack(sum)` — red, green, blue, emission, its square: the colour at full brightness times how strongly the glowing texels...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/material/Material.java`
One row of the material table (roughness, metal, emission, medium, reserved fields).
<!-- auto -->
- L18 record `Material` — One row of the material table (docs/plans/M2/design.md).
- L20 enum `Medium`
- L29 `frost()`
- L33 `withEmission(level)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/material/Materials.java`
The material table, block state to row lookup, and the "baked shading" switch.
<!-- auto -->
- L34 class `Materials` — The material table and the block state to row lookup (docs/plans/M2/design.md).
- L58 `Materials()`
- L60 `pack(r, g, b)`
- L65 `row(m)` — The table row for a material, adding it when new.
- L87 `isGlass(word)` — Is a vertex with this word one of plain or stained glass?
- L89 `material(row)`
- L95 `rowCount()`
- L104 `swayBits(state)`
- L115 `wordForBlock(state)` — The material word written into a vertex for a block (table row in bits 0..15, sway bits above).
- L124 `wordForCore(state)` — The word for the solid cube inside a block with a clear shell (slime): the quads no neighbour can hide.
- L129 `wordForFluid(state, fluid)` — The word for the fluid part of a block (water gets its own medium; lava is a plain emitter).
- L138 `bakedShading()` — True when chunk meshes carry baked ambient occlusion and face shade: only without ray tracing.
- L146 `emissionColour(state)` — The colour of the light a glowing block casts, packed 0xRRGGBB (docs/plans/M3/lights.md).
- L161 `isPlant(state)` — Plants thin enough for sunlight to come through from behind (FLAG_FOLIAGE; leaves have their own branch).
- L171 `packedIce(state)` — Packed and blue ice: solid blocks to the game, frosted glass to the rays.
- L175 `classify(state)`
- L204 `light(stack)` — The light level of an item: that of the block it places, 0 for anything else.
- L214 `light(state)` — The light level a block glows and shines with.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/material/OpaqueQuads.java`
Whether a quad texture has no transparent texel, so it can be meshed as opaque.
<!-- auto -->
- L16 class `OpaqueQuads` — Whether a quad's texture has no transparent texel, so it can go into the solid layer and the rays need not ...
- L19 `OpaqueQuads()`
- L21 `opaque(quad)`
- L27 `scan(sprite)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/material/PbrAtlas.java`
Material and normal maps of the resource packs (LabPBR `_s`, `_n`) in two images laid out like the block atlas; reading, mips, upload.
<!-- auto -->
- L32 class `PbrAtlas` — Material and normal maps of the resource packs (LabPBR 1.3: <texture>_s.png, <texture>_n.png) in two images...
- L40 record `Glow` — What a texture sends out, from its emission map: the sum over its texels of the colour (linear, times the e...
- L48 `PbrAtlas()`
- L51 `active()` — Some texture of the block atlas has a material or a normal map.
- L54 `glow(sprite)` — What the texture's emission map says, null without one.
- L57 `switched()` — The setting "PBR resource packs" was switched (render thread): the maps are read again or given back.
- L61 `material()`
- L62 `normal()`
- L64 `materialOrNull()`
- L65 `normalOrNull()`
- L67 `ensure()`
- L70 class `Maps` — One texture's maps, level 0 at the size of the sprite; averaged down level by level before anything is roun...
- L77 `half()`
- L88 `half(from, parts, tw, th)`
- L100 `material(i)` — Relief too fine for this level makes the surface rougher instead (the averaged normal is shorter than 1).
- L111 `normal(i)`
- L117 `length(i)`
- L123 `clamp(v)`
- L124 `unorm(v)`
- L127 `sizeCode(w, h, x, y)` — The size of a texture whose relief a ray can walk through (relief.glsl): square, 16 to 64 texels (finer one...
- L133 `level(n)` — Lifts the heights so the highest texel is at the face, as packs that never reach it would sink whole blocks.
- L144 `holes(colour)`
- L150 `readMaterial(r, g, a, to, at)` — One texel of a _s map (r g b a, 0..255) into the four numbers kept.
- L160 `readNormal(r, g, b, a, to, at)` — One texel of a _n map into normal, occlusion, height.
- L173 `fit(img, w, h, material)` — The first frame of a map at the sprite's size: texels of a larger map are averaged, those of a smaller one ...
- L190 `open(packs, sprite, suffix)`
- L205 `read(packs, name, w, h)` — The maps of one picture at the size w x h, null when no pack has any.
- L219 record `Pixels` — Material and normal texels of a texture that is not in the block atlas (EntityMaps), w x h words each in na...
- L220 `close()`
- L225 `empty(w, h, s, n)`
- L229 `put(m, x0, y0)`
- L239 `pixels(packs, name, w, h)` — For one picture.
- L248 `pixels(packs, sprites, w, h)` — For an atlas (chests, beds, armour trims ...).
- L249 record `Found`
- L266 `image(name, w, h, texels)`
- L268 `read(packs, sprite)`
- L288 `withoutMaps(Map<ResourceLocation, files, packs)` — The game puts every picture of the textures folders into its atlases, a pack's maps too: thousands, which d...
- L301 `glowOf(colour, w, h, s)` — Over the first frame of a texture; clear texels send nothing.
- L313 `linear(v)`
- L316 `rebuild(packs, sprites, width, height, levels)` — The block atlas was (re)filled: do the same with the maps.
- L333 record `Found`
- L374 `replace(w, h, levels, mat, nrm)`
- L383 `create(name, w, h, levels, data)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/prof/`

### `src/main/java/net/vulkanmod/halcyon/prof/CrashRecorder.java`
When the graphics card is lost: which steps of the frame it was at, and the driver's own report, in the log and the crash report.
<!-- auto -->
- L27 class `CrashRecorder` — When the graphics card is lost (VK_ERROR_DEVICE_LOST, Windows' "driver timeout"), says in the log and in th...
- L41 record `Made`
- L46 `CrashRecorder()`
- L49 `choose(device, extensions, info, stack)` — Before the device is created: what of it the driver has.
- L75 `begin(cb)` — A command buffer of the frame begins; the one before it in this slot has ended.
- L93 `step(cb, name)` — From here on the frame does this.
- L102 `made(device, buffer, bytes, usage)` — A buffer shaders may read through its address: by its maker's name.
- L122 `lost(result)` — Something failed with this result: for the exception's text, empty unless the card was lost.
- L139 `steps(lines)` — Oldest frame first: the first that has not ended holds the cause, the ones after it only waited.
- L159 `fault(lines)`
- L190 `what(type)`
- L200 `where(address, precision)` — The address is known up to precision bytes, a power of two.
- L211 `destroy()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/prof/FrameStats.java`
Average, 1% low and worst of millisecond samples.
<!-- auto -->
- L6 class `FrameStats` — Samples in milliseconds: average, 1% low (mean of the slowest 1%, at least one) and worst.
- L10 `add(ms)`
- L15 `clear()`
- L19 `count()`
- L23 `average()`
- L29 `max()`
- L33 `low1()`
- L43 `series()` — All samples in order, space separated, two decimals.
- L49 `sorted()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/prof/GpuTimers.java`
Vulkan timestamp marks per frame.
<!-- auto -->
- L21 class `GpuTimers` — GPU time per part of the frame, from timestamps.
- L31 `enable()`
- L47 `destroy()`
- L55 `startRecording()` — Keep the results of frames from now on.
- L60 `stopRecording()`
- L66 `frameBegin(cmd)` — First thing in the frame's command buffer, outside any render pass.
- L77 `mark(name)`
- L82 `frameEnd(cmd)`
- L88 `write(cmd, name)`
- L94 `read()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/prof/Prof.java`
Recent timing samples for the on-screen profiler.
<!-- auto -->
- L8 class `Prof` — Recent timings for the on-screen profiler (ProfilerOverlay).
- L15 class `Series`
- L19 `Series(size)`
- L24 `Prof()`
- L26 `add(key, ms)`
- L38 `avg(key)` — Mean of the recent samples, NaN when nothing arrived in the last second.
- L47 `low1(key)` — Mean of the worst 1 % of the recent samples.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/prof/ProfilerOverlay.java`
The paged on-screen profiler panel, its keys and budgets (docs/profiler/overlay.md).
<!-- auto -->
- L35 class `ProfilerOverlay` — The on-screen profiler (docs/profiler/overlay.md): a half-transparent panel at the top right, one page per ...
- L44 record `Line`
- L50 `ProfilerOverlay()`
- L52 `key(name, code)`
- L56 `init()`
- L62 `draw(pass)` — Once per frame, after the main render pass and the ray tracing: the keys, the frame time, and the panel.
- L78 `render(mc, pass)`
- L108 `panel(g, font, w)`
- L140 — the pages
- L142 `page(p)`
- L184 `sum(keys)`
- L196 `timing(l, name, ms, budget)`
- L202 `text(l, name, value)`
- L204 `scene(l)`
- L226 `memory(l)`
- L258 `mb(l, name, bytes)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/rt/`

### `src/main/java/net/vulkanmod/halcyon/rt/AccelFrame.java`
The acceleration structures in the frame: record() hook before the main pass, meshChanged() events, shutdown; off unless -PhalcyonAccel.
<!-- auto -->
- L29 class `AccelFrame` — The acceleration structures' place in the frame (docs/plans/M2, 2.4 and 2.5).
- L51 `AccelFrame()`
- L53 `gcMillis()`
- L59 `ready()`
- L66 `record(cb, slot)` — Before the main render pass: chunk structures, and a fresh capture for entities.
- L95 `recordLate(cb, slot)` — After the main render pass: entity structures, then the top level.
- L164 `fail(t)`
- L171 — GPU time of the late work: two timestamps per frame slot, read when the slot comes round again
- L172 `stampBegin(cb, slot)` — ---- GPU time of the late work: two timestamps per frame slot, read when the slot comes round again
- L243 `stamp(cb, slot, index)` — A timestamp of the frame's pool (5 and 6 bracket the shading pass, 7 and 8 the sky tables); no-op before th...
- L247 `stampEnd(cb, slot)`
- L252 `meshChanged(section)`
- L258 `sectionsDiscarded()` — The game discards every section at once (SectionGrid.freeAllBuffers): their structures go with them.
- L264 `needsVertices(area, byteOffset)` — A freed vertex segment that a structure still reads must not be handed out yet (MemoryManager.freeSegments).
- L269 `scheduler()`
- L270 `scene()`
- L271 `failed()`
- L272 `error()`
- L275 `shutdown()` — Frees the structures; the device is destroyed right after.
- L292 `resetStats()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/AccelInstance.java`
One instance a source gives the scene: BLAS address, 3x4 transform into TLAS space, mask, custom index.
<!-- auto -->
- L11 record `AccelInstance` — One instance a source gives the scene: a built bottom-level structure (device address), its 3x4 row-major t...
- L15 `AccelInstance(blas, transform, mask, customIndex)` — An instance with no vertex data for shading (fake far tile in the tests).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/AccelScheduler.java`
Keeps the chunk BLAS up to date: bucketed keys, nearest-first batched builds under caps, compaction pipeline, delayed freeing, memory and timing statistics.
<!-- auto -->
- L42 class `AccelScheduler` — Builds and keeps the bottom-level structures of the chunks (docs/plans/M2, 2.4), inside the frame's command...
- L55 class `Version` — One acceleration structure and its buffer.
- L63 class `Blas` — A key's structure: its members, and the version that is in the top level.
- L79 `Blas(key, water, own)`
- L86 class `Info`
- L91 record `Pending`
- L92 record `Copy`
- L93 record `Rec`
- L127 class `Stats` — Counters for the bench report; reset when recording starts.
- L136 `AccelScheduler()`
- L171 `stats()`
- L173 `resetStats()`
- L184 — memory and structure counts for reports
- L185 `uncompactedBytes()` — ---- memory and structure counts for reports
- L186 `compactedBytes()`
- L187 `peakUncompactedBytes()`
- L188 `peakTotalBytes()`
- L189 `structureCount()`
- L190 `backlog()`
- L191 `scratchTotalBytes()`
- L194 `idle()` — True when nothing is waiting: no dirty keys and no compaction work in flight.
- L201 `waiting(section)` — True while a section's newest mesh is not in its structure yet.
- L206 `waiting(key)`
- L212 — AccelSource
- L214 `name()` — ---- AccelSource
- L217 `consumeDirty()`
- L227 `needsVertices(area, byteOffset)` — May this freed vertex segment go to another section?
- L230 `collect(out, rx, ry, rz)`
- L247 `show(b, v)`
- L254 `hide(b)`
- L263 `moved()`
- L265 — section events (main thread)
- L266 `key(cx, cz, idx, water, own)` — ---- section events (main thread)
- L271 `keyFor(s, tris, water, foliage)`
- L280 `meshChanged(section)` — Called after a section's mesh was uploaded, replaced or freed.
- L313 `discardAll()` — The game throws all its sections away (render distance, settings, another dimension): so do we.
- L328 `refile(s, info, oldKey, newKey, water)`
- L359 `dropEmptied()` — Drops the emptied structures whose meshes stand in their new ones by now, and those with a mesh that is gone.
- L373 `markDirty(b)`
- L377 `recenter(b)`
- L404 `swayNear(s, already)` — Enters at the sway distance plus 8 blocks, leaves at plus 24, so a section on the edge is not rebuilt back ...
- L414 `updateSplit(camX, camY, camZ)` — When the camera has moved a few blocks or the sway distance changed, re-files the sections that crossed the...
- L425 — the frame
- L427 `record(cb, slot, camX, camY, camZ)` — ---- the frame Records this frame's acceleration structure work into the command buffer; call outside any r...
- L471 `finishCopies(slot)`
- L484 `readQueries(slot)`
- L509 `createVersion(bytes, compacted)`
- L524 `retire(v)`
- L530 `retireDue()`
- L535 `destroy(v)`
- L543 `recordBuilds(cb, slot, camX, camY, camZ, t0)`
- L707 `nearest(camX, camY, camZ)` — The nearest of the waiting structures into #order, as many as a frame may build: how many.
- L720 `buildFlags()`
- L725 `sq(v)`
- L727 `removeBlas(b)`
- L739 `gather(b, indexBuffer)`
- L760 `source(b, recs, geom)`
- L777 `recordSway(cb, camX, camY, camZ)` — Moves the foliage near the camera (after this frame's builds, before the top level).
- L786 `swayReport()` — The moving foliage, for the bench report.
- L789 `close()` — Frees everything.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/AccelSource.java`
Interface for anything that puts geometry in the scene (chunks, entities, far tiles); lists its instances in TLAS space.
<!-- auto -->
- L9 interface `AccelSource` — Something that puts geometry into the scene: chunks, entities, far tiles (docs/plans/M2/design.md).
- L10 `name()`
- L13 `consumeDirty()` — True once after the source's instances changed since the last call (the top level must be rebuilt).
- L16 `dynamic()` — True for a source whose instances change every frame (entities): kept apart, so the rest is not rewritten.
- L19 `moved()` — True when geometry under unchanged instances moved this frame (the top level must be refitted).
- L22 `collect(out, rebaseX, rebaseY, rebaseZ)` — Adds this source's instances; positions are world coordinates minus (rebaseX, rebaseY, rebaseZ).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/AccelUtil.java`
Shared Vulkan helpers for ray tracing structures: VMA buffers, device addresses, structure creation, build barrier, driver memory.
<!-- auto -->
- L22 class `AccelUtil` — Small Vulkan helpers shared by the ray tracing structures (AccelSpike, Tlas, TraceProbe): buffers through V...
- L23 `AccelUtil()`
- L25 `mb(bytes)`
- L29 `align(v, a)`
- L33 `check(result, what)`
- L37 `buildBarrier(cb)`
- L47 `bufferAddress(dev, buffer)`
- L53 `structureAddress(dev, as)`
- L60 `createStructure(dev, buffer, size, type)`
- L71 `createBuffer(allocator, size, usage, host)` — {buffer, allocation, mapped pointer (host-visible buffers only)}.
- L89 `driverBytes()` — What the driver says this process uses on device-local heaps (zero without VK_EXT_memory_budget).
- L103 `createReadback(allocator, size, usage)` — A host-visible buffer the CPU reads back: {buffer, allocation, mapped pointer}.
- L118 `traceBarrier(cb)` — After the frame's structure builds: makes them visible to ray queries in compute and fragment shaders.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/AreaAddresses.java`
Stable numbers for chunk vertex buffers and a per-frame table of their current device addresses, so the shading table survives buffer growth (2.6, docs/plans/M2/gbuffer.md).
<!-- auto -->
- L13 class `AreaAddresses` — Stable identity for chunk vertex buffers (docs/plans/M2/gbuffer.md, "Vertex addresses").
- L20 `AreaAddresses()`
- L22 `register()`
- L32 `set(area, vkBuffer)` — The area's vertex buffer is now this one (called on creation and on every reallocation).
- L38 `free(area)` — The area's buffer is gone for good; its number is handed out again after recycle().
- L45 `recycle(held)` — Hands out again the freed numbers no structure uses any more, so a long flight does not fill the shader's t...
- L59 `snapshot(dst, addressOf)` — Copies the current device address of every area into dst (two ints each: low, high); returns the count.
- L69 `handle(area)` — The area's current vertex buffer, 0 when freed.
- L72 `count()` — The highest number of areas there were at once, about (the table size the shader may index).
- L75 `encode(area, byteOffset)` — Shading-table encoding of "byte offset in an area's vertex buffer": high word has bit 31 set.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Astronomy.java`
Where the sun, moon and planets stand, phases and eclipses, from the day count, hour and latitude. `docs/plans/M3/astronomy.md`.
<!-- auto -->
- L12 class `Astronomy` — Where the sun, the moon and the planets stand (docs/plans/M3/astronomy.md): the real Earth's sky, run throu...
- L53 `sunDays(gameDays)` — Days since J2000 on Earth for a moment of the game (its day count with the fraction since sunrise): for the...
- L55 `moonDays(gameDays)` — The same for the moon.
- L58 `at(earthDays, hour, latitude)` — The real sky of a day since 1 January 2000, 12:00.
- L66 `at(sunDays, moonDays, hour, latitude)` — @param sunDays   #sunDays @param moonDays  #moonDays @param hour      the sun's hour angle: 0 at noon, grow...
- L90 `toWorld(equatorial(0, 0, 1)`
- L106 `sunLongitude(d)`
- L112 `outOfShadow(off, radius)` — Light on the moon's disc, on average, when its middle is off away from that of the Earth's shadow.
- L126 `covered(a, b, off)` — Part of a disc of radius a that one of radius b covers, their middles off apart.
- L133 `planets(century)`
- L151 `orbit(o, century)` — Position on an orbit around the sun, in the plane of the Earth's (astronomical units).
- L160 `equatorial(x, y, z)` — From the plane of the Earth's orbit to that of its equator.
- L164 `toWorld(eq, out)`
- L168 `dot(a, b)`
- L169 `rad(degrees)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CaveCut.java`
Which far below-ground sections are left unbuilt; ground heights.
<!-- auto -->
- L17 class `CaveCut` — Leaves unseen geometry far below ground out of memory: beyond a few chunks, a section wholly under the surf...
- L23 record `Ground` — The highest solid block of each column (z, x), and the lowest of them.
- L29 `cut(cutChunks, chunks, sectionTop, lowest...)` — Is a section whose top block is at sectionTop, chunks away, left out?
- L33 `underground(was, cameraY, ground)`
- L38 `lowestAround(level, chunkX, chunkZ)` — The lowest ground in a chunk column and its 8 neighbours.
- L46 `lowest(level, chunkX, chunkZ)`
- L48 `measured(chunk)`
- L66 `heights(chunk)` — The ground of every column of a chunk (z, x), measured once for all who ask until a block changes there.
- L68 `ground(chunk, x, z)`
- L74 `measure(chunk, x, z)` — Height of the highest solid block in a column.
- L88 `forget(chunkX, chunkZ)` — A block changed there: its ground may have moved.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CaveFog.java`
Damp air deep in caves: where it begins, how thick by the biomes around the camera; written for near_air.comp and shade.comp (docs/plans/V2/fog.md).
<!-- auto -->
- L17 class `CaveFog` — Damp air deep in caves (docs/plans/V2/fog.md): it begins halfway between the land and the lava and gets thi...
- L30 `CaveFog()`
- L32 `on()`
- L35 `damp(name, temperature, rains)` — How damp the caves of a biome are, 1: common.
- L42 `has(name, parts)`
- L48 `begins(land, lava)` — Where it begins: halfway from the land down to the lava.
- L51 `prepare(x, y, z, b)` — Writes caveFog of farparams.glsl.
- L66 `ask(level, x, y, z)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CaveSpace.java`
Tiles of caves: slabs of open space a ray crosses in one step, and the lamps' light in a grid.
<!-- auto -->
- L6 class `CaveSpace` — What a tile of caves has in place of the table of highest blocks and of the lamps' light per column: open s...
- L15 `CaveSpace()`
- L18 `around(level)` — How many tiles to every side a tile's light depends on.
- L24 `slabs(run, start)` — For squares of 2, 4 ..
- L50 `both(a, n, b, m)` — What is open in both lists (pairs from below), left in a.
- L62 `keep(a, n, out, at)`
- L74 `even(v)`
- L76 `open(run, start)`
- L87 `isOpen(open, side, x, y, z)` — x, z in squares from the corner of the first of side x side tiles, y in blocks.
- L100 `light(lamps, open, level)` — The light at every place of the grid, colour (3 x 8 bits, the strongest 255) and strength (8 bits, as FarLa...
- L148 `seen(open, side, x, y, z, dx, dy, dz, d2, ...)` — One look a square or 16 blocks of height, without the ends: they lie in walls, floors and roofs.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ChunkAccelMath.java`
How chunk vertices are read as R16G16B16A16_SNORM ray geometry: transform scale/offset, shader decode vs structure decode.
<!-- auto -->
- L8 class `ChunkAccelMath` — How chunk vertices are read as ray tracing geometry without copying them (docs/plans/M2, G0).
- L12 `ChunkAccelMath()`
- L15 `vertexTransform()` — The row-major 3x4 geometry transform (VkTransformMatrixKHR): scale and offset on each axis.
- L20 `decode(s)` — What the vertex shader computes for a stored short.
- L25 `asDecode(s)` — What the acceleration structure computes: SNORM conversion, then the geometry transform.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CloudModel.java`
The air's conditions to the clouds' numbers: cover, base, thickness, shape, lean.
<!-- auto -->
- L9 class `CloudModel` — What clouds the air of a place makes (docs/plans/V2/clouds.md): how much of the sky, from which height to w...
- L24 `CloudModel()`
- L26 `blocks(metres)`
- L32 `cloud(v, from, out, to)`
- L70 `above(v, from, out, to)` — The middle layer (fields of small cells, closing to a sheet as the air gets damper: so a front comes) and t...
- L82 `smoothstep(a, b, x)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CloudNoise.java`
Flat noise of the cloud maps, and the strength that gives a cover.
<!-- auto -->
- L7 class `CloudNoise` — Where clouds stand: one flat picture of noise that repeats, small cells and large ones, made when the first...
- L14 record `Flat`
- L16 `CloudNoise()`
- L18 `make()`
- L37 `blend(a, b, w)` — a and b blended, w of b; the spread stays 1.
- L40 `cut(cover)` — The value above which this share of the sky lies (the normal distribution, after Winitzki).
- L48 `strength(noise, cover)` — What the shape table is asked with: 0.5 at the edge of a cloud's base.
- L50 `hash(x, y, seed)`
- L57 `layers(u, v, cells, layers, seed)`
- L63 `perlin(x, y, cells, seed)`
- L70 `slope(i, j, x, y, cells, seed)`
- L74 `fade(t)`
- L77 `heads(u, v, cells, seed)` — Round heads side by side, 1 in the middle of each, some small and some large.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CloudPass.java`
Records the clouds: maps, light, march, rebuild, laying over; clock, drift, parameters.
<!-- auto -->
- L24 class `CloudPass` — Clouds from the weather (docs/plans/V2/clouds.md).
- L45 record `Files`
- L72 `CloudPass()`
- L74 `tablesRan()`
- L75 `marchRan()`
- L76 `newRecord()`
- L77 `addTableMs(ms)`
- L78 `addMarchMs(march, lay)`
- L79 `tableMsPerFrame()`
- L80 `marchMsPerFrame()`
- L81 `layMsPerFrame()`
- L82 `resetStats()`
- L84 `lightView()` — What the shading and the haze read; before there are clouds #on keeps them from looking.
- L85 `picture()`
- L86 `soft()`
- L87 `repeating()`
- L88 `ready()`
- L91 `within(at, width)` — Where the eye is in a map of this width, 0 to 1.
- L94 `age(seconds, life)` — Which life began when: its age in seconds, and where in the noise it lies.
- L96 `share(seconds)` — Share of the second life: each is born and dies with none.
- L97 `born(seconds, life, axis)`
- L104 `slant(x, y, z)` — Toward the light: xz blocks a block up, w the length of the way a block up.
- L110 `turn(high)` — The sine of the sun's height at which the volume of light changes from sun to moon: when a cloud that high ...
- L114 `rise(from, to, x)`
- L116 `own(bySun, sunY, turn)` — How much of its light the clouds take by way of the volume.
- L118 `onLand(bySun, sunY, own)` — The same for the shadows of clouds on the land, which loses the sun earlier than they do.
- L121 `foot()` — The game's rain and snow end here, the foot of the clouds over the camera.
- L123 `closeBy()` — There may be clouds within the near grid's reach: then they are in it, and the march begins behind it (Near...
- L125 `near(y, from, to)` — Is a height that near to a layer?
- L127 `views()` — What near_air.comp reads of the clouds, in the order of its bindings.
- L129 `pushLight(push, at)` — As the march gets it: which light the volume is of, how much goes by it, over two heights of it or not.
- L130 `rainTop()`
- L135 `ground(x, z)` — The land's height under the camera; where nothing is loaded, the sea's.
- L140 `through(blocks, wet)` — What a closed layer lets through of all light: the rest goes back up.
- L153 `ahead()` — Clouds are first needed when the weather is known, or only when the player first comes up from deep below g...
- L158 `init()`
- L179 `read()`
- L186 `noise(cb, slot, outer)` — The noise alone, for smoke and lava: there may be no clouds here, or none wanted.
- L196 `barrier(cb, outer)`
- L202 `toGeneral(cb, outer, images)`
- L216 `bring(cb, slot, outer, f)`
- L243 `prepare(cb, slot, outer, params, x, y, z, air...)` — Before the haze: writes the clouds' part of the parameters, renews a part of the maps and of the light.
- L347 `pictureOf(cb, slot, outer)` — After the haze's tables, before the shading: a part of the picture of the whole sky, and its soft copy.
- L367 `carriesFog()` — The march runs, and the far fog is on its rays: air_lay leaves it alone.
- L370 `record(cb, slot, outer, g, colourView)` — After far land: the march, and its picture over the frame's.
- L426 `destroy(t)`
- L432 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CloudShapes.java`
Reads the table of cloud shapes (clouds/shape.png).
<!-- auto -->
- L12 class `CloudShapes` — The table of cloud shapes (the user's idea): a picture that says for every height how strong the map of clo...
- L20 `load(in)`
- L30 `index(x, h, i, l)`
- L33 `at(strength, height, instability, lid)` — As cloud.glsl reads it, all four 0 to 1: density, fray, billow.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/CoincidentQuads.java`
Moves layers of a mob drawn at the very same place apart, so rays always meet the last one drawn first.
<!-- auto -->
- L10 class `CoincidentQuads` — Takes layers of a mob apart that are drawn at the very same place.
- L20 `clear()` — Forgets the last frame's quads.
- L26 `part(at, quads)` — Looks at quads quads of EntityCapture's vertices from at on and moves those drawn on top of an earlier one.
- L34 `key(quad)` — The same for the same four corners in any order (a flat part is drawn from both sides), from their exact bits.
- L47 `count(key)` — How many quads with this key came before, this one then counted.
- L58 `slot(key)`
- L64 `grow()`
- L81 `lift(quad, by)` — Moves a quad along its face normal: the cross product of its diagonals, which points out of the side it is ...
- L97 `x(vertex, offset)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ComputeStage.java`
A full-screen compute pass of one sampled image in and one storage image out, one descriptor set per frame slot; the bilinear upscaler and the tonemap are two of these.
<!-- auto -->
- L18 class `ComputeStage` — A full-screen compute pass of one sampled image in and one storage image out (binding 0 and 1, both GENERAL...
- L23 `ComputeStage(shader, what)`
- L24 `ComputeStage(shader, what, pushBytes)`
- L28 `ComputeStage(shader, what, pushBytes, extraSampled)` — pushBytes > 0: the shader has a push constant block of that size, passed to record.
- L70 `record(cb, slot, stack, srcView, dstView, w, h)` — Binds src (sampled) and dst (stored), and dispatches over the destination size.
- L72 `record(cb, slot, stack, srcView, dstView, w,...)`
- L74 `record(cb, slot, stack, srcView, dstView, ex...)`
- L86 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/DenoisePass.java`
Chooses the denoiser (Off, Halcyon, FSR Ray Regeneration when it can run), falls back to ours, times it. `docs/plans/M5/denoiser.md`.
<!-- auto -->
- L12 class `DenoisePass` — Picks and runs the denoiser (docs/plans/M5/denoiser.md).
- L13 enum `Kind`
- L16 `Kind(label)`
- L18 `parse(s)`
- L24 `problem()` — Why this choice cannot be used, or null.
- L32 `create()`
- L46 `DenoisePass()`
- L49 `wanted(view)` — Only the shaded view is denoised; the reference and the debug views show what they always did.
- L51 `ranLastRecord()`
- L52 `newRecord()`
- L53 `addGpuMs(ms)`
- L54 `resetStats()`
- L55 `gpuMsPerFrame()`
- L57 `passStamps()` — Whether the denoiser in use wrote a timestamp after each of its passes.
- L58 `passMsPerFrame()`
- L59 `bytes()`
- L61 `record(cb, slot, stack, in)`
- L83 `reconstructionGuides()` — What Ray Reconstruction reads this frame, or null when another denoiser did the work.
- L86 `close()` — Frees the denoiser in use (switched, turned off or shut down).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Denoiser.java`
The interface every denoiser implements, with its inputs (signals, guides, camera). Add another one here and in `DenoisePass.Kind`.
<!-- auto -->
- L12 interface `Denoiser` — One way of turning the noisy per-lobe light of one sample per pixel into a clean picture (docs/plans/M5/den...
- L13 `name()`
- L16 `record(cb, slot, stack, in)` — Records the work.
- L19 `bytes()` — Video memory it holds.
- L22 `close()` — Frees everything; the device is idle or about to be destroyed.
- L25 record `Inputs` — signals: light by lobe with ray distances and lobe colours; guides: distance, normal, material, ids, motion.
- L31 record `Frame` — The camera of the frame.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/DlssFrameGen.java`
DLSS frame generation through Streamline: options, state, Reflex sleep and markers, the frame token, tags. Never run on an RTX card yet; `docs/plans/frame-generation.md`.
<!-- auto -->
- L21 class `DlssFrameGen` — DLSS frame generation through NVIDIA's Streamline (SlRuntime): docs/plans/frame-generation.md.
- L32 `DlssFrameGen()`
- L34 `problem()`
- L35 `failed()`
- L36 `attached()`
- L37 `generating()`
- L39 `highestMultiplier()` — The highest multiplier this card offers; 2 until it is known.
- L41 `fail(what)`
- L46 — the swapchain: loaded before it is made, unloaded before the next one that does not want it (SwapChain destroys the old one first, FrameGen.changesHands)
- L48 `beforeCreate()`
- L63 `functions()`
- L70 `learn()` — What the card offers, for the setting, before frame generation was ever on.
- L78 `created(result, imageFormat)`
- L93 `beforeDestroy()`
- L106 — Reflex and the frame's token; also while frame generation is off, as long as Reflex's file is loaded
- L112 `token()` — The running frame's token, or 0 when nobody paces the frames: the upscaler then takes its own.
- L113 `number()`
- L115 `marker(which)`
- L120 `pacing()`
- L127 `nextFrame()` — After a frame was shown and before the mouse is read for the next: the next one's token, and Reflex holds t...
- L139 `renderStarts()` — Commands are recorded from here on.
- L149 `presentStarts()` — The frame's commands are with the card, its picture goes next.
- L157 `presentEnds()`
- L168 `describe(status)`
- L173 — a frame's input
- L181 `shown()` — Pictures put on the screen while it was attached, real and generated.
- L184 `prepare(cb, stack, in, on)` — The frame's depth and motion, after the upscaler; on: no menu is open.
- L206 `keepPicture(cb, stack, swap)` — Copies the picture before the interface is drawn into it.
- L218 `decide(stack)` — On or off and how many, for the present that follows.
- L225 `options(stack, on, n, flagsWhenOff)`
- L237 `state(stack)` — Asks how it goes: counts the pictures shown since the last time, returns its status (0: fine).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/DlssUpscaler.java`
DLSS 4.5 as an upscaler, with or without Ray Reconstruction; errors fall back to Bilinear.
<!-- auto -->
- L18 class `DlssUpscaler` — DLSS Super Resolution, and Ray Reconstruction when DenoisePass has it chosen, through NVIDIA's Streamline (...
- L33 `name()`
- L34 `needsMotionAndDepth()`
- L37 `jitterPhases(renderWidth, displayWidth)` — NVIDIA's rule is FSR's: 8 x (display / render)^2 phases.
- L42 `mode(q)`
- L46 `viewport(stack)`
- L48 `options(stack, viewport, in)`
- L54 `optionsRr(stack, viewport, in)`
- L63 `constants(c, in)`
- L89 `frame(stack, viewport, in)` — This frame's token, with its camera data given to Streamline: once a frame, by the upscaler or by frame gen...
- L101 `tag(stack, tags, i, type, image, view, fo...)` — Writes tag i: a whole image in GENERAL layout.
- L109 `record(cb, slot, stack, in)`
- L143 `close()` — The device is idle or about to be destroyed.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/EarthPass.java`
The End's fixed sky: low sun, moon, and the planet below, lit once into one picture in all sizes.
<!-- auto -->
- L27 class `EarthPass` — The End's sky (docs/plans/V2/nether.md): all of it stands still.
- L56 `EarthPass()`
- L58 `shown()`
- L59 `view()`
- L60 `sampler()`
- L62 `strength()` — Comes up within a second and a half.
- L67 `towards(out, up, west)`
- L73 `sky(a)` — Sun, moon and stars over the End.
- L85 `wanted()`
- L91 `source()`
- L103 `record(cb, slot, stack, level, space)` — Every frame, in every world: outside the End it only sees to it that the picture is made in time.
- L150 `seed(level)` — Only for a planet nobody knows.
- L155 `begin(cb, slot, stack, g)`
- L192 `sizes(cb, outer)`
- L209 `step(cb, outer, from, wrote, to, reads)`
- L215 `image(size, sizes, format, usage)`
- L233 `drop(t)`
- L240 `give()` — What only the painting needed.
- L247 `drop()` — Out of the End: its 50 MB go.
- L259 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/EntityCapture.java`
Entities, block entities and the held item as ray tracing geometry: draw-time capture, end-of-frame build/refit per frame slot, memory and statistics.
<!-- auto -->
- L50 class `EntityCapture` — Entities, block entities and the held item as ray tracing geometry (docs/plans/M2, 2.5).
- L71 class `Stats` — Counters for the bench report.
- L84 class `Buf` — One kind's buffers for one frame slot.
- L101 record `Draw` — One captured mesh: what it was drawn with and where its vertices are in the arena.
- L119 `EntityCapture()`
- L126 `get()`
- L128 `stats()`
- L130 `setPhase(phase)`
- L134 `phase()`
- L136 `inWorld()`
- L138 `member(id)`
- L141 `offView(on)` — While on, meshes are taken for the rays only: #captureOnly takes them before the draw.
- L144 `captureOnly(mesh)` — True when the mesh was one for the rays only (taken and freed): the draw must not happen.
- L153 `beginFrame()` — Start of a frame: forget last frame's capture.
- L176 `capture(mesh)` — Called by the draw hook with the mesh about to be drawn (render thread).
- L184 `particles(mesh)` — Particles, which the raster draws itself up to the first water: what the rays see of them through its surfa...
- L188 `captureImpl(mesh, particle)`
- L297 `inward(v, opposite)` — 16 bits, rounded towards the opposite corner and one step further: rounded outwards, an edge shows texels o...
- L303 `glow(block, format)` — How much a vertex glows, from its block light: fully bright (15) is only ever asked for, other levels come ...
- L308 `textureNumber(image, map)` — The number of a texture in this frame's list (from 1); 0 when there is none or the list is full.
- L318 `writeTextures(w, set, binding, stack)` — This frame's texture list as descriptors for binding binding of a compute pass; unused places hold plain wh...
- L332 `follow(d)` — Finds last frame's vertices of a mesh, for motion vectors.
- L348 `link(now, was, quad, prevQuad, prevStart)`
- L358 `note(why)`
- L364 — build (end of frame)
- L367 `recordLate(cb, slot)` — Uploads the capture into the slot and records the builds.
- L456 `ensure(b, n)` — (Re)allocates a kind's buffers for n vertices; a regrowth frees the old ones (this slot's last use has fini...
- L500 `free(b)`
- L511 `bytes()` — Video memory held by the entity buffers, structures and scratch (all slots, bytes).
- L519 `resetStats()`
- L528 `close()`
- L544 — AccelSource
- L545 — history for motion vectors (M4 4.3b, docs/plans/M4/motion.md)
- L551 `historyAddress(kind)` — Device address of last frame's vertices of a kind (allocated on first use; positions relative to last frame...
- L563 `historyMatches()` — Bit k set when last frame's vertices of kind k are there (each vertex names its own, #follow).
- L573 `prevCount(kind)`
- L580 `recordHistory(cb, stack)` — After the pass that reads the history: keeps this frame's vertices for the next one.
- L600 `name()`
- L603 `dynamic()`
- L606 `collect(out, rx, ry, rz)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/EntryPlaces.java`
Where each chunk instance's geometry entries stand in the shading table: they keep their place, so only what changed is written (`SceneAccel`).
<!-- auto -->
- L10 class `EntryPlaces` — Where the geometry entries of each chunk instance stand in the shading table (SceneAccel).
- L15 `at(instance)`
- L17 `top()` — No entry stands at this place or behind it.
- L19 `lay(all)`
- L35 `give(i, g)`
- L41 `size(in)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ExposurePass.java`
Automatic exposure on the GPU: histogram, smoothing, the two 1x1 exposure images (docs/plans/M4/exposure.md).
<!-- auto -->
- L23 class `ExposurePass` — Automatic exposure on the GPU (docs/plans/M4/exposure.md): histogram of the linear HDR frame, smoothed expo...
- L40 `ExposurePass()`
- L100 `view()` — The 1x1 image the tone mapper reads (GENERAL layout).
- L102 `fsrImage()` — The 1x1 image FSR 4.1 reads (GENERAL layout).
- L106 `darkAdapted()` — 0 to 1: how far the eye is used to the dark (a frame or two old).
- L114 `stats()` — The exposure, the scene's mean luminance, how far the eye is used to the dark and log2 of the plain mean, a...
- L120 `exposure()` — The exposure in use (a frame or two old).
- L129 `openSky()` — Does the sky reach the camera?
- L138 `record(cb, slot, stack, srcView, w, h, dt, r...)` — Measures srcView (linear HDR, GENERAL, w x h) and updates the exposure images.
- L179 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FakeFarSource.java`
Test-only far tile (one flat square, own BLAS, mask FAR) proving the scene accepts any source.
<!-- auto -->
- L21 class `FakeFarSource` — A fake far tile (test only): one flat square of two triangles built from plain float vertices, to prove the...
- L26 `FakeFarSource(x0, y, z0, size)`
- L34 `covers(wx, wz)`
- L38 `height()`
- L40 `build()`
- L93 `name()`
- L96 `collect(out, rx, ry, rz)`
- L102 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarColours.java`
One colour a block for far land: mean of its top texture times its own tint, and whether it is water, glows, is leaves or grass.
<!-- auto -->
- L37 class `FarColours` — The colours of far land: the mean of the textures on a block's top and sides, with the biome's tint, as sRG...
- L43 record `Block_` — tint: 0 none, 1 grass, 2 foliage, 3 water; plant: FarWorld.plant, for what has a tint.
- L46 record `Face` — A side of a block in linear light: what keeps its colour, what the biome's tint is multiplied with, and its...
- L49 `fixed(t)` — A tint that is the same everywhere.
- L52 `colour(t)`
- L58 record `Skin` — A picture in the atlas: corner and size in texels (x, y << 16), mean colour of what is not a hole, how much...
- L59 `word()`
- L65 record `Key` — By plant, too: a pine and an oak of the same green part in autumn.
- L76 `bare(state, tints)`
- L84 `plant(state)`
- L85 `plantOf(id)`
- L95 `under(state, plant, tints)`
- L103 `clear(colour)`
- L105 `roofed()`
- L106 `lamp(colour)`
- L109 `count()`
- L110 `plants(from, to)`
- L111 `range(from, to)`
- L112 `faces(from, to)`
- L114 `colour(state, tints)`
- L121 `number(c, plant, lamp)` — The same colour on all sides, no picture.
- L123 `number(k, lamp)`
- L128 `add(k, lamp)`
- L149 `getBlockTint(pos, r)`
- L152 `getShade(d, shade)`
- L153 `getLightEngine()`
- L154 `getBlockEntity(pos)`
- L155 `getBlockState(pos)`
- L156 `getFluidState(pos)`
- L157 `getHeight()`
- L158 `getMinBuildHeight()`
- L161 `look(id)`
- L192 `quads(model, s, d)`
- L198 `face(quads, otherwise, leaves)` — The colour of the first picture on a side of a block; a tinted one over it (grass hanging over the edge) co...
- L210 `skin(sprite)`
- L213 `skinOf(sprite)` — Mean colour in linear light of what is not a hole, and how much that is.
- L226 `through(plant, c)` — An autumn colour as it looks on a texture that is not grey (c: its mean in linear light): loaded leaves are...
- L235 `linear(code)`
- L240 `code(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarLamps.java`
Light of glowing blocks on the far columns around them: worked out per tile on its own thread, two words a column, for the 255 nearest lit tiles.
<!-- auto -->
- L7 class `FarLamps` — What the lamps of far land throw on the columns around them, worked out once per tile and kept for each col...
- L12 `FarLamps()`
- L15 `place(x, z, y)` — A lamp is two ints: column (6 + 6 bits), height above the floor (12); its colour and level as FarLayout.Loo...
- L18 `reach(level, roofed)` — In a world without a sky lamps are all the light there is: seas of lava are to reach the walls around them.
- L20 `light(around, level)`
- L27 `light(around, level, roofed)` — @param around the lamps of the tile and its neighbours, 3 x 3, the tile itself in the middle; null where th...
- L50 `add(sum, lamps, l, x, z, reach, power)`
- L68 `together(lamps)` — x, z, height, red, green, blue of each.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarLand.java`
Far land's tiles on the card: which are wanted, uploads per frame, the table the shader finds them by, changing over between views.
<!-- auto -->
- L30 class `FarLand` — The far land on the graphics card: asks Farfield for the tiles around the camera, uploads what arrives, and...
- L33 `get()`
- L35 `outdated()` — The settings ask for something else than what is there.
- L43 `here(level)` — Of the world (dimension) one is in.
- L44 `latitude(z)`
- L45 `planetRadius()`
- L47 — sizes
- L64 class `Tile`
- L73 `Tile(p)`
- L76 record `Arrived` — A tile, or only the word that a place's tile lacks nothing (layout null).
- L81 record `Lit`
- L123 — memory on the card: {buffer, allocation, pointer}, addresses
- L126 record `Old`
- L130 — what the bench asks
- L136 `update(cb, slot, stack, x, y, z, structures)` — Once per frame before the far pass: true when there is land to draw.
- L152 `follow(below, (int)`
- L180 — seasons
- L182 record `Season`
- L190 `seasons(cb, now, sea)` — Every two seconds, and at once for another view: a few ms on the lamps' thread, and an upload only if somet...
- L213 `words(cb, to, at, words)` — At most 16,384.
- L220 — which tiles
- L222 `deep(level, x, y, z)` — ---- which tiles The big caves begin 40 blocks under the ground: they are asked for a little before.
- L229 `follow(turned, x, z)`
- L264 `same(at, x, z)`
- L270 `show()` — Draw the wanted view from now on.
- L277 `drop()`
- L286 `release(t)`
- L296 `settle()` — Is everything asked for there?
- L301 `settled()`
- L303 — uploads
- L304 `take(cb, slot, stack)` — ---- uploads
- L367 — light of lamps
- L368 `lampsChanged(t, lamps)` — ---- light of lamps
- L385 `beside(t, i)`
- L386 `beside(t, x, z)`
- L389 `lamps(cb, slot, stack)` — Asks for the light of tiles whose lamps, or whose neighbours' lamps, are new, and uploads what is ready.
- L431 `copy(cb, outer, from, at, words, to, toAt)`
- L442 `share(runs)` — Of what 1600 tiles need.
- L444 `prepare(need)`
- L451 `grow(cb, outer, need)` — False: the bigger buffer is not there yet.
- L470 `views()` — Changes with everything that is drawn.
- L471 `complete()`
- L473 `rebuildTable()`
- L482 `enter(t)` — A tile that is drawn takes its place in the table.
- L490 `rebuildHeights()` — Highest blocks of tiles, with the finer ones that lie on them, and of 2 x 2 of them.
- L510 `measure()`
- L529 — the pass's parameters
- L531 `put(b, x, z)` — ---- the pass's parameters Writes the part of FarParams (farwalk.glsl) after the camera, from level on.
- L548 `levels()`
- L549 `haze()`
- L550 `wide()`
- L551 `reach()`
- L552 `highest()`
- L553 `floor()`
- L555 `report()`
- L567 `resetStats()`
- L569 `bytes()`
- L573 — life
- L575 `onCard(bytes)`
- L577 `create()`
- L593 `clearTile0(cb)` — Tile 0 has no blocks: rays pass wherever no tile is loaded.
- L601 `forget()` — Everything goes: another world, or the textures changed.
- L623 `texturesChanged()`
- L625 `begin(cb, stack)`
- L629 `end(cb, stack)`
- L633 `barrier(cb, outer, from, fromAccess, to, toAc...)`
- L639 `free(b)`
- L642 `close()` — No frame may be using it any more.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarLayout.java`
One far tile as arrays for farwalk.glsl; layers nobody can see are left out.
<!-- auto -->
- L11 class `FarLayout` — A far tile as farwalk.glsl reads it.
- L17 interface `Look` — Which colour a block with these tints (grass, foliage, water) has: a number above 0, below 2^16.
- L20 `plant(state)` — A plant on the ground: 0 it is none, 1 it stands up, 2 it lies flat.
- L22 `under(state, plant, tints)` — The colour of a block with such a plant on it, as it looks from afar.
- L24 `bare(state, tints)` — The colour of a block of land whose plants are known: bare, not covered by guesswork.
- L26 `clear(colour)` — Water: what lies under it is seen.
- L28 `lamp(colour)` — The light it throws: colour (linear, 3 x 8 bits), light level in the highest byte.
- L30 `roofed()` — A world without a sky: everything hangs under a roof, so a lamp counts wherever there is air above or below...
- L49 class `Room` — Working room of a thread that makes tiles.
- L56 `FarLayout(f, floor, look)` — @param floor world height of the lowest block
- L137 `higher(a, b)` — The heights of two places as one: the higher land, and how far the plants of both reach above it.
- L146 `shade(ground, cx, cz, run, k, first, end)` — How much of the sky the columns two and five to each side hide from a run, 0 to 14: little on open land, ne...
- L165 `covered(run, k, first)`
- L171 `lower(run, start, c, top)` — Is column c no higher than a run's top?
- L173 `morton(x, z)`
- L175 `spread(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarPass.java`
The far land pass (after the denoiser, before the upscaler) and its parameters; does nothing without the Farfield mod.
<!-- auto -->
- L26 class `FarPass` — Draws far land behind the loaded chunks (docs/plans/M7/far-land.md): after the denoiser, before the upscale...
- L29 `latitude(z)`
- L30 `planetRadius()`
- L67 `FarPass()`
- L69 `ranLastRecord()`
- L70 `newRecord()`
- L72 `inShading()` — The shading may look at far land: compiled in (FARLAND in shade.comp) from the start, so nothing has to be ...
- L74 `paramsAddress(slot)` — Where the shading finds the parameters, 0 before #prepare had anything.
- L75 `airView()`
- L76 `roundView()`
- L77 `hazeSunView()`
- L78 `sunView()`
- L79 `addGpuMs(ms)`
- L80 `gpuMsPerFrame()`
- L81 `gpuMsMax()`
- L82 `addTableMs(ms)`
- L83 `tableMsPerFrame()`
- L84 `resetStats()`
- L85 `settled()`
- L87 `init()`
- L111 `regrid()` — Another haze quality: the grid anew.
- L123 `table(w, h, format)`
- L125 `table(w, h, layers, format)` — {image, allocation, view}; with more than one layer a 3D image.
- L127 `sheets(w, h, layers, format)` — Flat layers beside each other, not a volume: nothing is filtered between them, which costs half.
- L128 `table(w, h, layers, format, flat)`
- L149 `prepare(cb, slot, outer, g, invViewProj, prev...)` — Before the shading: new tiles, the parameters, the tables of the air and of the sun behind far land.
- L264 `airBefore()` — Far land is ready, and the haze before it is not only that of a cave deep below ground.
- L266 `ready()` — Far land's numbers are written, so the air close by can be worked out, whatever is in it.
- L268 `smoky()` — There is smoke in the air here (Smoke.java).
- L269 `weatherView(i)`
- L271 `nearAir(slot, near, clouds, eyeInScene)` — What the air close by needs that is only known once the lamps are: fogWaves.zw and held (farparams.glsl).
- L278 `cloudLight()`
- L280 `shadows(cb, slot, stack, every, turn)`
- L286 `besideShading(cb, slot, outer)` — A quarter of the sun's table, beside the shading that reads it: a spot is a frame old or new, both are right.
- L294 `record(cb, slot, outer, g, colourView, signals)` — Far land behind the loaded chunks, after the denoiser.
- L338 `noSheets(cb, stack)` — Where a shader wants sheets and there are none.
- L343 `drop(t)`
- L349 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarQuality.java`
The player's choices for far land (distance, detail, caverns, threads) and the layout of tiles they give.
<!-- auto -->
- L11 class `FarQuality` — The player's choices for far land (docs/plans/M7/far-settings.md).
- L13 enum `Detail` — How far the full detail goes; it halves each time the distance doubles.
- L15 `AUTO(0)` — By the card's memory.
- L17 `LOW(4)` — 256 blocks.
- L19 `HIGH(8)` — 512 blocks.
- L26 `Detail(half)`
- L29 `parse(s)` — The name in any case; anything else gives the default.
- L56 `FarQuality()`
- L59 `distance(chunks)` — The nearest offered distance that is not farther; the nearest one for anything between it and off.
- L66 `textures(times)`
- L67 `halved(n)`
- L69 `textureLens(renderDistance)` — For farparams.glsl's lens.w: blocks from the eye to where the textures end, as the fraction the resolution.
- L71 `ahead(when)`
- L72 `threads(n)`
- L75 `detail()` — What is drawn: AUTO decided.
- L77 `automatic(bytes)`
- L79 `cardBytes()`
- L89 `levels(half, chunks)` — Squares of tiles for a distance: the first reaches 64 * half blocks, every further one twice as far.
- L96 `caveLevels(half)` — Squares with caves under them: 2048 blocks, with LOW 1024.
- L99 `problem()` — Why far land cannot be shown, or null.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FarSeasons.java`
The grid of what the season does to plants of far land, as the shader reads it.
<!-- auto -->
- L12 class `FarSeasons` — What the season does to plants of far land: a grid of 64 x 64 points over the whole view and 8 heights, ask...
- L13 `FarSeasons()`
- L21 `grid(world, x0, z0, step, y0, yStep)` — Words for the card: 1 (0: no seasons), corner x, z, blocks between points, lowest height, blocks between he...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FfxFrameGen.java`
AMD's frame generation (3.1, ML): queues, presenter in the swapchain's place, generator, per-frame configure and prepare, callback: summary.
<!-- auto -->
- L30 class `FfxFrameGen` — AMD's frame generation, 3.1 and the ML one, through the player's runtime (FfxRuntime): docs/plans/frame-gen...
- L39 — queues, chosen before the device is made
- L44 `hasQueues()`
- L47 `chooseQueues(device, surface, graphics, families, ...)` — Adds to more how many more queues each of families should be made with.
- L72 `index(families, family)`
- L74 `take(families, left, more, wishes)`
- L81 `queue(q)`
- L89 — what this card can run
- L94 `problem(ml)` — Why this version cannot run here, or null.
- L102 `listProviders()`
- L125 `backend(stack)` — ffxCreateBackendVKDesc: the device, the card, and how to find Vulkan's functions.
- L130 — the presenter in the swapchain's place
- L137 `failed()`
- L138 `attached()`
- L139 `attachedKind()`
- L140 `fail(what)`
- L146 `create(device, info, out)` — Makes AMD's presenter for this surface when frames are to be generated.
- L182 `destroy(device, chain)`
- L194 `images(device, chain, count, images)`
- L195 `acquire(device, chain, timeout, semaphore, fe...)`
- L197 `present(queue, info)`
- L204 `drain()` — Lets AMD's thread show what it holds, so that nobody else uses a queue while we wait for the device.
- L211 `shown()` — Pictures put on the screen by the presenter since the game started, real and generated.
- L213 — the generator
- L221 `generating()`
- L222 `memoryMB()`
- L225 class `Generate` — AMD's presenter wants a frame between the last two: ffxReturnCode_t (ffxDispatchDescFrameGeneration*, void*).
- L227 `Generate()`
- L228 `getCallInterface()`
- L229 `address()`
- L230 `callback(ret, args)`
- L243 `createGenerator(stack, rw, rh, dw, dh)`
- L272 `destroyGenerator()`
- L284 `resource(b, off, image, fmt, w, h)`
- L289 `configure(stack, on)`
- L300 `prepare(cb, stack, in, on)` — One real frame's depth and motion, at render size; into its command buffer, after the upscaler.
- L329 `keepPicture(cb, stack, swap)` — Copies the picture before the interface is drawn into it.
- L336 `beforePresent()` — Without this frame's depth, motion and picture (a menu, the title screen, a loading screen) nothing is gene...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FfxRuntime.java`
Loads AMD's FidelityFX runtime from files the player supplies (never shipped) and calls its five exported C functions.
<!-- auto -->
- L17 class `FfxRuntime` — AMD's FidelityFX runtime, loaded from files the PLAYER supplies (docs/plans/M4/upscaler.md): Halcyon ships,...
- L32 `FfxRuntime()`
- L34 `searchDirs()`
- L41 `hint()` — Where the files should go, for the tooltip.
- L43 `frameGenHint()`
- L46 `frameGenFiles()` — Whether all files for frame generation lie there; asked before the device is made, which then gets queues f...
- L50 `frameGenLoaded()`
- L52 `problem()`
- L53 `loadedFrom()`
- L56 `load()` — Loads the runtime once; false (with #problem()) when the files are missing or do not load.
- L86 `createContext(ctxSlot, desc)`
- L87 `destroyContext(ctxSlot)`
- L88 `query(ctxSlotOrNull, desc)`
- L89 `configure(ctxSlot, desc)`
- L90 `dispatch(ctxSlot, desc)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FinalImage.java`
Traces and shows the picture between the world and the interface, writes its depth, draws what the rays leave out.
<!-- auto -->
- L28 class `FinalImage` — Makes the ray traced picture the game's own (docs/plans/M5/final-image.md): traced as soon as the world and...
- L41 `FinalImage()`
- L44 `worldBegins()` — A world render starts.
- L51 `sky(on)` — The game draws its sky or its clouds: ours are in the picture already.
- L54 `taken(mesh)` — True when the raster must not draw this mesh: the rays have it, or it waits for the picture to be drawn over.
- L77 `afterWorld()` — The world and the hand are drawn, the interface is not yet.
- L102 `beforeInterface()` — Frame generation wants the picture without hotbar and chat, which a generated frame must not bend.
- L111 `over(cb, r, swap, particles)`
- L122 `target(cb, r, swap)` — The game draws into its picture again.
- L132 `ranThisFrame()` — At the end of the frame: whether the rays have run already.
- L138 — the picture's depth into the game's depth buffer
- L140 `init()`
- L184 `depth(cb, frame, swap, stack, front)` — front: water and the like count where their surface is, not what is behind them.
- L239 `shutdown()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Foam.java`
Clock, drift and boat speeds the foam history needs each frame; decides when the history starts anew.
<!-- auto -->
- L9 class `Foam` — Where the foam of the last frame lies in the squares of this one (docs/plans/V2/water.md, "Foam and spray";...
- L17 `dt()` — Seconds between the last two frames, 0 when time stands still or has jumped.
- L18 `forget()`
- L21 `first(eye, drift, step, points)` — The point of a square its first one is, counted from where the foam was when it began to drift.
- L22 `tile(v)`
- L24 `put(b, x, z, now, steps, spacing, points,...)`
- L26 `put(b, x, z, now, steps, spacing, points,...)` — make: the maps are made anew this frame, from square first on; else the time that goes by counts when they ...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FogMap.java`
Map of where fog lies around the camera; runs fog_ground.comp and fog_map.comp, writes fogAt and fogWaves.
<!-- auto -->
- L14 class `FogMap` — Where fog lies, 256 x 256 places of 32 blocks around the camera, fixed to the world (docs/plans/V2/fog.md):...
- L26 `FogMap()`
- L29 `on()` — There is fog in reach, and the player wants to see it.
- L31 `view()` — In a world of smoke the map of its lava: the shaders read either at the same place.
- L32 `sampler()`
- L35 `prepare(cb, slot, outer, params, x, z, air, u...)` — Writes fogAt and fogWaves of farparams.glsl; under: no fog here whatever the weather (deep below ground, no...
- L65 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FogModel.java`
Weather to amounts of fog: hollows (valley) and open water (steam).
<!-- auto -->
- L6 class `FogModel` — How much fog the air of a place can make (docs/plans/V2/fog.md); where in the land it lies is worked out on...
- L10 `FogModel()`
- L13 `valley(v, from)` — In hollows, 0 to 1: the air that cooled at the ground and ran down there is colder than its dew point.
- L19 `forest(v, from)` — Between trees, 0 to 1: what they breathe out hangs there on still evenings and mornings, in warm damp lands...
- L24 `steam(v, from)` — Over open water, 0 to 1: it steams into air much colder than itself, until the wind carries that off.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FoliageSway.java`
Moving copies of foliage structures near the camera: compute writes positions, structures are refitted each frame (docs/plans/M4/foliage.md).
<!-- auto -->
- L27 class `FoliageSway` — Moving foliage in the traced scene (docs/plans/M4/foliage.md).
- L29 record `Range` — One vertex range of a structure: area and first vertex in the raster buffer, vertex count, section offset i...
- L32 record `Source` — A still foliage structure the scheduler offers: its ranges, origin and section bounds.
- L34 class `Moving`
- L57 `addressFor(geom)` — The moving structure's address for this content, or 0 to use the still one.
- L63 `consumeMembership()` — True once when the set of moving structures changed (the top level's instance list must be rewritten).
- L70 `moved()` — True when this frame's builds changed geometry under the top level (it must be refitted).
- L73 `report()` — For the bench: moving structures, their triangles, their memory.
- L82 `record(cb, sources, camX, camY, camZ, indexA...)`
- L130 `barrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT)` — the previous frame's builds read the moved vertices, its rays the structures: finish those first
- L151 `barrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_...)`
- L190 `out(c, min, max)` — How far the camera is outside [min, max] on one axis.
- L192 `barrier(cb, srcStage, srcAccess, dstStage, ds...)`
- L199 `geometry(m, indexAddress, indexType)`
- L216 `create(s, indexAddress, indexType)`
- L266 `init()`
- L286 `destroy(m)`
- L295 `close()` — Call with the device idle.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FrameCamera.java`
View and projection matrices and camera position of this and the previous frame, captured at the start of renderLevel (2.6).
<!-- auto -->
- L12 class `FrameCamera` — The world camera of the frame being drawn, as the raster pass uses it (docs/plans/M2, 2.6): the view matrix...
- L19 `FrameCamera()`
- L22 `capture(camera, viewMatrix, projMatrix)` — Called at the start of each world render.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FrameGen.java`
the frame generation setting, what the renderer calls each frame, real and shown frame counts for F3 and the bench: summary.
<!-- auto -->
- L12 class `FrameGen` — Frame generation: pictures made between the real ones (docs/plans/frame-generation.md).
- L13 enum `Kind`
- L16 `Kind(label)`
- L17 `parse(s)`
- L22 `amd()`
- L25 `problem()` — Why this choice cannot be used, or null.
- L46 `FrameGen()`
- L49 `hint()` — Where the player puts the file (for the tooltip).
- L52 `wanted()` — The choice, when it can run here; asked every frame, so the answer is kept.
- L64 `on()` — True while the frames' depth and motion are wanted.
- L67 `attached()` — Whose presenter the swapchain has now.
- L70 `target()` — What the next swapchain should be made for: the choice, unless it broke.
- L76 `changesHands()` — The old swapchain must be gone before the new one is made: a presenter is there, or comes.
- L79 `needsVsyncOff()` — DLSS frame generation cannot wait for the screen under Vulkan.
- L81 `generating()`
- L82 `shown()`
- L85 `swapchainIsWrong()` — Before a frame: whether the swapchain is not the one the setting asks for, so it must be made again.
- L88 `frame(cb, stack, in)` — After the upscaler, with what it was given.
- L96 `withoutInterface(cb, stack)` — The world and the hand are in the picture, the interface is not.
- L103 `beforePresent()` — Right before the finished frame is handed over.
- L118 `afterPresent()`
- L121 `debugLine()` — The F3 line, or null while it is off.
- L129 `report()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FrameGenDump.java`
dev: generated frames as pictures: summary.
<!-- auto -->
- L20 class `FrameGenDump` — Dev: -Dhalcyon.frameGen.dump=&lt;folder&gt; writes some generated frames and the real one after each as pic...
- L27 `FrameGenDump()`
- L29 `ask(prefix)`
- L32 `record(params, width, height)` — Inside AMD's callback: the two pictures into memory, in the command buffer AMD gave us (params: ffxDispatch...
- L48 `copy(cb, stack, image, layout, slot, all, any)`
- L58 `save()` — Writes what was taken; on the render thread, outside AMD's callback.
- L73 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FramePicture.java`
The picture before the interface, copied from the swapchain for AMD's and NVIDIA's frame generation.
<!-- auto -->
- L17 class `FramePicture` — The frame's picture as it is before the interface is drawn into it, for frame generation (FfxFrameGen, Dlss...
- L23 `FramePicture(stack, w, h, format)`
- L38 `copy(cb, stack, swap)` — Copies the swapchain's picture as it is now.
- L50 `barrier(cb, stack, image, from, to, srcStage,...)`
- L58 `close()` — The card must be done with it.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/FsrUpscaler.java`
FSR through the FidelityFX runtime as an Upscaler: context per size, SDK struct layouts by hand, provider by name (3.1 or 4.x).
<!-- auto -->
- L18 class `FsrUpscaler` — FSR through AMD's runtime (FfxRuntime), as an Upscaler.
- L29 `givesExposure()`
- L30 `flags()`
- L45 `FsrUpscaler(ml)`
- L47 `name()`
- L48 `needsMotionAndDepth()`
- L51 `jitterPhases(renderWidth, displayWidth)` — FSR's rule (the runtime has a query for it too): 8 x (display / render)^2 phases.
- L57 `pickProvider(stack, deviceContext)` — The provider ids and names the runtime offers for the upscaler; logged once.
- L85 `probe(ml)` — Whether this runtime and card can make a context for the provider: creates and destroys a small one, once.
- L100 `createContext(stack, rw, rh, dw, dh)`
- L129 `destroyContext()`
- L138 `resource(b, off, image, format, w, h, state)`
- L145 `record(cb, slot, stack, in)`
- L150 `resource(d, 24, in.colorImage()`
- L151 `resource(d, 72, in.depthImage()`
- L152 `resource(d, 120, in.motionImage()`
- L155 `resource(d, 312, in.outImage()` — reactive (216), transparencyAndComposition (264): left empty
- L167 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/GBuffer.java`
The G-buffer images (layout, formats, kinds) and the raster depth copy; one place that lists them (2.6, docs/plans/M2/gbuffer.md).
<!-- auto -->
- L22 class `GBuffer` — The G-buffer targets: the single source of the layout (docs/plans/M2/design.md, "G-buffer"; docs/files in d...
- L48 `GBuffer(width, height, depthFormat)`
- L50 `GBuffer(width, height, depthFormat, displayWi...)`
- L99 `bytes()` — Video memory of all targets, bytes.
- L102 `recordInit(cb)` — Moves every image from UNDEFINED to GENERAL, once.
- L118 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/GlassNear.java`
Which loaded sections hold glass, so that the glass passes run only where there is some.
<!-- auto -->
- L11 class `GlassNear` — Which of the loaded sections hold plain or stained glass: without any, the first rays need not know how to ...
- L16 `GlassNear()`
- L19 `built(at, glass)` — A section was built; of the threads that build them.
- L25 `any()` — Once a frame.
- L34 `far(mc, key)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/GlassPass.java`
Lays the light of clear glass (glass_lay.comp) over the finished picture behind it.
<!-- auto -->
- L8 class `GlassPass` — Bends the view through plain glass and lays its tint and what it mirrors over the picture of what is behind...
- L12 `GlassPass()`
- L15 `on(view)` — Whether the first rays may go through glass: only when this pass will lay it over the picture.
- L17 `record(cb, slot, outer, g, colourView, mirro...)`
- L36 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/GroundMap.java`
Ground height per column around the camera, uploaded for the shading pass: a ray that ends below ground brings no sky light (M5 repairs, R2).
<!-- auto -->
- L21 class `GroundMap` — The height of the ground (highest solid block, CaveCut#ground) of every column around the camera, for the s...
- L35 `GroundMap()`
- L37 `buffer()`
- L48 `waterAddress()` — Where a shader finds the water of the columns (waterWord).
- L51 `reach(renderDistance)` — Blocks from the camera's chunk within which heights can be asked for.
- L54 `update(level, renderDistance, camX, camZ)` — Once per frame, render thread.
- L74 `forget(chunkX, chunkZ)` — A block changed there: measured again when it is next looked at.
- L77 `arrived(level, chunkX, chunkZ)` — A chunk has just arrived: its water at once, before its first mesh is lit.
- L89 `slot(chunkX, chunkZ)`
- L92 `offset(x, z)` — Byte offset of a column's number; shade.comp's openSky reads the same place.
- L94 `write(chunkX, chunkZ, chunk)`
- L103 `water(chunkX, chunkZ, chunk)`
- L112 `clear()`
- L119 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/HalcyonDenoiser.java`
Our denoiser: histories, temporal pass, five filter passes, the UBO. `docs/plans/M5/denoiser.md`.
<!-- auto -->
- L24 class `HalcyonDenoiser` — Halcyon's own denoiser (docs/plans/M5/denoiser.md): plain Vulkan compute, any GPU.
- L46 `HalcyonDenoiser()`
- L55 `name()`
- L57 `bytes()`
- L63 `ensure(w, h)`
- L79 `basis(viewProj, invViewProj, eye, w, h, jx,...)` — {a, b, c} (4 floats each) so that eye + (a + b x + c y) z is the camera-relative position seen by pixel (x,...
- L94 `record(cb, slot, stack, in)`
- L138 `view(push)`
- L144 `barrier(cb, stack)`
- L149 `closeImages()`
- L154 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/HazeAir.java`
The weather's haze on the card, fixed weather for tests.
<!-- auto -->
- L25 class `HazeAir` — The haze by the weather on the card: WeatherGrid's two marks as two images, three squares side by side in e...
- L33 `fix(text)`
- L34 `fixed()`
- L36 `soaked(level, x, z, out)` — How wet the ground is to become at a place, 0 to 1: from what fell there in the last five minutes (docs/pla...
- L50 `fixedFrost()` — Bench scenes: weather fixed below freezing snows, whatever the biome says.
- L60 `HazeAir()`
- L72 `parse(text)` — "off": the plain air everywhere.
- L118 `source()`
- L131 `here(level, x, z, out)` — The air at one place now, VALUES numbers; false where nobody knows it.
- L141 `at(level, seconds, x, z, out)` — The same at another time of the world's clock.
- L151 `clock(level)` — The weather's clock, in seconds; without one the world's.
- L157 `fixedWind()` — Bench scenes: the wind along x and z that holds everywhere, from how many directions it blows (as Geoforge'...
- L163 `fixedFlash()` — Bench scenes: "flash:1,sx:..,sz:.." holds one flash of that strength there; else null.
- L169 `lava(level, x, z)` — Below which height caves hold lava there; NaN: nobody knows.
- L174 `ask(s, same)`
- L177 `ask(s, same, world)` — world: knows what is in the water where fixed weather does not say it.
- L207 `view(i)`
- L208 `before()`
- L209 `after()`
- L210 `on()`
- L212 `cloud(value)` — One of the clouds' numbers (CloudModel) where the camera is.
- L214 `dust()` — How many times the sky's own dust is in the air there.
- L216 `seconds()` — The clock the clouds drift by; it jumps when the time is set.
- L220 `prepare(cb, slot, outer, x, z, b)` — Before the haze is made: brings a new mark to the card, and writes where the squares lie (farparams.glsl, w...
- L238 `upload(cb, slot, outer, g_)`
- L275 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/HazeModel.java`
State of the air to amount and height of haze.
<!-- auto -->
- L6 class `HazeModel` — How much haze the air of a place makes.
- L13 `HazeModel()`
- L16 `haze(v, from, out, to)` — Writes: times the sky's own dust at the ground, height in km over which it thins, the ground's y, how much ...
- L30 `relative(t, dewPoint)` — Relative humidity from temperature and dew point, degC (Magnus).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/HazeSun.java`
Wide table of the land's shadows for the haze.
<!-- auto -->
- L18 class `HazeSun` — From which height on the sun (or the moon) is clear of all land, for the haze: two squares around the camer...
- L31 `wideSpot(reachBlocks)`
- L38 `corner(eye, spot)` — Where a square of these spots begins: the eye is in its middle 16 spots.
- L40 `view()`
- L43 `put(b, x, z)` — For the shader, both squares of the image that is read: eye minus corner x and z, 1 / width, height it coun...
- L45 `put(b, l, x, z)`
- L50 `prepare(cb, slot, outer, params, x, y, z, rea...)` — Before the haze is made, and before #put: shows the image that was finished, begins the next.
- L87 `far(l, x, z)` — The camera was moved a long way: what is shown lies elsewhere.
- L90 `besideShading(cb, slot, outer, params, x, z)` — The next rows of the image nobody reads.
- L92 `rows(cb, slot, run, outer, params, x, z, c...)`
- L103 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/HeldLights.java`
Glowing items in hands: finds the nearest eight each frame, where they are and their colour, for the shading pass.
<!-- auto -->
- L29 class `HeldLights` — Glowing items in the hands of players and mobs: the few lights that move freely, so they are not in the lig...
- L39 `HeldLights()`
- L41 `count()`
- L44 `update(level, originX, originY, originZ)` — Finds this frame's lights; places are relative to the scene's origin, as the rays are.
- L62 `glowing(stack)` — The block whose light an item gives, null for one that does not glow.
- L73 `add(level, holder, own, right, s, part, e...)`
- L102 `move(a, b)`
- L109 `write(p)` — Place and light level, then colour.
- L117 `writeAir(b, eye, power, reach)` — For the air close by (fog, near_air.comp): place from the eye and how far it shines, then the light it send...
- L128 `recolour()` — Resource packs changed.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Hulls.java`
The insides of boats, from the unseen box the game draws there against its own water; the rays let no water in.
<!-- auto -->
- L16 class `Hulls` — Where a boat keeps the water out (docs/plans/V2/water.md, "Waves to feel").
- L30 `Hulls()`
- L32 `clear()`
- L35 `add(mesh)` — The mesh of a water mask: boxes of 24 corners.
- L52 `box(v, out, at)` — Three rows that take a point (from the camera) to the box's own measures, each within -1 to 1 inside.
- L78 `middle(rows, at, axis)` — The middle of a box from the camera, out of its rows.
- L88 `speeds(b, x, z, dt)` — Once a frame: how fast each goes, from where the nearest one was.
- L107 `put(b, at)` — How many, then the rows of each.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ImageStage.java`
A compute pass with sampled inputs, storage outputs, optional UBO and push constants, run several times per frame.
<!-- auto -->
- L19 class `ImageStage` — A full-screen compute pass (8x8 groups) with any number of images: sampled inputs at bindings 0.., stored o...
- L30 `ImageStage(shader, what, sampled, stored, unifor...)`
- L79 `linear(bindings)` — These sampled bindings are filtered between texels.
- L92 `atlas(binding)` — This sampled binding is the block atlas: its view and sampler are looked up at every recording.
- L95 `repeating()`
- L97 `repeating(bindings)` — These sampled bindings are filtered and repeat; of images in several sizes, between the sizes, too.
- L109 `record(cb, slot, run, outer, in, out, ubo, u...)` — Records run run of this frame: in are the sampled views, out the stored ones, in binding order.
- L126 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/LavaPass.java`
The glowing fog when the eye is inside lava, laid over the picture last. docs/plans/V2/nether.md.
<!-- auto -->
- L17 class `LavaPass` — The eye in lava, in any world (docs/plans/V2/nether.md): everything fades into its glow (lava_fog.comp), la...
- L23 `LavaPass()`
- L25 `ahead()`
- L27 `inside()`
- L33 `sees(safe)` — Blocks one sees, as in the game: about one, five for those lava does not harm.
- L34 `safe()`
- L40 `record(cb, slot, outer, g, colourView, invVi...)` — x, y, z: the eye in the world; eye: from the camera's place.
- L60 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/LightCells.java`
Short light lists per cell of three grids around the camera: buffer, pipeline, when they are made again.
<!-- auto -->
- L22 class `LightCells` — Short light lists for the cells of three nested grids around the camera (32 x 32 x 32 cells of 8, 16 and 32...
- L35 `LightCells()`
- L37 `buffer()`
- L41 `runs()`
- L42 `resetStats()`
- L45 `record(cb, slot, stack, camX, camY, camZ)` — After LightList#update: makes the lists again if anything changed.
- L85 `init()`
- L119 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/LightList.java`
Finds the glowing blocks of all loaded chunks, keeps them in the light tree, uploads changed pages.
<!-- auto -->
- L33 class `LightList` — The glowing blocks of every loaded chunk, kept in a LightTree for the shading pass (docs/plans/M5/lights.md...
- L50 class `Column` — A chunk in the tree.
- L53 `Column(chunk)`
- L66 class `Slot`
- L76 `LightList()`
- L79 `blockChanged(x, y, z, before, after)` — A block changed: its section, and those it touches, are searched again before the next frame if light can c...
- L95 `chunkLoaded(level, x, z)` — A chunk's blocks arrived, perhaps into a chunk object that was there before.
- L101 `used()` — Glowing blocks in the tree.
- L103 `entries()` — Entries the tree takes (16 bytes each).
- L104 `rescans()`
- L105 `scanMsPerFrame()`
- L106 `scanMsMax()`
- L107 `resetStats()`
- L110 `update(slot, level, distance, camX, camZ, or...)` — Brings the tree and this frame slot's copy of it up to date.
- L134 `version()`
- L135 `buffer(slot)`
- L136 `bytes(slot)`
- L138 `upload(slot, originX, originY, originZ)`
- L180 `heldForAir(b, eye)` — Held lights for the air: see HeldLights.writeAir.
- L187 `wrap(v)`
- L189 — finding the glowing blocks
- L191 `search(level, distance, cx, cz, end)`
- L246 `distance(key, cx, cz)`
- L252 `column(level, key, r, cx, cz)` — Searches a chunk from top to bottom, or drops it when it is gone.
- L268 `offsets(r)`
- L277 `drop(key, c)`
- L281 `section(level, c, sy)`
- L324 `kind(s)` — 0: light passes; 1: closed; from 2 on its light level + 1.
- L330 `buried(level, c, section, size, idx, x, y, z)` — 1: a glowing or solid block on all six sides, so it can not be seen.
- L352 `colour(s)`
- L368 `nearest(rgb)`
- L378 `recolour()` — What lamps look like may have changed (resource packs): every chunk is searched again.
- L380 `forget()`
- L388 `clear()`
- L396 `opened(before, after)` — A door, trapdoor or gate opened or closed.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/LightTree.java`
Tree over all glowing blocks of the loaded chunks, packed for the GPU; pure, sections set and committed.
<!-- auto -->
- L23 class `LightTree` — Every glowing block of the loaded world in a tree, so the shading pass finds a light for a point in a few s...
- L28 class `Node`
- L56 `LightTree(unit)` — unit: power of one level-15 block of colour (1, 0, 0).
- L62 `colour(index, rgb)`
- L65 `weight(level)` — Light level to relative power: the level squared, so a level 14 torch is 0.87 of a level 15 lamp and a leve...
- L70 `pack(x, y, z, level, colour)`
- L72 `has(sx, sy, sz)`
- L75 `set(sx, sy, sz, blocks)` — The glowing blocks of section (sx, sy, sz), packed; none = the section leaves the tree.
- L96 `clear()`
- L105 `commit()` — Brings the levels above changed sections up to date.
- L133 — the octree
- L136 `topKey(n)`
- L138 `key(x, y, z)`
- L140 `octant(x, y, z, bit)`
- L142 `path(sx, sy, sz)`
- L166 `remove(n)`
- L183 `mark(n)`
- L189 `freeAll(n)`
- L195 `build(blocks, count, size, ox, oy, oz)` — The tree below a section: leaves of at most LEAF blocks.
- L231 `add(n, w, x0, y0, z0, x1, y1, z1, level)`
- L242 `refresh(n)`
- L255 `collect(n)` — The list of a node: its children, the strongest of them replaced by their own lists as long as all fit.
- L280 `encode(n, kind)` — kind: length of the list, with the leaf bit, as they sit above the 22 bits of the address.
- L289 — the pool: blocks of 1 to WIDTH entries
- L291 `store(n, data, units)`
- L314 `freeBlock(n)`
- L323 `size()` — Words in use, whole pages.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Lightning.java`
Lightning seen and heard: the game's bolts and distant strikes of storms, the same for everyone; flash, bolt and late thunder.
<!-- auto -->
- L21 class `Lightning` — Lightning (docs/plans/V2/rain.md): the game's own bolts, and farther off the strikes of storms, which are o...
- L29 class `Strike` — A strike: where, its ground and the foot of its cloud, when by the world's clock, whether a bolt reaches th...
- L35 `Strike(x, z, ground, foot, at, seed, bolt)`
- L54 `update(camX, camY, camZ)`
- L110 `envelope(t)` — A first stroke and two that follow it.
- L118 `plan(level, seconds, camX, camZ, rainTop)` — The strikes of the slot after this one, at most one a cell: only a cell whose die allows a strike is asked ...
- L140 `games(level, rainTop, now)`
- L149 `mix(h)`
- L155 `hash(die, which)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/NearAir.java`
Air of the first 256 blocks: images and passes for its rays, near_air.comp and air_lay.comp.
<!-- auto -->
- L15 class `NearAir` — The air of the first 256 blocks with the shadows and lamps in it, and fog in the distance (docs/plans/V2/fo...
- L26 `ahead()`
- L34 `NearAir()`
- L36 `newRecord()`
- L37 `ranLastRecord()`
- L38 `addGpuMs(v)`
- L39 `gpuMsPerFrame()`
- L40 `resetStats()`
- L43 `wanted()` — Is there anything in the air close by to cast rays for?
- L46 `air()` — There is haze or cloud around, the damp air of deep caves, or smoke.
- L49 `prepare(cb, outer, set)` — Before the shading's set is bound: the images of the rays go into it.
- L76 `dispatch(cb, pipelineLayout, pipeline, outer)` — After #prepare, with the set bound and its numbers pushed; the second one the caller has to push again.
- L91 `casts()`
- L94 `raysView()` — What light reaches the cells of the near grid this frame, 0 without one.
- L95 `openView()`
- L98 `hasClouds()` — The clouds close by are in the grid this frame: it is laid after the march, which begins behind it.
- L99 `lay(cb, slot, stack, g, colourView, steps)`
- L106 `place(slot, eyeInScene)` — Once, before the clouds.
- L109 `record(cb, slot, outer, g, colourView, distant)` — Over the picture that has far land in it; before or after the clouds, whichever is nearer.
- L141 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/NearMask.java`
One bit per chunk: does it stand in the ray tracing scene, so far land is left out there.
<!-- auto -->
- L15 class `NearMask` — Which chunks around the camera really stand in the ray tracing scene, one bit each: far land is drawn in al...
- L28 `update(level, renderDistance, camX, camZ, st...)` — Once per frame.
- L63 `at(x, z)`
- L65 `complete(cx, cz, r)`
- L71 `set(i, now)`
- L78 `slot(x, z)`
- L80 `inScene(level, grid, x, z, i, structures)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/OffViewMeshing.java`
Meshes sections the camera cannot see, for ray tracing.
<!-- auto -->
- L29 class `OffViewMeshing` — Rays need the world behind the camera and underground, but VulkanMod only meshes what the camera can see.
- L55 `releasedBytes()`
- L60 `settled()` — True once a whole pass over the render distance found nothing left to build (or this is off).
- L64 `active()`
- L69 `update(grid, dispatcher, regions)` — Once per frame from WorldRenderer, with the camera's section coordinates.
- L145 `wake()` — A section was marked dirty (block change, chunk arrival): look again.
- L150 `blockChanged(x, y, z)` — A block changed (render thread): remember the sections whose meshes it can alter.
- L159 `touched(x, y, z)` — Section coordinates of the block and of its neighbours: a face next to a section border belongs to two.
- L167 `buildEdited(grid, dispatcher, regions)` — Those the camera sees were already rebuilt by the sight walk and are no longer dirty.
- L182 `refill(allowance, seconds)`
- L186 `restart()`
- L193 `nearestFirst(radius)` — Chunk offsets of a square of the given radius, nearest first.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/OffViewMobs.java`
Renders the entities the game culled into its own buffers, for the ray tracing scene only; the Off / Half / Full setting (docs/plans/M5/offview-mobs.md).
<!-- auto -->
- L30 class `OffViewMobs` — Mobs (all entities) the camera does not see, for the ray tracing scene: they cast shadows and show in mirro...
- L32 enum `Range` — FULL: every mob the game would draw if you turned round.
- L36 `parse(s)` — The name in any case; anything else gives the default.
- L47 `OffViewMobs()`
- L49 `beginFrame()`
- L52 `drawn(entity)` — The game draws this one itself.
- L59 `limitSqr(range, renderChunks, simulationChunks)` — Blocks from the camera up to which mobs out of view are taken, squared; infinite: only the game's own rule ...
- L66 `capture(delta, camera)` — After the game has issued its own entities, with its model-view matrix still set.
- L101 class `Buffers` — One growing buffer per render type, so all mobs with one texture make one mesh; what rays cannot use is dro...
- L106 `getBuffer(type)`
- L116 `flush()`
- L131 class `Nothing` — Text, lines, glint.
- L132 `addVertex(x, y, z)`
- L133 `setColor(r, g, b, a)`
- L134 `setUv(u, v)`
- L135 `setUv1(u, v)`
- L136 `setUv2(u, v)`
- L137 `setNormal(x, y, z)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Overlay.java`
Keeps the meshes the rays do not draw (particles, rain, outlines, name tags) and draws them over the finished picture.
<!-- auto -->
- L24 class `Overlay` — What the rays do not draw but belongs in the picture: particles, rain and snow, the outline of the block lo...
- L27 class `Draw`
- L39 record `State` — The parts of the game's drawing state a mesh depends on.
- L42 `now()`
- L50 `set()`
- L79 `Overlay()`
- L82 enum `Fate` — What becomes of a mesh the game wants to draw into the world.
- L88 `fate(shader, format, mode, hand, sky)` — By the shader's name.
- L97 `clear()`
- L103 `any(particles)` — Is there anything to draw: particles, or all the rest?
- L108 `particles(format, mode)`
- L110 `keep(mesh, shader)`
- L134 `readable(k)` — Name tags and signs in the dark: the game's light would leave them black on a picture whose exposure has ad...
- L144 `dimmed(k, sky)` — The game's night is as bright without a moon: particles and rain glowed in the dark.
- L153 `copy(from, bytes)`
- L165 `draw(particles)` — Draws the particles, or all the rest, into the bound target, in the order the game drew it, and puts the st...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/OwnWaves.java`
Waves for worlds nobody knows: seeded by the client, strength by the weather's wind.
<!-- auto -->
- L12 class `OwnWaves` — Halcyon's own waves, for worlds nobody else knows the sea of: only drawn, raised by the light breeze that m...
- L16 `OwnWaves(seed)`
- L29 `ready()`
- L30 `seconds()`
- L34 `shift()`
- L35 `level()`
- L38 `trains(x, z, o, p)`
- L45 `strengths(slot, shift, px, pz, out, from)`
- L48 `strengths(windX, windZ, rough, out, from)`
- L62 `limits(x0, z0, step, across, out)` — Beyond the loaded chunks nobody knows how deep the sea is: as over 25 blocks.
- L63 `limit(depth)` — Beyond the loaded chunks nobody knows how deep the sea is: as over 25 blocks.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/PipelineStats.java`
Dev tool: logs the driver compiler's registers, spills and LDS of the primary and shade pipelines (`-PhalcyonPipelineStats`).
<!-- auto -->
- L17 class `PipelineStats` — Dev tool (-Dhalcyon.rt.pipelineStats=true, the card must list VK_KHR_pipeline_executable_properties): asks ...
- L18 `PipelineStats()`
- L22 `frame()` — Once a frame: from ten seconds after the first one on, a shader built on the render thread is one that made...
- L24 `built(what, since)` — After a shader was built, since: System.nanoTime() before.
- L30 `on()`
- L33 `flags()` — Pipeline create flags: ask the driver to keep its statistics.
- L36 `report(what, pipeline)` — Logs the statistics of a pipeline made with #flags().
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/PlanetModel.java`
Stand-in for Farfield's planet interface: radius (dev property), surface height, block to Earth-km scale, camera radius.
<!-- auto -->
- L7 class `PlanetModel` — The planet the sky and the far land are drawn for: Farfield's (docs/VERSION-1.md, "Planet curve and Geoforg...
- L13 `PlanetModel()`
- L17 `radiusBlocks()`
- L26 `latitude(z)` — Degrees north of the equator at a block's z: the planet's; 40 on a world that is none.
- L33 `blockKm()` — Earth kilometres one block stands for: the world is a scaled-down Earth, so the Earth-sized atmosphere shri...
- L36 `cameraRadiusKm(y)` — Camera distance from the planet's centre in LUT kilometres, for a camera at world height y.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/PrimaryPass.java`
One primary ray per pixel against the live top level: writes the G-buffer, compares with the raster depth, draws debug views, reports counters (2.6, docs/plans/M2/gbuffer.md).
<!-- auto -->
- L43 class `PrimaryPass` — The primary pass (docs/plans/M2/gbuffer.md, 2.6): after the frame's top level is built, one ray per pixel w...
- L72 `PrimaryPass()`
- L75 class `Stats` — Counters of the depth comparison and timing, summed over the frames since resetStats().
- L86 `shownLastRecord()` — True when the last record() put its picture on the screen (FinalImage).
- L89 `dispatchedLastRecord()` — True when the last record() put a dispatch in the command buffer (AccelFrame reads its timestamps then).
- L91 `addGpuMs(ms)`
- L98 `halton(i, base)` — Halton sequence value of index i (1-based) in the given base, in [0, 1).
- L108 `jitterOf(n, phases)` — The sub-pixel offset of frame n in pixels, in [-0.5, 0.5): phase (n mod phases) + 1 of Halton(2, 3).
- L113 `parseView(s)`
- L123 `enabled()` — On with -PhalcyonPrimary, or whenever a debug view is selected (by flag or by a bench scene).
- L125 `setCamera(pose)`
- L126 `bounces()`
- L128 `resetAccumulation()` — The reference view starts averaging again.
- L130 `sunJumps()` — How often the time of day has jumped so far (SkyPass).
- L132 `referenceFrames()` — Frames in the reference average so far.
- L134 `drawnView()` — The view the passes draw: the denoiser's own views are the shaded view with another last filter pass.
- L136 `denoiseView()` — 0: the picture, 1: frames averaged, 2: noise left.
- L138 `referenceView()`
- L139 `gbuffer()`
- L140 `stats()`
- L141 `failed()`
- L143 `resetStats()`
- L162 `eyeOffset(invViewProj)` — Where the eye is, relative to the camera position, from the inverse of projection * view (bobbing included).
- L168 `matrices(view, proj, prevViewProj, cam, hasPrev)` — The viewing matrices of the frame: the game's, or the debug camera's (no previous frame then).
- L195 `init()`
- L268 `record(cb, slot, scene)` — Records the pass into the frame's command buffer, after the top level is built and before the present trans...
- L289 — per frame data: camera, materials, where each chunk area's vertex buffer is now
- L355 — descriptors
- L382 — commands
- L488 `farSettled()` — Far land is loaded in full, or there is none (the bench waits for it).
- L491 `waves()` — Bench scenes: FarPass.mode.
- L494 `waterRow()` — The first material row that is water.
- L495 `farMode(mode)`
- L497 `clouds(mode)` — Bench scenes: the same air everywhere, as "damp:0.95;wind:3" (HazeAir.parse); empty: as the world says.
- L499 `rainTop()` — The height at which the game's rain and snow end (RainBelowCloudsM).
- L500 `fixWeather(text)`
- L502 `texturesChanged()` — The block textures changed: far land takes its colours from them.
- L505 `newFrame()` — A new world render starts: the next captureDepth() may copy again.
- L508 `depthWanted()` — -Dhalcyon.rt.depthCheck, or a view that shows the comparison (depthdiff, rasterz): copy the raster depth an...
- L514 `coversTerrain()` — The traced picture will cover this frame's raster one, so terrain need not be drawn twice.
- L524 `checkPipeline()` — primary.comp with the comparison against the raster depth and its counters, built when first wanted.
- L530 `reliefPipeline()` — primary.comp with parallax (relief.glsl), built when first wanted.
- L538 `glassReady(relief)`
- L544 `variant(define)`
- L562 `captureDepth()`
- L622 `atlasSampler(atlas)` — The rays' own sampler for the block atlas: sharp texels, all mip levels.
- L626 `atlas()`
- L632 `sampledAtlas(w, set, binding, stack)`
- L640 `buffer(w, set, binding, type, buf, range, stack)`
- L645 `sampled(w, set, binding, view, samp, stack)`
- L653 `sampledGeneral(w, set, binding, view, samp, stack)` — A sampled image that stays in GENERAL (the sky tables are written and sampled by compute passes).
- L659 `storageImage(w, set, binding, view, stack)`
- L664 `depthBarrier(cb, depth, from, to, srcStage, srcAccess)`
- L675 `blitDebug(cb, swap, src, sw, sh, w, h, stack)` — Copies the debug image over the swapchain image (blit converts the format) and leaves it ready for presenting.
- L688 `vkCmdBlitImage(cb, src, VK_IMAGE_LAYOUT_GENERAL, col...)`
- L692 `readCounters(slot)`
- L705 `report()` — The depth comparison in the bench report: pixels by class, differences by size, mismatches and extras by kind.
- L784 `byKind(c, base, frames)`
- L790 `shutdown()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/RadianceCache.java`
Radiance cache (M5 5.8): GPU hash table of light on block faces; buffer, per-frame start, lamp and block change events, statistics. Shader side: `radcache.glsl`, `CACHE_UPDATE` in `shade.comp`.
<!-- auto -->
- L18 class `RadianceCache` — The radiance cache's table and its bookkeeping (docs/plans/M5/radiance-cache.md; radcache.glsl, CACHE_UPDAT...
- L34 `resetStats()`
- L35 `stats()`
- L51 `RadianceCache()`
- L53 `buffer()`
- L62 `bytes()`
- L65 `restart()` — Everything it knows is out of date.
- L68 `lampChanged(x, y, z, level)` — A lamp came or went: a cell forgets the more, the more of its light can have been that lamp's.
- L70 `changed(x, y, z, radius, keep)` — A block changed: cells within radius blocks forget all but keep samples.
- L72 `changed(x, y, z, radius, keep, level)`
- L79 `forgets()` — The time of day jumped: this frame's update makes every cell forget all but the light of far lamps, and the...
- L82 `begin(cb, stack, level)` — Records the frame's start: clears the list to fill, passes on what changed.
- L136 `vkCmdUpdateBuffer(cb, buffer, 1)`
- L145 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/RainPass.java`
Near rain and snow (table of open columns around the camera) and the wet ground's table and amount.
<!-- auto -->
- L33 class `RainPass` — The falling rain and snow (precip.comp, docs/plans/V2/rain.md): how hard from the weather at the camera (th...
- L45 `ahead()` — Rain may begin any time.
- L66 `mistOf(rain)` — How much mist an intensity of rain or snow (0 to 1) makes: hardly any from a drizzle, twice a heavy rain's ...
- L72 `misty(rain, storm)` — The rain as its mist counts it: a thunderstorm's is up to three times as much, so a heavy one's mist some n...
- L75 `soaking(wet, wanted, rain, dt)` — The ground's wetness dt seconds on: soaked through in a minute of heavy rain (longer in a light one), dry a...
- L80 `splashStrength(hard, storm)` — How thick the splash mist is: with the square of how hard it rains, so a drizzle barely steams, and more un...
- L83 `snowShare(degrees)` — The share of what falls that is snow, by the temperature in degrees: all below -1, none above 2.
- L89 `shallow(below)` — 1 with the eye at or near the open land, 0 from 24 blocks below it: rooms have the rain's mist, caves have ...
- L95 `air(b, x, y, z)` — Rain in the air for FarParams, as of the last frame recorded.
- L98 `lean(lean, windX, windZ, 6, 1)`
- L110 `lean(out, windX, windZ, fall, most)` — How far a drop is carried for each block it falls: the wind over its fall speed, as a vector no longer than...
- L125 `RainPass()`
- L128 `draws()` — The rays draw the world, so the rain too, if there is any: the game need not.
- L131 `falls()` — Is something falling around the camera?
- L134 `ringing()` — How hard rain, not snow, falls at the eye, 0 to 1: drops ring in puddles and on water.
- L136 `column(level, x, z, pos)`
- L151 `look(level, eyeX, eyeZ)` — All of the table anew when the eye has gone far from its middle, else a few rows a frame.
- L161 `rows(level, into, fromX, fromZ, row, count)`
- L167 `soak(frame, slot, x, y, z, under)` — For primary.comp, at byte 400 of the frame block: how wet the ground is, and from which height up the sky i...
- L206 `rows(level, heights, heightX, heightZ, SOA...)`
- L214 `buffers(bytes)`
- L225 `record(cb, slot, outer, g, colourView, param...)` — After the clouds and the near air: what the falling layers need of this frame, for #display, and a flash of...
- L299 `fail(t)`
- L309 `display(cb, slot, outer, g, source, exposure,...)` — The display pass while something falls (precip.comp): the upscaled picture, the layers over it, exposure an...
- L342 `closeMist()`
- L350 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/RayReconstruction.java`
The Denoiser that hands NVIDIA's Ray Reconstruction its guide images instead of filtering.
<!-- auto -->
- L13 class `RayReconstruction` — Stands in for the denoiser when DLSS Ray Reconstruction does the denoising (docs/plans/M4/dlss.md).
- L20 `name()`
- L21 `bytes()`
- L23 `record(cb, slot, stack, in)`
- L37 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Ripples.java`
What moves through water around the eye, and which columns hold open water, for the ripples (ripples.comp).
<!-- auto -->
- L23 class `Ripples` — What the ripples around the eye are made of (docs/plans/V2/water.md, "Ripples and wakes"; ripples.comp): wh...
- L37 interface `Waves`
- L39 class `Body`
- L56 `steps()` — The runs of ripples.comp this frame wants; 0: there is no water close by, or time stands still.
- L57 `forget()`
- L58 `lost()`
- L60 `code(height, open)`
- L61 `height(code)`
- L63 `stepsFor(dt, apart)` — Steps for so many seconds on points so far apart.
- L66 `put(b, slot, level, x, y, z, dt, points, ...)` — Once a frame.
- L100 `index(x, z)`
- L107 `look(level, cx, cz, side, y)` — Columns new in the square at once, the others by turns: blocks are placed and broken.
- L129 `set(level, x, z, y)`
- L138 `water(c, x, z, eye)` — The water the sky sees, through leaves, too; under a roof the first that lies open below the eye's height.
- L157 `deep(surface, feet, high)` — How deep a body stands in the water: the part in its upper block, nothing once it has gone far under.
- L162 `gather(level, x, y, z, reach, least, dt, waves)`
- L184 `body(id, x, y, z, high, length, wide, yaw,...)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/RtSupport.java`
Can the card ray trace; extensions, features, buffer usage; fallback reason.
<!-- auto -->
- L28 class `RtSupport` — Whether this card can ray trace, and what to switch on if it can.
- L35 `enabled()`
- L40 `wanted()` — On unless -Dhalcyon.rt.accel=false (also asked before the game's classes are loaded: MixinPlugin).
- L43 `problem()` — Why ray tracing is off, for the warning; null when it is on.
- L48 `geometryUsage()` — Extra usage for buffers that hold geometry, so acceleration structures can be built from them.
- L53 `missing(extensions, accelerationStructure, ra...)`
- L72 `statsEnabled()`
- L84 `mlFeatures()` — True when the card has what FSR 4.1's machine-learning shaders declare (cooperative matrix, float8, 16-bit ...
- L87 `mlProblem()` — Why FSR 4.1 ML cannot run on this device, or null.
- L90 `mlExtensions()` — Device extensions the ML build asks for.
- L93 `addMlCore11(v11)` — The Vulkan 1.1 features the ML shaders declare (16-bit storage, variable pointers); DeviceManager owns that...
- L99 `fsrFeatures()` — True when the card has what AMD's FSR shaders declare, so the device was created with it.
- L102 `fsrProblem()` — Why FSR cannot run on this device, or null.
- L104 `check(device)`
- L182 `addFeatures(createInfo, extensions, stack)` — Puts the features in front of the create info's chain.
- L213 `off(why)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/RunPool.java`
Free ranges in the buffer of far runs.
<!-- auto -->
- L7 class `RunPool` — Hands out ranges of one growing array: the first free one that fits, neighbours joined again when given back.
- L11 `RunPool(size)`
- L13 `size()`
- L14 `used()`
- L17 `take(n)` — Start of a range, or -1 when none fits.
- L29 `canTake(n)`
- L34 `give(at, n)`
- L39 `grow(to)`
- L45 `join(at, n)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SceneAccel.java`
Scene entry point: sources register, rebuild() gathers instances into one world-space TLAS rebased on a 1,024-block grid.
<!-- auto -->
- L25 class `SceneAccel` — The scene's entry point (docs/plans/M2/design.md): sources register, rebuild() gathers their instances into...
- L35 `add(source)`
- L37 `remove(source)`
- L43 `rebuild(camX, camY, camZ)` — Rebuilds the top level for a camera at the given world position (rebases when the camera crossed a grid line).
- L50 `rebuildAt(rx, ry, rz)` — Rebuilds with an explicit rebase origin (used by tests to force a rebase without moving the camera).
- L70 `lastRebuildMs()` — Wall time of the last rebuild: collecting instances, writing them, building and waiting (synchronous).
- L72 — frame loop: one top level per frame slot, rebuilt inside the frame's command buffer when something changed
- L75 class `Slot` — One top level and its buffers; the instance buffer and scratch are the slot's, so frames never share them.
- L90 `forget()`
- L106 `invalidate()` — Makes the next frame rebuild the top level (a source changed in a way it cannot report).
- L109 `forceRebase(rx, ry, rz)` — Test hook: use this rebase origin instead of the camera's grid cell until cleared.
- L117 `clearForcedRebase()`
- L123 `traceHandle()` — The top level to trace against: the frame loop's when it is running, else the one-shot build.
- L125 `liveReady()`
- L126 `liveHandle()`
- L128 `liveTable()` — The live slot's shading table (instance -> geometry entries) and its size; 0 when not running.
- L129 `liveTableBytes()`
- L130 `liveCount()`
- L131 `liveBytes()`
- L133 `ringBytes()`
- L139 `resetFrameStats()`
- L145 `record(cb, slot, camX, camY, camZ)` — Records the top level build for this slot if anything changed.
- L248 `ensureTable(sl, entries)` — Shading table sizes: one uint per instance slot, then the entries (16 bytes, 64 spare for the entity part).
- L265 `tableEntryBase(sl)`
- L268 `tableEntryBaseWords(scene)` — Where the geometry entries start in the live shading table, in 32-bit words (the shader's view of it).
- L275 `writeStatic(sl, all)` — The chunk part: an instance never changes, so one that this slot holds at the same place stays as it is.
- L293 `writeInstance(sl, in, at, entry)`
- L312 `ensure(sl, count)`
- L356 `free(sl)`
- L368 `tlas()`
- L369 `rebaseX()`
- L370 `rebaseY()`
- L371 `rebaseZ()`
- L372 `instanceCounts()`
- L375 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SeaState.java`
How strong the waves are around the camera and how high they may get: by depth, by what stands in the water, eased in time.
<!-- auto -->
- L16 class `SeaState` — What the sea around the camera is like (docs/plans/V2/water.md, "Waves"): how high each wave train is on pl...
- L36 record `Slot`
- L56 `SeaState()`
- L62 `update(level, source, worker, x, z, dt, wind)` — Once a frame.
- L72 `strengths(source, worker, x, z, dt, wind)`
- L121 `ask(source, slot, shift, px, pz)`
- L127 `limits(level, source, worker, x, z, dt)`
- L189 `changed()`
- L196 `highest(x, z, reach)` — The highest limit within so many blocks of a place, seen on the grids: never too low.
- L209 `widen(g)` — What stands in the water may reach the edge of its cell: the cells beside it are calm, too.
- L218 `calm(g)` — A limit rises from what is calm no faster than RISE a block: twice over the grid, once from each corner.
- L243 `limitAt(x, z)` — The limit at a place, as limitAt in wave_map.comp.
- L252 `heightAt(x, z, kx, kz, omega, phase, now)` — How high the surface stands over the flat level at a place, as wave_map.comp makes it: the water's points h...
- L263 `sum(x, z, kx, kz, omega, phase, now, out)`
- L279 `height()` — Middle of the highest third of the waves around the camera, and the limit there.
- L280 `limit()`
- L282 `steep(kx, kz)` — steep in waves.glsl: of each place the variance of the slopes of all trains, and the middle of the highest ...
- L297 `far(x, z)`
- L305 `at(i, j)`
- L306 `chunkAt(cx, cz)`
- L307 `key(cx, cz)`
- L310 `scan(level, source, x, z)` — Some loaded chunks a frame, each again every few seconds, those nobody has looked at first.
- L325 `look(c, source, sea)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ShadePass.java`
The shading pass (M3 3.1, docs/plans/M3/shading.md): lights the G-buffer with sun and constant sky (shade.comp), views shaded and reference (frame averaging, reset on camera change); own GPU timestamps 5/6.
<!-- auto -->
- L27 class `ShadePass` — The shading pass (docs/plans/M3/shading.md, 3.1): after the primary pass has filled the G-buffer, lights ev...
- L39 `cameraInWater()` — -Dhalcyon.rt.furnace: the white furnace energy test (shade.comp, docs/plans/M3/furnace.md).
- L43 `gameInWater()`
- L60 `signals()`
- L65 `signalsOn(view)` — True when this view runs the signal build of the shader (the upscaler is not used with it).
- L75 `ShadePass()`
- L77 `wants(view)`
- L80 `dispatchedLastRecord()`
- L82 `newRecord()` — Called when a frame's recording starts, so a frame that skips the pass does not report the last one's dispa...
- L84 `accumulatedFrames()` — Frames averaged into the reference so far (0 when not in reference mode).
- L86 `resetAccumulation()` — The reference starts over (anything it averages changed: blocks, chunks, settings, a new scene).
- L89 `bounces()`
- L91 `addGpuMs(ms)`
- L97 `resetStats()`
- L103 `gpuMsPerFrame()`
- L104 `gpuMsMax()`
- L106 `signalBytes()` — Video memory of the signal targets (0 when the signal build never ran).
- L109 `variant(defines)` — The defines of a shading build: LEAN (no test switches) unless the furnace test or a dev ablation asks for ...
- L117 `init()`
- L176 `ahead(first, defines)`
- L182 `build(first, defines)` — Another build of the shade shader, compiled the first time it is needed: SIGNALS (per-lobe targets), + DENO...
- L187 `build(defines)`
- L192 `opaque(kind, under, cache, relief)` — The builds that share the screen: what stands in air or water, what light goes through, and the sun's rays ...
- L193 `clear(kind, under)`
- L194 `sunPass(land, under, cache, relief)`
- L200 `ahead(defines)` — Will be needed: built on another thread.
- L204 `make(name, defines)`
- L226 `glassReady()` — Is the build that traces what glass mirrors there?
- L232 `paneLight()`
- L234 `paneBent()` — Where the view that glass bends ends (paneBends in shade.comp).
- L239 `sunView()` — What of the sun's light reaches each surface seen, water's too (SUN_PASS); 0: not traced in this frame.
- L243 `freeRest()`
- L253 `ensureAccum(w, h)` — The float image the reference accumulates into; created when first needed (59 MB at 2560x1440) and on resiz...
- L280 `freeAccum()`
- L290 `record(cb, slot, scene, g, view, invViewProj...)` — Records the pass; the caller has just dispatched the primary pass.
- L508 `shutdown()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ShaderAhead.java`
Builds shaders that may be needed later on a thread of its own (first dive, rain, clouds); what is needed at once is built by the one who asks.
<!-- auto -->
- L12 class `ShaderAhead` — Builds shaders before they are needed, one after the other on a thread of its own.
- L20 `ShaderAhead()`
- L23 class `Job` — Something to build once, by whoever comes first.
- L29 `Job(make)`
- L31 `ahead()`
- L33 `run()`
- L41 `ready()`
- L44 `get(what)` — Built here if nobody has begun; waits for the other thread if it is at it.
- L58 `drop()` — To throw away: what was built, null if nothing.
- L64 `await()`
- L72 class `Stage` — A pass that may be needed later or never: built ahead when asked to, else when first used.
- L77 `Stage(what, make)`
- L79 `ahead()`
- L80 `get()`
- L84 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/ShaderSource.java`
Loads a Halcyon compute shader and expands its #include lines (the runtime compiler has no include callback).
<!-- auto -->
- L11 class `ShaderSource` — Reads a compute shader from the Halcyon asset folder and expands its #include "file" lines (one level, same...
- L14 `ShaderSource()`
- L16 `load(name)`
- L19 `load(name, defines)` — As load(name), with `#define X 1` lines for each define placed after the #version line (compile-time featur...
- L31 `read(name)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Shelter.java`
How much of the wind reaches the open water of the loaded chunks and how far it came over water, in cells of 4 blocks; measured on the waves' worker, read by smallwaves.glsl.
<!-- auto -->
- L15 class `Shelter` — How much of the wind reaches the open water of the loaded chunks (docs/plans/V2/water.md, "Waves"), in cell...
- L32 record `Map`
- L42 `version()`
- L45 `Shelter()`
- L48 `look(c, top, at)` — What a chunk has: 4 x 4 cells.
- L71 `update(worker, x, z, dt, windX, windZ, sea)` — Once a frame.
- L129 `measure(level, high, wx, wz, sea, wind, way)` — level, high: as above, row by row.
- L166 `log2(v)`
- L169 `put(b, x, y, z)` — shelterAt in waves.glsl.
- L175 `cells()` — shelter in waves.glsl.
- L184 `here()` — At the middle of the map, for the overlay; below 0: no open water.
- L186 `at(i, j)`
- L187 `chunkAt(cx, cz)`
- L188 `key(cx, cz)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SignalTargets.java`
The shading pass's signal images (M4 4.4): six RGBA16F targets (diffuse, specular, block, extra, two modulation colours), allocated only when the signal build of shade.comp runs; layout in docs/plans/M4/signals.md.
<!-- auto -->
- L10 class `SignalTargets` — The shading pass's signal images (docs/plans/M4/signals.md, layout in contract.md): radiance by lobe, divid...
- L14 `SignalTargets(width, height)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SkyPass.java`
The sky (M3 3.2, docs/plans/M3/sky.md): builds the Hillaire 2020 transmittance, multiple scattering and sky view tables; sun and moon from the game clock; stamps 7/8.
<!-- auto -->
- L28 class `SkyPass` — The sky (docs/plans/M3/sky.md, 3.2): the Hillaire 2020 look-up tables, built by three small compute kernels.
- L56 `SkyPass()`
- L59 `skyViewView()` — The tables of the sky; in the End the planet below it (skylookup.glsl: earthAt), read with a sampler of its...
- L60 `skyViewSampler()`
- L61 `transView()`
- L62 `scatterView()`
- L63 `sampler()`
- L64 `ubo(slot)`
- L65 `ready()`
- L66 `dispatchedLastRecord()`
- L67 `newRecord()`
- L69 `addGpuMs(ms)`
- L75 `resetStats()`
- L80 `gpuMsPerFrame()`
- L81 `gpuMsMax()`
- L83 `init()`
- L157 enum `Around` — What is around a world.
- L159 `airless()`
- L160 `inSpace()`
- L162 `around(level)`
- L169 `sky(level)` — Where everything stands now, from the game's day count and clock and the latitude the camera is at.
- L188 `nightEyes(sunY, moonY, moonLight)` — Log2 of the night sky's own light (AIRGLOW * NIGHT), the full moon's in the air against it, and how much da...
- L201 `sun()` — Towards the sun, as of the last frame.
- L202 `moon()`
- L207 `jumped()`
- L209 `put(p, x, y, z, w)`
- L214 `record(cb, slot, stack)` — Records the table updates; false when the game has no level yet or the pass failed.
- L309 `shutdown()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SkyQuality.java`
The player's quality of clouds and haze: steps, rays, grid of the haze (page Sky).
<!-- auto -->
- L4 class `SkyQuality` — The player's choices for clouds and haze (docs/plans/V2/clouds.md, "Settings").
- L8 enum `Clouds`
- L9 `OFF(0, false, false)`
- L20 `Clouds(steps, every, smooth)`
- L23 `parse(s)` — The name in any case; anything else gives the default.
- L33 enum `CloudRes` — How large the clouds' picture is, per side, of the picture they are laid over (the rain's curtains and far ...
- L38 `CloudRes(times, of)`
- L41 `of(side)` — The clouds' picture's pixels along a side of the other picture's side.
- L44 `per()` — Pixels of the other picture for one of the clouds'.
- L47 `parse(s)` — The name in any case; anything else gives the default.
- L53 enum `Haze`
- L59 `Haze(wide, high, looks)`
- L61 `parse(s)`
- L68 enum `Fog` — Fog, and the shadows and the light of lamps in the air close by (docs/plans/V2/fog.md).
- L69 `OFF(0, false, false)`
- L71 `LOW(8, false, false)` — Fog without shadows of trees and houses in it.
- L72 `HIGH(14, true, false)`
- L80 `Fog(steps, near, every)`
- L82 `parse(s)`
- L89 enum `Precipitation` — The rain and snow falling around the camera (precip.comp).
- L98 `Precipitation(layers, splash)`
- L100 `parse(s)`
- L107 enum `NetherSmoke` — How much smoke hangs in the Nether (docs/plans/V2/nether.md).
- L112 `NetherSmoke(amount)`
- L114 `parse(s)`
- L127 `SkyQuality()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SlRuntime.java`
Loads NVIDIA's Streamline from the player's files and holds every call into it; without the files nothing changes.
<!-- auto -->
- L23 class `SlRuntime` — NVIDIA's Streamline, the way to DLSS (docs/plans/M4/dlss.md), loaded from files the PLAYER supplies: Halcyo...
- L48 class `Needs` — What a feature wants of the device.
- L64 `SlRuntime()`
- L66 `searchDirs()`
- L73 `makeFolders()` — At startup: the folders for AMD's and NVIDIA's files, empty, so that players see where the files go.
- L83 `hint()` — Where the files should go, for the tooltip.
- L86 `problem(feature)` — Why this feature cannot run, or null.
- L93 `hopeful()` — True while a feature may still run.
- L99 `active()`
- L101 `describe(result)`
- L103 — structs
- L106 `struct(stack, bytes, version, d1, d2, d3, d4)` — A zeroed struct with its header: the GUID as {data1, data2 << 16 | data3 (as Windows writes them), the last...
- L113 — start: before the Vulkan instance
- L116 `start()` — Starts Streamline when the player supplied its files.
- L165 class `LogCallback`
- L169 `LogCallback()`
- L170 `getCallInterface()`
- L171 `address()`
- L173 `callback(ret, args)`
- L181 `instanceExtensions(wanted)` — Asks what the features want of Vulkan; adds the instance extensions to wanted when the driver has them.
- L220 `why(rc, r)`
- L225 `names(r, count, list)`
- L232 `fail(t)`
- L238 — the device
- L244 `chooseQueues(device, graphics, compute, families, ...)` — The queues frame generation wants for itself, next to Halcyon's one in each family (more: by family, how ma...
- L269 `addToDevice(card, available, has, extensions, cor...)` — Adds what the features want to the device about to be made (extensions, and core12, the struct already in i...
- L309 `deviceReady(instance, device, graphicsFamily, com...)` — Hands the finished device over and asks which features run on it.
- L346 `say(feature)`
- L348 `rehearsing()`
- L349 `searchHas(files)`
- L355 `surface(instance, window, surface)` — The window's surface once more, made through Streamline: that is how frame generation learns which window i...
- L374 `load(feature, on)` — Puts a feature's hooks in or takes them out.
- L379 `waitIdle(device)`
- L384 `proxy(stack, device, get, name)`
- L390 — the swapchain calls: AMD's presenter while it generates frames, Streamline's when DLSS is available, plain Vulkan otherwise
- L392 `present(queue, info)`
- L397 `acquire(device, swapchain, timeout, semaphore...)`
- L403 `createSwapchain(device, info, out)`
- L412 `destroySwapchain(device, swapchain)`
- L419 `swapchainImages(device, swapchain, count, images)`
- L426 `shutdown()` — Before the device goes.
- L433 — a frame
- L435 `newFrame(stack)`
- L440 `constants(consts, frame, viewport)`
- L441 `tag(frame, viewport, tags, n, cmd)`
- L442 `evaluate(feature, frame, inputs, n, cmd)`
- L443 `free(feature, viewport)`
- L446 `function(feature, name)` — A function only the feature's own file has (slDLSSSetOptions...).
- L454 `check(rc, what)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SmallWaves.java`
Waves of 0.15 to 12 blocks, only drawn: three repeating tiles, steepness by the wind here, gusts.
<!-- auto -->
- L10 class `SmallWaves` — Waves of 0.15 to 12 blocks (docs/plans/V2/water.md, "Waves"): only drawn, never felt.
- L23 `SmallWaves()`
- L38 `update(dt, now)`
- L49 `wind()`
- L50 `text()`
- L51 `windX()`
- L52 `windZ()`
- L55 `put(b, ex, ez, relief)` — As in waves.glsl, from smallAt to gust.
- L66 `highest(wind, unsteady)` — The most the two longer tiles stand over or under the long waves, blocks: 2.6 times what is usual, in the s...
- L72 `waves(b)` — small_ of waves.glsl.
- L89 `within(v, n)`
- L90 `part(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Smoke.java`
The Nether's smoke: how thick, how it rises, the biome's share, the map of open lava and the numbers for the shaders. docs/plans/V2/nether.md.
<!-- auto -->
- L20 class `Smoke` — Smoke in a world of lava under a roof, the Nether (docs/plans/V2/nether.md): how much there is and of what ...
- L35 record `Kind` — How thick, next to the common Nether's, and a colour.
- L47 `Smoke()`
- L50 `on()` — There is smoke here, and its numbers and map are written.
- L51 `map()`
- L52 `sampler()`
- L53 `noise()`
- L56 `sees(up, amount)` — How far one sees at a share of the way up, 0 the lava, 1 the roof: until a twentieth is left.
- L59 `kind(name, fog)` — By a biome's name, and a hint of the fog the game gives it.
- L66 `prepare(cb, slot, outer, params, x, y, z, lan...)` — Writes smoke of farparams.glsl, always; renews a part of the map.
- L111 `ask(level, x, y, z)`
- L122 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/StableArea.java`
Interface AreaBuffer gets through AreaBufferM: its area number that survives reallocation.
<!-- auto -->
- L4 interface `StableArea` — Implemented by AreaBuffer through AreaBufferM when ray tracing frame work is on: its number that survives r...
- L5 `halcyon$stableId()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/StarSky.java`
Loads the star catalogue, Milky Way and moon pictures and binds them for `celestial.glsl`. `docs/plans/M3/astronomy.md`.
<!-- auto -->
- L22 class `StarSky` — What the night sky is drawn from (docs/plans/M3/astronomy.md, celestial.glsl): the 9,096 stars the eye can ...
- L31 `StarSky()`
- L33 `write(writes, first, set, binding, stack)`
- L40 `ensure()`
- L60 `cell(x, y, z)` — Which cell a direction lies in: as starSky() finds it.
- L70 `sort(raw)` — The buffer celestial.glsl reads: where each cell's stars begin, then the stars (direction, colour with a qu...
- L94 `colour(bv)` — A star's colour from its B-V: that of a black body (Ballesteros' temperature), at a luminance of one, divid...
- L103 `black(t, nm)`
- L105 `read(name)`
- L111 `shutdown()`
- L121 `image(name, mips)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/StorageImages.java`
A group of same-size storage images, recreated when the size changes.
<!-- auto -->
- L16 class `StorageImages` — A group of same-size images that compute passes write and read (storage and sampled, always in GENERAL layo...
- L22 `StorageImages(what, width, height, formats)`
- L50 `bytes()` — Video memory, by the formats' texel sizes.
- L57 `recordInit(cb, stack)` — Moves the images to GENERAL, once.
- L72 `close()` — Waits for the device: only on a size change, a switched setting or shutdown.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SwayClock.java`
The frame's sway time, camera and distance setting, sampled once for raster, traced copy and motion vectors.
<!-- auto -->
- L12 class `SwayClock` — The frame's foliage sway values (docs/plans/M4/foliage.md), sampled once per frame before anything draws, s...
- L37 `SwayClock()`
- L39 `clamp(blocks)`
- L42 `frame(level, camX, camY, camZ, freeze)` — Once per frame.
- L77 `ask(level, x, z)`
- L96 `radius()` — The sway distance in force this frame.
- L98 `wind()` — The wind the plants feel: blocks a second, and how unsteady it is.
- L101 `windX()` — The wind the plants feel, blocks a second along x and z.
- L102 `windZ()`
- L103 `turbulence()`
- L106 `wrap(v)` — v mod 1024, in [0, 1024).
- L109 `stop()` — Nothing sways (ray tracing failed or is gone).
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SwaySpike.java`
4.7 cost spike: what moving foliage costs at 32/48/96 blocks (docs/plans/M4/foliage.md).
<!-- auto -->
- L27 class `SwaySpike` — 4.7 cost spike (docs/plans/M4/foliage.md), run once at the end of warm-up with -Dhalcyon.rt.swaySpike=true:...
- L35 `run()`
- L47 `buffer(size, usage, host)`
- L53 `all(Map<String, out)`
- L85 `one(triangles, sections, rebuild, pipelin...)`
- L229 `median(v)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/SwayWind.java`
The world's wind to how plants sway: lean, gusts, turbulence, rustle.
<!-- auto -->
- L7 class `SwayWind` — The wind in the plants (sway.glsl): how far they lean, swing and rustle, and where the gusts are.
- L18 `turbulence(instability, rain, storm)` — How unsteady the air is, 0 to 1: restless warm air, showers and above all thunderstorms.
- L23 `gust(x, z, driftX, driftZ, turbulence)` — The gusts of sway.glsl (swayGust) at a place, x and z mod 1024: what the wind there is times this.
- L32 `lean(speed)` — Blocks a plant leans on average in a wind of so many blocks a second: a hand's breadth in a fresh breeze, a...
- L33 `swing(speed)`
- L34 `rustle(speed)`
- L36 `pace(speed)` — Radians a second: stiffer wind, quicker swing.
- L39 `step(dt, toX, toZ, toTurbulence)` — dt seconds later, in a wind of x, z blocks a second.
- L49 `at(seconds, windX, windZ, turbulent)` — For pictures that must repeat: this wind has blown for so many seconds.
- L57 `advance(dt)`
- L63 `wrap(v, by)`
- L65 `write(out)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Tlas.java`
A top-level structure built synchronously from an instance list (instances buffer, scratch, build, close).
<!-- auto -->
- L21 class `Tlas` — A top-level acceleration structure built synchronously from an instance list (one-shot; the frame-loop sche...
- L27 `Tlas()`
- L29 `handle()`
- L30 `count()`
- L31 `bytes()`
- L32 `instanceBytes()`
- L33 `scratchBytes()`
- L34 `buildMs()`
- L36 `build(instances)`
- L94 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/TraceProbe.java`
Debug ray query compute pass: vertical grid rays per mask checked against the game (solid, water surface count, far, any-mask) plus a timed 1440p primary-ray frame.
<!-- auto -->
- L50 class `TraceProbe` — TraceProbe (docs/plans/M2, 2.4): a minimal ray query compute pass against the scene's TLAS, used to prove t...
- L57 `TraceProbe()`
- L60 record `Box` — An entity or block entity the game says is there: world-space box and a label (set by the caller before run).
- L66 class `Agree` — Per mask counters: how the GPU agrees with the game.
- L71 `add(gpu, cpu, block)`
- L89 `report()`
- L107 `run(scene, far)`
- L374 `entityGrid(dev, allocator, pipeline, pipelineLay...)` — Rays straight down over the union of the boxes (spacing 0.15, wider boxes get a wider spacing), entity mask...
- L443 `name(block)`
- L451 `dispatch(dev, pipeline, pipelineLayout, set, p...)` — Records and runs the dispatch repeats times (compute barrier between), waits, and returns the GPU time per ...
- L456 `dispatch(dev, pipeline, pipelineLayout, set, p...)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/TraceQuality.java`
The two quality-for-speed settings of the Performance page.
<!-- auto -->
- L4 class `TraceQuality` — Settings that trade picture quality for trace time (Performance page; off is the full picture).
- L27 `deepFaces()` — Whether faces are drawn with depth now: the setting asks for it and the relief is not flattened to nothing.
- L37 `reach()` — The reach the rays use now.
- L39 `TraceQuality()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/UpscalePass.java`
Upscaling state (kind, quality), the render/display images, the built-in bilinear Upscaler, the upscale + tonemap sequence after the shading pass (docs/plans/M4/upscaler.md).
<!-- auto -->
- L26 class `UpscalePass` — Upscaling and the picture's last steps (docs/plans/M4/upscaler.md, 4.5a).
- L28 enum `Kind` — The upscalers built in.
- L31 `Kind(label)`
- L32 `parse(s)`
- L38 `problem()` — Why this choice cannot be used, or null.
- L49 `runtimeHint()` — Where the player puts AMD's runtime files (for the tooltip).
- L51 `dlssHint()` — The same for NVIDIA's.
- L69 `UpscalePass()`
- L71 `active()`
- L74 `upscaling()` — Whether this view's rays run below the display size: only the shaded view, with an upscaler on (the referen...
- L77 `renderSize(display, width)` — One axis of the size the passes render at for this display size.
- L81 `collects()` — Views that go through the HDR display path (exposure and tone curve): shaded and reference.
- L83 `wanted(view)`
- L88 `jitterPhases(displayWidth)` — The jitter phases the upscaler in use asks for at this display size; 0 when none is needed.
- L93 `ranLastRecord()`
- L94 `newRecord()`
- L95 `sceneColorImage()`
- L96 `sceneColorView()`
- L97 `pictureImage()`
- L99 `addGpuMs(ms)`
- L100 `resetStats()`
- L101 `gpuMsPerFrame()`
- L102 `gpuMsMax()`
- L104 `exposureStats()` — {exposure, mean scene luminance} as last measured, or null before the first frame.
- L106 `current()`
- L124 `ensure(renderW, renderH, displayW, displayH)` — Makes the images for this render and display size (before the shading pass writes into them).
- L152 `create(i, w, h, format, usage)`
- L171 `free()`
- L185 `recordInit(cb, stack)` — Moves the images to GENERAL, once per (re)creation; PrimaryPass calls it before the shading pass.
- L200 `record(cb, slot, stack, g, frame)` — The upscale and the tonemap, after the shading pass.
- L244 `shutdown()`
- L257 class `Native` — No upscaling (render size = display size): the tone curve reads the scene colour itself.
- L258 `name()`
- L259 `jitterPhases(renderWidth, displayWidth)`
- L260 `record(cb, slot, stack, in)`
- L261 `close()`
- L265 class `Bilinear` — The built-in spatial upscaler: one bilinear fetch per output pixel.
- L268 `name()`
- L269 `jitterPhases(renderWidth, displayWidth)`
- L271 `record(cb, slot, stack, in)`
- L275 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/UpscaleQuality.java`
Quality presets (Native, Quality 1.5x, Balanced 1.7x, Performance 2x, Ultra Performance 3x) and the render size for a display size.
<!-- auto -->
- L4 enum `UpscaleQuality` — The quality presets of an upscaler: the render size is the display size divided by the factor per axis (FSR...
- L5 `NATIVE("Native", 1.0f)`
- L6 `ULTRA_PERFORMANCE(Performance", 3.0f)`
- L11 `UpscaleQuality(label, factor)`
- L17 `size(display)` — One axis of the render size for a display size (1440p at Quality: 1707x960).
- L22 `parse(s)` — By label, enum name or a prefix of it, ignoring case and spaces; Quality when unknown.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/Upscaler.java`
The upscaler interface (name, jitter phases, record, close) and the per-frame Inputs; FSR is a later implementation.
<!-- auto -->
- L11 interface `Upscaler` — One way of turning the render-size picture into the display-size picture (docs/plans/M4/upscaler.md).
- L13 `name()` — What the upscaler is called in the settings.
- L16 `needsMotionAndDepth()` — True when it reads depth (as projective depth at the jittered sample) and motion vectors; the pass then mak...
- L19 `jitterPhases(renderWidth, displayWidth)` — Jitter phases it wants for this render and display width; 0 = no jitter (a spatial upscaler).
- L25 `record(cb, slot, stack, in)` — Records the upscale.
- L27 `close()`
- L30 record `Inputs` — The inputs of one frame.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/VeilNoise.java`
The patterns of the middle and high clouds (fibres, cells) for 16 wind directions, all sizes; made on the card once, one direction a frame.
<!-- auto -->
- L19 class `VeilNoise` — The patterns of the middle and the high clouds (cloud_veil.comp): fibres and cells, each for 16 directions ...
- L24 `ahead()`
- L25 `drop()`
- L28 class `Pattern` — One of the two: all sizes to read, the largest to write.
- L33 `Pattern(size, what, shader)`
- L55 `close()`
- L65 `fibres()`
- L66 `cells()`
- L67 `ready()`
- L70 `go(cb, slot, outer)` — The next direction; after the last one the smaller sizes.
- L103 `step(cb, outer, from, wrote, to, reads)`
- L109 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/VertexPins.java`
Counts which vertex segments and areas the ray structures still read, so the game cannot reuse them yet (`docs/plans/M2/gbuffer.md`).
<!-- auto -->
- L15 class `VertexPins` — Which chunk vertices the ray tracing structures still need (docs/plans/M2/gbuffer.md, "Vertex addresses").
- L19 `hold(geometry)`
- L29 `release(geometry)` — Undoes one hold() of the same geometry.
- L36 `held(area, byteOffset)`
- L39 `areaHeld(area)` — Any segment of this area is held: its number must not go to another buffer yet.
- L41 `size()`
- L43 `area(geometry)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WaterColumn.java`
The highest water of each column of blocks, its thickness and the next water below, in 32 bits; how much water lies over a place, rooms of air counted through.
<!-- auto -->
- L13 class `WaterColumn` — How much water lies over a place (docs/plans/V2/water.md, "How deep"): of a column of blocks the highest wa...
- L17 `WaterColumn()`
- L20 interface `Blocks` — A column of blocks: how high water stands in the one at y (0: none), and whether the 16 around it hold none...
- L22 `pack(surface, thick, gap)`
- L27 `measure(b, floor, top)` — From the highest block down; blocks of 16 as the game's sections, counted from floor.
- L41 `find(b, floor, y, least)`
- L51 `over(column, y)` — waterOver in watercolumn.glsl: blocks of water straight over y, -1: none.
- L62 `of(chunk)` — The chunk's columns, z by x; null: it has no water.
- L70 `of(chunk, x, z)`
- L72 class `Reader`
- L80 `Reader(chunk)`
- L95 `column(x, z)`
- L102 `water(y)`
- L106 `dry(y)`
- L107 `full(y)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WaterHere.java`
What is in the water around the camera and how deep below its surface the eye is, for `farparams.glsl`; by a biome's name where nobody knows the water.
<!-- auto -->
- L16 class `WaterHere` — The water around the camera (docs/plans/V2/water.md): what is in it, and how deep below its surface the eye...
- L27 `WaterHere()`
- L30 `depth()` — Blocks of water over the eye, 0 when it is not in water.
- L32 `prepare(x, y, z, b)`
- L49 `ask(level, x, y, z)`
- L60 `room(x, y, z)` — Blocks of water over an eye that is not in water: in a room of glass, a cave under the sea; 0: none.
- L74 `of(name)` — By a biome's name: earth, plants, peat.
- L82 `has(name, parts)`
- L87 `above(level, x, y, z)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WaterPass.java`
Records `water_glow.comp` between the denoiser and far land.
<!-- auto -->
- L13 class `WaterPass` — The light water itself sends to the eye (docs/plans/V2/water.md, water_glow.comp): over the denoised pictur...
- L23 `WaterPass()`
- L25 `ahead()`
- L28 `ownSpecks()` — The eye is in water and has its own specks adrift around it: the game's do not show.
- L30 `record(cb, slot, outer, g, colourView, signals)`
- L68 `within(blocks)`
- L70 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WaterQuality.java`
The player's choices for water: Waves Flat, Low, High, Ultra.
<!-- auto -->
- L4 class `WaterQuality` — The player's choices for water (page Water; docs/plans/V2/water.md).
- L5 enum `Waves`
- L12 `Waves(points, spacing, steps)`
- L15 `parse(s)` — The name in any case; anything else gives the default.
- L24 enum `Relief` — Do waves of 0.75 to 12 blocks stand out of the water?
- L33 `parse(s)` — The name in any case; anything else gives the default.
- L42 enum `Ripples` — What swims, wades and falls in pushes the water around the eye; how finely that is worked out, in points a ...
- L47 `Ripples(points)`
- L50 `parse(s)` — The name in any case; anything else gives the default.
- L60 `rippleDistance(blocks)`
- L67 `WaterQuality()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WaterVolumeCheck.java`
Debug test: is water a closed volume? Rays down each section column vs the blocks.
<!-- auto -->
- L28 class `WaterVolumeCheck` — Debug test for 2.3 (-Dhalcyon.rt.waterCheck=true): is water a closed volume?
- L32 record `Row`
- L39 `WaterVolumeCheck()`
- L42 `check(builders, region, ox, oy, oz)` — Called by the chunk builder once a section's quads are written, before upload.
- L103 `name(s)`
- L107 `collect(b, water, solid)`
- L125 `measure(water, solid, cx, cz, inside)` — Length of the ray's path inside water, from the section top (16) down to its bottom (0).
- L144 `hit(q, x, z, water, out)` — Both triangles of a quad (0,1,2 and 2,3,0), seen from above: the height at the point if it lies inside.
- L163 `report(near)` — For the bench JSON; null when the check is off.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WavePass.java`
The waves of the sea on the card: numbers, maps, small waves, the walk of the first rays onto them (docs/plans/V2/water.md, step 2).
<!-- auto -->
- L30 class `WavePass` — The waves of the sea (docs/plans/V2/water.md, "Waves"): a map of its height around the eye, made anew each ...
- L94 `WavePass()`
- L97 `on()` — There are waves in this frame's picture.
- L98 `mapView()`
- L99 `smallView()`
- L101 `shineView()` — 0: none this frame.
- L103 `seconds()` — Seconds the waves have run.
- L104 `hitsView()`
- L105 `address(slot)`
- L108 `text()` — For the overlay: the middle of the highest third of the waves here, and how high they may get.
- L110 `source(level)`
- L128 `wet()` — Is there water around the eye?
- L130 `over()` — How high the surface stands over the flat level at the eye.
- L132 `over(y)` — Are there waves, and the eye is over the flat level?
- L133 `level()`
- L136 `eye(x, y, z, inWater)` — Before anything of a frame is recorded: where the eye is in the waves.
- L151 `prepare(slot, x, y, z, b, far)` — With far land's numbers: where the sea is, for all shaders (sea in farparams.glsl), and the waves' own buffer.
- L207 `around(x, z)` — For a test scene's place: the highest and the lowest water within 200 blocks.
- L217 `write(slot, x, y, z, level)`
- L263 `needed(slot, x, z)` — What this frame makes anew, from what the last one the card is done with has met.
- L291 `stale()` — All maps and buffers from the beginning.
- L298 `init()`
- L330 `highest()`
- L333 `layOut()` — The maps, for the player's choice.
- L346 `record(cb, slot, outer, g)` — After the first rays, before the shading.
- L395 `shine(cb, slot, stack, own)`
- L405 `ripples(cb, slot, stack, own)`
- L425 `spray(cb, slot, outer, g, colourView)` — Spray over the picture, once all water in it is drawn.
- L448 `drop(t)`
- L454 `close()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/rt/WeatherGrid.java`
Asks for the weather around the camera, blends two marks in time.
<!-- auto -->
- L11 class `WeatherGrid` — The haze and the clouds of the land around the camera, in time: three squares of 64 x 64 points, 256, 1,024...
- L18 interface `Ask`
- L21 record `Grids` — time: the clock's seconds it is meant for; corners: x, z of each square; haze, clouds: HazeModel.VALUES and...
- L32 `WeatherGrid(worker)`
- L34 `mark(seconds)`
- L36 `corner(eye, step)` — Where a square begins: the eye is between its two middle points.
- L39 `afterIndex()` — Which image shows the later mark; the other one shows the earlier.
- L40 `before()`
- L41 `after()`
- L43 `weight()` — Between the two, 0 to 1.
- L49 `on()` — How much of all this counts: 0 where nobody knows the weather.
- L52 `cloud(value)` — One of the clouds' numbers where the eye is, blended as the picture is.
- L59 `dust()`
- L67 `update(now, wall, x, z, ask)` — Once a frame.
- L118 `away(g, x, z)`
- L120 `off(g, x, z)` — How far off the middle of the finest square, 1 at its edge.
- L125 `off(point)`
- L127 `make(time, x, z, ask, jumped)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/halcyon/ui/`

### `src/main/java/net/vulkanmod/halcyon/ui/Cost.java`
Cost levels (Negligible..Extreme) from measured ms, with colour and the written-out cost line for tooltips.
<!-- auto -->
- L10 enum `Cost` — How much a setting costs on the GPU, as the settings screen's tooltips say it (CLAUDE.md, "Settings screen").
- L11 `NEGLIGIBLE("Negligible", 0.2)`
- L12 `LOW("Low", 0.5)`
- L13 `MEDIUM("Medium", 1.5)`
- L14 `HIGH("High", 3.0)`
- L15 `EXTREME("Extreme", Double.POSITIVE_INFINITY)`
- L21 `Cost(label, below)`
- L27 `of(ms)` — The level of a measured change in frame time, in ms; the sign is the direction (negative = faster).
- L34 `colour(ms)` — Green when the setting gains time, red when it costs, grey when negligible.
- L40 `describe(ms, how)` — "Cost: Low (+0.31 ms, measured)" / "Gain: Medium (-0.80 ms, measured)" / "Cost: Negligible (+0.05 ms, measu...
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/ui/HalcyonPages.java`
The pages of the Halcyon settings screen (Debug only at the end of M2), measured-cost tooltips, greying from the driver.
<!-- auto -->
- L39 class `HalcyonPages` — The pages of Halcyon's settings screen, one per category.
- L83 `HalcyonPages()`
- L86 `unavailable()` — Why the ray tracing options cannot be used, or null when they can.
- L90 `pages()`
- L103 `available()`
- L107 `upscaling()`
- L155 `multiplier(frameGeneration)` — Only where DLSS frame generation runs: no other kind makes more than one picture between two.
- L168 `frameGeneration()`
- L190 `post()`
- L207 `world()`
- L243 `farLand()`
- L292 `sky()`
- L331 `water()`
- L359 `performance()`
- L403 `debug()`
- L421 `grey(option, reason)`
- L426 `tooltip(text, ms, how)` — Description, then a coloured, written-out cost line, then the reason when the option is greyed.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/ui/HalcyonPresets.java`
Preset tables (Low..Ultra) and match() giving Custom on any difference; the selector stays hidden while no option is preset-driven.
<!-- auto -->
- L13 class `HalcyonPresets` — Presets of the Halcyon settings (Low, Medium, High, Ultra).
- L14 enum `Preset`
- L22 `HalcyonPresets()`
- L25 `any()` — True when at least one option is driven by presets; the selector is hidden otherwise.
- L30 `match(Map<String, values)` — The preset whose table equals the given values for every option the tables list; CUSTOM when none does.
- L34 `match(Map<Preset, Map<String, tables, Map<S...)`
- L47 `table(p)` — The values a preset sets; empty for CUSTOM.
<!-- /auto -->

### `src/main/java/net/vulkanmod/halcyon/ui/HalcyonSettings.java`
Loads and saves the player's Halcyon settings in config/halcyon.json; dev properties win, bench runs ignore the file.
<!-- auto -->
- L29 class `HalcyonSettings` — Keeps the player's Halcyon settings between sessions in config/halcyon.json (docs/plans/M2/settings.md).
- L37 `HalcyonSettings()`
- L39 `bench()`
- L40 `file()`
- L41 `overridden(key)`
- L84 `load()` — At client start.
- L97 `chooseUpscaler()` — The upscaler of a player who never chose one: AMD's best that really runs here (its files are the player's ...
- L109 `save()` — After a setting changed.
- L122 `read(text)` — The file's text as an object; an empty one when it is not a JSON object.
- L132 `merge(old, now)` — What to write: the current values, except where a dev property is in force (the file keeps what it had).
- L141 `current()`
- L185 `apply(o)` — Takes what the object holds; a wrong type or name keeps the current value.
- L248 `isString(o, key)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/interfaces/`

### `src/main/java/net/vulkanmod/interfaces/ExtendedRenderType.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `ExtendedRenderType`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/ExtendedVertexBuilder.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `ExtendedVertexBuilder`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/FrustumMixed.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `FrustumMixed`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/ModelPartCubeMixed.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `ModelPartCubeMixed`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/ShaderMixed.java`
Upstream VulkanMod.
<!-- auto -->
- L10 interface `ShaderMixed`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/VertexFormatMixed.java`
Upstream VulkanMod.
<!-- auto -->
- L7 interface `VertexFormatMixed`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/VisibilitySetExtended.java`
Upstream VulkanMod.
<!-- auto -->
- L3 interface `VisibilitySetExtended`
<!-- /auto -->

### `src/main/java/net/vulkanmod/interfaces/VoxelShapeExtended.java`
Upstream VulkanMod.
<!-- auto -->
- L3 interface `VoxelShapeExtended`
<!-- /auto -->

## `src/main/java/net/vulkanmod/interfaces/biome/`

### `src/main/java/net/vulkanmod/interfaces/biome/BiomeManagerExtended.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `BiomeManagerExtended`
<!-- /auto -->

## `src/main/java/net/vulkanmod/interfaces/color/`

### `src/main/java/net/vulkanmod/interfaces/color/BlockColorsExtended.java`
Upstream VulkanMod.
<!-- auto -->
- L6 interface `BlockColorsExtended`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/`

### `src/main/java/net/vulkanmod/mixin/MixinPlugin.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `MixinPlugin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/chunk/`

### `src/main/java/net/vulkanmod/mixin/chunk/ClientChunkCacheM.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `ClientChunkCacheM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/ClientPacketListenerM.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `ClientPacketListenerM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/DirectionMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `DirectionMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/FrustumMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `FrustumMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/LevelRendererMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L30 class `LevelRendererMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/SectionBufferBuilderPoolM.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `SectionBufferBuilderPoolM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/SectionRenderDispatcherM.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `SectionRenderDispatcherM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/ViewAreaM.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `ViewAreaM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/chunk/VisibilitySetMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `VisibilitySetMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/compatibility/`

### `src/main/java/net/vulkanmod/mixin/compatibility/EffectInstanceM.java`
Upstream VulkanMod.
<!-- auto -->
- L45 class `EffectInstanceM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/PostChainM.java`
Upstream VulkanMod.
<!-- auto -->
- L30 class `PostChainM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/PostPassM.java`
Upstream VulkanMod.
<!-- auto -->
- L25 class `PostPassM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/ProgramM.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `ProgramM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/UniformM.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `UniformM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/compatibility/gl/`

### `src/main/java/net/vulkanmod/mixin/compatibility/gl/GL11M.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `GL11M`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/gl/GL14M.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `GL14M`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/gl/GL15M.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `GL15M`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/compatibility/gl/GL30M.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `GL30M`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/debug/`

### `src/main/java/net/vulkanmod/mixin/debug/DebugScreenOverlayM.java`
Upstream VulkanMod.
<!-- auto -->
- L27 class `DebugScreenOverlayM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/debug/GlDebugInfoM.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `GlDebugInfoM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/debug/KeyboardHandlerM.java`
Upstream VulkanMod.
<!-- auto -->
- L13 class `KeyboardHandlerM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/debug/crash_report/`

### `src/main/java/net/vulkanmod/mixin/debug/crash_report/SystemReportM.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `SystemReportM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/halcyon/`

### `src/main/java/net/vulkanmod/mixin/halcyon/AtlasM.java`
Fills PbrAtlas whenever the block atlas is filled.
<!-- auto -->
- L20 class `AtlasM` — The block atlas is filled: the packs' material and normal maps get the same layout.
- L26 `halcyon$pbr(p, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/BenchLevelM.java`
GPU marks between parts of the world render.
<!-- auto -->
- L12 class `BenchLevelM` — GPU timestamp marks between the parts of the world render (names the part that just ended).
- L16 `halcyon$sky(ci)`
- L21 `halcyon$terrain(ci)`
- L28 `halcyon$entities(ci)` — Before translucent terrain: call 3 with "fabulous" graphics, call 5 without.
- L33 `halcyon$translucent(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/BenchMinecraftM.java`
Frame boundary hook for the runner.
<!-- auto -->
- L12 class `BenchMinecraftM` — Frame boundary for the bench runner.
- L14 `halcyon$frame(tick, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/BenchPacksM.java`
Test runs start without the player's resource packs, or with those of `-PhalcyonPacks`.
<!-- auto -->
- L19 class `BenchPacksM` — Test runs do not depend on the resource packs the player has on: -Dhalcyon.packs=a.zip;b.zip (files of run/...
- L25 `halcyon$swap(repository, ci)`
- L42 `halcyon$restore(repository, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/BenchTitleM.java`
Starts a run from the title screen.
<!-- auto -->
- L12 class `BenchTitleM` — Starts a bench run once the title screen is up.
- L14 `halcyon$bench(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/DirectoryListerM.java`
Keeps the packs' material and normal maps out of the game's own atlases.
<!-- auto -->
- L17 class `DirectoryListerM` — Keeps the material and normal maps of resource packs out of the game's own atlases (PbrAtlas reads them its...
- L20 `halcyon$noMaps(files, packs)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/FrameGenGuiM.java`
takes the picture for frame generation after the camera overlays, before the hotbar: summary.
<!-- auto -->
- L14 class `FrameGenGuiM` — The darkened edges, a pumpkin or frost lie over the whole picture: for frame generation they belong to the ...
- L16 `pictureIsDone(graphics, delta, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/RainBelowCloudsM.java`
The game's rain and snow, splashes and their sound end at the foot of the clouds.
<!-- auto -->
- L21 class `RainBelowCloudsM` — Rain and snow only below the clouds (docs/plans/V2/clouds.md): the game draws them round the camera at any ...
- L23 `halcyon$from(y)`
- L26 `halcyon$to(y)`
- L30 `halcyon$ours(ci)` — While the rays draw the world they draw the rain too (RainPass).
- L36 `halcyon$drops(level, kind, x, y, z, vx, vy, vz)` — The game's blue squares where rain hits: the rays' rain has its own splashes.
- L42 `halcyon$splashes(camera, ci)` — Splashes and the sound of rain.
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/RtWarningM.java`
Title screen toast when ray tracing is off.
<!-- auto -->
- L16 class `RtWarningM` — Tells the player once, on the title screen, that ray tracing is off and why.
- L21 `halcyon$warn(ci)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/halcyon/accel/`

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/AreaBufferM.java`
Gives every area buffer a stable number and keeps AreaAddresses current on allocate and free.
<!-- auto -->
- L19 class `AreaBufferM` — An area buffer keeps one number for life, even when it is reallocated (its Vulkan buffer changes, its offse...
- L24 `halcyon$stableId()`
- L29 `halcyon$allocated(cir)`
- L34 `halcyon$freed(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/BufferUploaderAccelM.java`
Copies entity draws for ray tracing where the draw is issued (priority 1100 to inject after VulkanMod's overwrite).
<!-- auto -->
- L16 class `BufferUploaderAccelM` — The ray tracing copy of entity draws, taken where the draw is issued.
- L19 `halcyon$captureOnly(meshData, ci)` — Mobs out of view (OffViewMobs), and everything the ray traced picture replaces (FinalImage): the raster doe...
- L25 `halcyon$capture(meshData, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/ChunkLoadedM.java`
Tells the light tree that a chunk's blocks arrived, also when sent twice.
<!-- auto -->
- L13 class `ChunkLoadedM` — A chunk's blocks arrived, maybe into a chunk that was there already (the server sends some twice): its ligh...
- L15 `halcyon$chunkLoaded(pos, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/DrawBuffersM.java`
Tells the structure scheduler when a section mesh is uploaded or freed.
<!-- auto -->
- L15 class `DrawBuffersM` — A section's mesh was uploaded or freed: the acceleration structure scheduler hears about it.
- L17 `halcyon$uploaded(section, buffer, renderType, ci)`
- L22 `halcyon$freed(section, renderType, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/EntityGlowM.java`
How much a mob that lights itself glows.
<!-- auto -->
- L20 class `EntityGlowM` — Mobs that give themselves light (blazes, magma cubes, glow squids, allays, vexes, glowing item frames) glow...
- L23 `halcyon$burning(entity)` — A burning mob is lit by its flames, it does not glow itself.
- L28 `halcyon$glow(entity, partial, cir)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/EntityHandM.java`
Marks the held item render so EntityCapture knows which draws to copy.
<!-- auto -->
- L12 class `EntityHandM` — Marks the held item render, so EntityCapture copies its draws (docs/plans/M2, 2.5).
- L14 `halcyon$begin(ci)`
- L19 `halcyon$end(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/EntityLevelM.java`
Marks the world render for EntityCapture and captures the frame camera.
<!-- auto -->
- L22 class `EntityLevelM` — Marks the world render, so EntityCapture copies entity draws (2.5), and captures the frame's camera (2.6).
- L24 `halcyon$begin(deltaTracker, outline, camera, renderer)`
- L32 `halcyon$skyBegins(ci)`
- L37 `halcyon$skyEnds(ci)`
- L42 `halcyon$drawn(entity, x, y, z, partial, pose, buffe...)`
- L48 `halcyon$offView(deltaTracker, outline, camera, renderer)` — After entities and block entities, while the world's model-view matrix is still set.
- L54 `halcyon$end(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/FinalImageM.java`
Traces and shows the picture between the world and the interface, writes its depth, draws what the rays leave out.
<!-- auto -->
- L13 class `FinalImageM` — Between the world and the interface: the ray traced picture goes in.
- L15 `halcyon$picture(deltaTracker, renderLevel, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/FirstWorldM.java`
An upscaler for players who never chose one, picked before the first world shows.
<!-- auto -->
- L12 class `FirstWorldM` — Before a world is shown: an upscaler for players who never chose one (outside any frame, as trying one out ...
- L14 `halcyon$upscaler(ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/ItemGlowM.java`
Items of glowing blocks glow like the block.
<!-- auto -->
- L14 class `ItemGlowM` — An item that is a glowing block (torch, lantern, glowstone) glows in the hand and on the ground as the bloc...
- L17 `halcyon$glow(light, stack)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/LevelBlockChangedM.java`
Block edits out of view are meshed ahead of streaming.
<!-- auto -->
- L16 class `LevelBlockChangedM` — Edits out of view are meshed ahead of streaming.
- L18 `halcyon$blockChanged(level, pos, oldState, newState)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/MainPassM.java`
Runs the late ray tracing work (entities, top level, primary pass) after the main render pass ends.
<!-- auto -->
- L15 class `MainPassM` — Entity structures, top level and the primary pass go after the main render pass ends.
- L18 `halcyon$late(commandBuffer, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/RenderSectionM.java`
A reset section tells the scheduler; a dirty one wakes off view meshing.
<!-- auto -->
- L13 class `RenderSectionM` — A section was reset (mesh gone) or marked dirty (out of view meshing wakes up).
- L15 `halcyon$reset(ci)`
- L20 `halcyon$dirty(playerChanged, ci)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/RendererM.java`
Ray tracing hooks in the frame: structures before the main pass, depth capture at the depth clear, shutdown.
<!-- auto -->
- L18 class `RendererM` — The ray tracing hooks in the renderer's frame: acceleration structure work before the main pass, depth capt...
- L26 `halcyon$record(stack, ci)`
- L32 `halcyon$shutdown(ci)`
- L38 `halcyon$captureDepth(v, width, height, ci)` — The game clears depth before the hand: the last look at the world's depth.
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/halcyon/accel/WorldRendererM.java`
Calls off view meshing once per frame from setupRenderer.
<!-- auto -->
- L19 class `WorldRendererM` — Once per frame, the sections the camera cannot see are meshed ahead of streaming (for ray tracing).
- L29 `halcyon$offView(ci)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/matrix/`

### `src/main/java/net/vulkanmod/mixin/matrix/Matrix4fM.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `Matrix4fM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/matrix/PoseAccessor.java`
Upstream VulkanMod.
<!-- auto -->
- L8 interface `PoseAccessor`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/profiling/`

### `src/main/java/net/vulkanmod/mixin/profiling/GuiMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `GuiMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/profiling/KeyboardHandlerM.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `KeyboardHandlerM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/profiling/LevelRendererMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `LevelRendererMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/`

### `src/main/java/net/vulkanmod/mixin/render/BufferUploaderM.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `BufferUploaderM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/GameRendererMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `GameRendererMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/GlProgramManagerMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `GlProgramManagerMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/GlStateManagerM.java`
Upstream VulkanMod.
<!-- auto -->
- L19 class `GlStateManagerM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/MinecraftMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L25 class `MinecraftMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/RenderSystemMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `RenderSystemMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/RenderTypeM.java`
Upstream VulkanMod.
<!-- auto -->
- L13 class `RenderTypeM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/ShaderInstanceM.java`
Upstream VulkanMod.
<!-- auto -->
- L46 class `ShaderInstanceM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/biome/`

### `src/main/java/net/vulkanmod/mixin/render/biome/BiomeManagerM.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `BiomeManagerM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/block/`

### `src/main/java/net/vulkanmod/mixin/render/block/BakedQuadM.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `BakedQuadM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/clouds/`

### `src/main/java/net/vulkanmod/mixin/render/clouds/LevelRendererM.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `LevelRendererM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/color/`

### `src/main/java/net/vulkanmod/mixin/render/color/BlockColorsM.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `BlockColorsM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/entity/`

### `src/main/java/net/vulkanmod/mixin/render/entity/EntityRendererM.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `EntityRendererM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/entity/LevelRendererM.java`
Upstream VulkanMod.
<!-- auto -->
- L29 class `LevelRendererM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/entity/model/`

### `src/main/java/net/vulkanmod/mixin/render/entity/model/ModelPartCubeM.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `ModelPartCubeM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/entity/model/ModelPartM.java`
Upstream VulkanMod.
<!-- auto -->
- L22 class `ModelPartM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/frame/`

### `src/main/java/net/vulkanmod/mixin/render/frame/MinecraftMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `MinecraftMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/frame/RenderSystemMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `RenderSystemMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/frapi/`

### `src/main/java/net/vulkanmod/mixin/render/frapi/BakedModelM.java`
Upstream VulkanMod.
<!-- auto -->
- L18 interface `BakedModelM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/frapi/ItemRendererAccessor.java`
Upstream VulkanMod.
<!-- auto -->
- L9 interface `ItemRendererAccessor`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/frapi/ItemRendererMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L37 class `ItemRendererMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/frapi/ModelBlockRendererM.java`
Upstream VulkanMod.
<!-- auto -->
- L35 class `ModelBlockRendererM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/particle/`

### `src/main/java/net/vulkanmod/mixin/render/particle/ParticleEngineM.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `ParticleEngineM` — The game's own specks in water are dark squares that nothing lights; where the renderer draws lit ones (wat...
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/particle/SingleQuadParticleM.java`
Upstream VulkanMod.
<!-- auto -->
- L26 class `SingleQuadParticleM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/target/`

### `src/main/java/net/vulkanmod/mixin/render/target/MainTargetMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `MainTargetMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/target/RenderTargetMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `RenderTargetMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/render/vertex/`

### `src/main/java/net/vulkanmod/mixin/render/vertex/BufferBuilderM.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `BufferBuilderM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/vertex/FaceBakeryM.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `FaceBakeryM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/vertex/IndexTypeMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `IndexTypeMixin`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/vertex/VertexBufferM.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `VertexBufferM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/render/vertex/VertexFormatMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L19 class `VertexFormatMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/screen/`

### `src/main/java/net/vulkanmod/mixin/screen/OptionsScreenM.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `OptionsScreenM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/screen/ScreenM.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `ScreenM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/texture/`

### `src/main/java/net/vulkanmod/mixin/texture/MAbstractTexture.java`
Upstream VulkanMod.
<!-- auto -->
- L13 class `MAbstractTexture`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/texture/MTextureUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L22 class `MTextureUtil` — Priority below the usual 1000: other mods (owo) hook into prepareImage, which Mixin refuses for a method re...
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/texture/image/`

### `src/main/java/net/vulkanmod/mixin/texture/image/MNativeImage.java`
Upstream VulkanMod.
<!-- auto -->
- L23 class `MNativeImage`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/texture/image/NativeImageAccessor.java`
Upstream VulkanMod.
<!-- auto -->
- L8 interface `NativeImageAccessor`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/texture/mip/`

### `src/main/java/net/vulkanmod/mixin/texture/mip/MipmapGeneratorM.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `MipmapGeneratorM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/texture/update/`

### `src/main/java/net/vulkanmod/mixin/texture/update/GameRendererM.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `GameRendererM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/texture/update/MLightTexture.java`
Upstream VulkanMod.
<!-- auto -->
- L27 class `MLightTexture`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/texture/update/MSpriteContents.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `MSpriteContents`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/texture/update/MTextureManager.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `MTextureManager`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/util/`

### `src/main/java/net/vulkanmod/mixin/util/CubicSamplerM.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `CubicSamplerM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/util/ScreenshotRecorderM.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `ScreenshotRecorderM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/util/WeightedRandomM.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `WeightedRandomM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/vertex/`

### `src/main/java/net/vulkanmod/mixin/vertex/EntityOutlineGeneratorM.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `EntityOutlineGeneratorM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/vertex/SpriteCoordinateExpanderM.java`
Upstream VulkanMod.
<!-- auto -->
- L17 class `SpriteCoordinateExpanderM` — TODO move
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/vertex/VertexMultiConsumersM.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `VertexMultiConsumersM`
- L24 class `DoubleM`
- L60 class `MultipleM`
- L94 class `SheetDecalM`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/voxel/`

### `src/main/java/net/vulkanmod/mixin/voxel/VoxelShapeMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L13 class `VoxelShapeMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/wayland/`

### `src/main/java/net/vulkanmod/mixin/wayland/InputConstantsM.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `InputConstantsM`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/wayland/MinecraftMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `MinecraftMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/mixin/window/`

### `src/main/java/net/vulkanmod/mixin/window/WindowAccessor.java`
Upstream VulkanMod.
<!-- auto -->
- L9 interface `WindowAccessor`
<!-- /auto -->

### `src/main/java/net/vulkanmod/mixin/window/WindowMixin.java`
Upstream VulkanMod.
<!-- auto -->
- L31 class `WindowMixin`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/`

### `src/main/java/net/vulkanmod/render/PipelineManager.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `PipelineManager`
- L19 `setTerrainVertexFormat(format)`
- L29 `init()`
- L36 `setDefaultShader()`
- L37 `setShaderGetter()`
- L41 `createBasicPipelines()`
- L48 `createPipeline(configName, vertexFormat)`
- L59 `getTerrainShader(renderType)`
- L63 `setShaderGetter(Function<TerrainRenderType, consumer)`
- L67 `getTerrainDirectShader(renderType)`
- L71 `getTerrainIndirectShader(renderType)`
- L75 `getFastBlitPipeline()`
- L79 `getCloudsPipeline()`
- L83 `destroyPipelines()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/VBO.java`
Upstream VulkanMod.
<!-- auto -->
- L23 class `VBO`
- L35 `VBO(usage)`
- L39 `upload(meshData)`
- L52 `uploadVertexBuffer(parameters, data)`
- L63 `uploadIndexBuffer(data)`
- L113 `indices()`
- L117 `drawWithShader(modelView, projection, shaderInstance)`
- L141 `drawWithShader(modelView, projection, pipeline)`
- L165 `draw()`
- L176 `close()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/`

### `src/main/java/net/vulkanmod/render/chunk/ChunkArea.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `ChunkArea`
- L23 `ChunkArea(i, origin, minHeight)`
- L29 `updateFrustum(frustum)`
- L93 `getFrustumIndex(pos)`
- L97 `getFrustumIndex(x, y, z)`
- L113 `inFrustum(i)`
- L117 `getFrustumBuffer()`
- L121 `getDrawBuffers()`
- L125 `resetQueue()`
- L129 `setPosition(x, y, z)`
- L133 `getPosition()`
- L137 `addSection()`
- L141 `removeSection()`
- L149 `releaseBuffers()`
- L153 `free()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/ChunkAreaManager.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `ChunkAreaManager`
- L38 `ChunkAreaManager(width, height, minHeight)`
- L74 `repositionAreas(secX, secZ)`
- L165 `moveArea(xRelativeIndex, yRel, zRelativeIndex,...)`
- L173 `getChunkArea(section, x, y, z)`
- L192 `getChunkArea(idx)`
- L196 `updateFrustumVisibility(frustum)`
- L200 `resetQueues()`
- L206 `getAreaIndex(x, y, z)`
- L210 `freeAllBuffers()`
- L216 `getStats()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/ChunkStatusMap.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `ChunkStatusMap`
- L15 `createInstance(renderDistance)`
- L21 `ChunkStatusMap(renderDistance)`
- L27 `updateDistance(renderDistance)`
- L32 `setChunkStatus(x, z, flag)`
- L43 `resetChunkStatus(x, z, flag)`
- L53 `updateNeighbours(x, z)`
- L74 `checkNeighbours(x, z)`
- L89 `chunkRenderReady(x, z)`
- L94 `reset()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/RenderSection.java`
Upstream VulkanMod.
<!-- auto -->
- L26 class `RenderSection`
- L61 `RenderSection(index, x, y, z)`
- L67 `setOrigin(x, y, z)`
- L75 `addDir(direction)`
- L79 `setDirections(dirs, direction)`
- L83 `setDirectionChanges(i)`
- L87 `hasDirection(dir)`
- L91 `hasMainDirection()`
- L95 `setAdjacent(adjacent, direction)`
- L137 `resetAdjacent(direction)`
- L198 `addAdjDir(adjacent, direction)`
- L203 `removeAdjDir(adjacent, direction)`
- L208 `resortTransparency(taskDispatcher)`
- L224 `rebuildChunkAsync(dispatcher, renderRegionCache)`
- L235 `rebuildChunkSync(dispatcher, renderRegionCache)` — TODO: sync rebuild
- L238 `createCompileTask(renderRegionCache)`
- L256 `cancelTasks()`
- L272 `setNotDirty()`
- L277 `isDirty()`
- L281 `isDirtyFromPlayer()`
- L285 `xOffset()`
- L289 `yOffset()`
- L293 `zOffset()`
- L298 `release()` — Frees this section's geometry and forgets it was built; returns the vertex bytes.
- L310 `resetDrawParameters(renderType)`
- L314 `setChunkArea(chunkArea)`
- L320 `getChunkArea()`
- L324 `getCompiledSection()`
- L328 `isCompiled()`
- L332 `setVisibility(visibility)`
- L336 `setCompletelyEmpty(b)`
- L340 `setContainsBlockEntities(b)`
- L344 `getDirections()`
- L348 `getVisibilityDirs()`
- L352 `getVisibility()`
- L356 `isCompletelyEmpty()`
- L360 `containsBlockEntities()`
- L364 `updateGlobalBlockEntities(fullSet)`
- L380 `reset()`
- L391 `hasMesh()`
- L392 `meshUploaded()`
- L394 `resetDrawParameters()`
- L408 `setDirty(playerChanged)`
- L414 `setCompiledSection(compiledSection)`
- L418 `setLastFrame(i)`
- L425 `setLastFrame2(i)`
- L432 `getLastFrame()`
- L436 `getLastFrame2()`
- L440 class `CompileStatus`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/SectionGrid.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `SectionGrid`
- L30 `SectionGrid(level, viewDistance)`
- L44 `createChunks()`
- L64 `freeAllBuffers()`
- L69 `getChunkIndex(x, y, z)`
- L73 `setViewDistance(radius)`
- L84 `repositionCamera(x, z)` — This method has been optimized with circular lists to remove costly modulo computations and to reduce secti...
- L179 `moveSection(xRelativeIndex, yRel, zRelativeIndex)`
- L209 `setNeighbours(section, xList, zList)`
- L239 `unsetNeighbours(section)`
- L248 `setYNeighbours()`
- L259 `setYNeighbours(section, x, y, z)`
- L271 `setChunkArea(section, x, y, z)`
- L283 `setDirty(sectionX, sectionY, sectionZ, playerC...)`
- L292 `getSectionAtBlockPos(blockPos)`
- L296 `getSectionAtBlockPos(x, y, z)`
- L304 `getSectionAtSectionPos(i, j, k)`
- L314 `getRenderSectionsAt(x, z)`
- L327 `updateFrustumVisibility(frustum)`
- L331 `getChunkAreaManager()`
- L335 `getSectionCount()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/WorldRenderer.java`
Upstream VulkanMod.
<!-- auto -->
- L49 class `WorldRenderer`
- L86 `WorldRenderer(renderBuffers)`
- L101 `allocateIndirectBuffers()`
- L112 `init(renderBuffers)`
- L119 `getInstance()`
- L123 `getLevel()`
- L127 `getCameraPos()`
- L131 `benchCallback()`
- L135 `setupRenderer(camera, frustum, isCapturedFrustum, s...)`
- L202 `uploadSections()`
- L221 `isSectionCompiled(blockPos)`
- L228 `allChanged()`
- L260 `setLevel(level)`
- L286 `addOnAllChangedCallback(runnable)`
- L290 `clearOnAllChangedCallbacks()`
- L294 `renderSectionLayer(renderType, camX, camY, camZ, modelVi...)`
- L358 `sortTranslucentSections(camX, camY, camZ)`
- L384 `renderBlockEntities(poseStack, camX, camY, camZ)`
- L420 `scheduleGraphUpdate()`
- L424 `graphNeedsUpdate()`
- L428 `getVisibleSectionsCount()`
- L432 `setSectionDirty(x, y, z, flag)`
- L436 `getSectionGrid()`
- L440 `getChunkAreaManager()`
- L444 `getTaskDispatcher()`
- L448 `getLastFrame()`
- L452 `getRenderDistance()`
- L456 `getChunkStatistics()`
- L460 `cleanUp()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/buffer/`

### `src/main/java/net/vulkanmod/render/chunk/buffer/AreaBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L14 class `AreaBuffer`
- L32 `AreaBuffer(usage, elementCount, elementSize)`
- L45 `allocateBuffer()`
- L55 `upload(byteBuffer, oldOffset, paramsPtr)`
- L97 `findSegment(size)`
- L117 `reallocate(uploadSize)`
- L160 `moveUsedSegments(dst)`
- L225 `stillTraced(offset)` — Ray tracing still reads this segment, so it cannot be given to another section yet.
- L230 `setSegmentFree(offset)`
- L252 `mergeSegments(segment, next)`
- L265 `updateDrawParams(segment)`
- L275 `owns(elementOffset, paramsPtr)` — Is the used segment at this element offset the one these draw parameters point to?
- L281 `reservedBytes()` — Bytes held on the GPU, and bytes of it holding geometry (bench report, docs/base).
- L285 `usedBytes()`
- L292 `getId()`
- L296 `freeBuffer()`
- L300 `fragmentation()`
- L304 `checkSegments()`
- L368 `getSize()`
- L372 `getUsed()`
- L376 class `Segment`
- L383 `Segment(offset, size)`
- L388 `getOffset()`
- L392 `getSize()`
- L396 `isFree()`
- L400 `setFree(free)`
- L404 `bindNext(s)`
- L411 enum `Usage`
- L412 `VERTEX(0)`
- L417 `Usage(i)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/buffer/DrawBuffers.java`
Upstream VulkanMod.
<!-- auto -->
- L27 class `DrawBuffers`
- L48 `DrawBuffers(index, origin, minHeight)` — Need ugly minHeight Parameter to fix custom world heights (exceeding 384 Blocks in total)
- L56 `upload(section, buffer, renderType)`
- L117 `getAreaBufferOrAlloc(renderType)`
- L128 interface `RangeSink` — Receives each non-empty (layer, facing) range of a section: vertex buffer, first vertex, vertex count.
- L133 `forEachRange(section, sink)` — For ray tracing structures (docs/plans/M2, G0): the vertex ranges a section's meshes occupy in this area.
- L147 `addGeometryBytes(total)` — Adds this area's geometry bytes to {reserved, used} (bench report).
- L152 `add(b, total)`
- L158 `vertexBytes(section)` — Vertex bytes of one section, from its draw parameters (section census).
- L171 `free(section, renderType)` — Gives back one layer's buffer space, once the frames in flight are done with it.
- L187 `getAreaBuffer(r)`
- L191 `hasRenderType(r)`
- L195 `encodeSectionOffset(xOffset, yOffset, zOffset)`
- L205 `updateChunkAreaOrigin(commandBuffer, pipeline, camX, camY, ...)`
- L219 `buildDrawBatchesIndirect(cameraPos, indirectBuffer, queue, ter...)`
- L327 `buildDrawBatchesDirect(cameraPos, queue, terrainRenderType)`
- L407 `getMask(camera, section)`
- L424 `bindBuffers(commandBuffer, pipeline, terrainRende...)`
- L436 `releaseBuffers()`
- L450 `free()`
- L456 `isAllocated()`
- L460 `getVertexBuffers()`
- L464 `getIndexBuffer()`
- L468 `getDrawParamsPtr()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/buffer/DrawParametersBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `DrawParametersBuffer`
- L19 `allocateBuffer()`
- L30 `freeBuffer(ptr)`
- L34 `getParamsPtr(basePtr, section, renderType, facing)`
- L38 `resetParameters(ptr)`
- L45 `setIndexCount(ptr, value)`
- L49 `setFirstIndex(ptr, value)`
- L53 `setVertexOffset(ptr, value)`
- L57 `setBaseInstance(ptr, value)`
- L61 `getIndexCount(ptr)`
- L65 `getFirstIndex(ptr)`
- L69 `getVertexOffset(ptr)`
- L73 `getBaseInstance(ptr)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/buffer/UploadManager.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `UploadManager`
- L24 `createInstance()`
- L33 `submitUploads()`
- L45 `recordUpload(buffer, dstOffset, bufferSize, src)`
- L73 `copyBuffer(src, dst)`
- L77 `copyBuffer(src, srcOffset, dst, dstOffset, size)`
- L107 `syncUploads()`
- L113 `beginCommands()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/cull/`

### `src/main/java/net/vulkanmod/render/chunk/cull/QuadFacing.java`
Upstream VulkanMod.
<!-- auto -->
- L8 enum `QuadFacing`
- L22 `fromDirection(direction)`
- L33 `fromNormal(packedNormal)`
- L41 `fromNormal(normal)`
- L45 `fromNormal(x, y, z)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/frustum/`

### `src/main/java/net/vulkanmod/render/chunk/frustum/FrustumOctree.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `FrustumOctree`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/frustum/VFrustum.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `VFrustum`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/graph/`

### `src/main/java/net/vulkanmod/render/chunk/graph/GraphDirections.java`
Upstream VulkanMod.
<!-- auto -->
- L3 class `GraphDirections`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/graph/SectionGraph.java`
Upstream VulkanMod.
<!-- auto -->
- L25 class `SectionGraph`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/chunk/util/`

### `src/main/java/net/vulkanmod/render/chunk/util/AreaSetQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L8 record `AreaSetQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/BufferUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L7 class `BufferUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/CircularIntList.java`
Upstream VulkanMod.
<!-- auto -->
- L7 class `CircularIntList`
- L62 class `OwnIterator`
- L86 class `RangeIterator`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/ResettableQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `ResettableQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/SimpleDirection.java`
Upstream VulkanMod.
<!-- auto -->
- L6 enum `SimpleDirection`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/StaticQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `StaticQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/chunk/util/Util.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `Util`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/gui/`

### `src/main/java/net/vulkanmod/render/gui/GuiBatchRenderer.java`
Upstream VulkanMod.

## `src/main/java/net/vulkanmod/render/model/`

### `src/main/java/net/vulkanmod/render/model/CubeModel.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `CubeModel`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/model/quad/`

### `src/main/java/net/vulkanmod/render/model/quad/ModelQuad.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `ModelQuad` — Only used by FluidRenderer
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/model/quad/ModelQuadFlags.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `ModelQuadFlags`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/model/quad/ModelQuadView.java`
Upstream VulkanMod.
<!-- auto -->
- L6 interface `ModelQuadView`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/model/quad/QuadUtils.java`
Upstream VulkanMod.
<!-- auto -->
- L3 class `QuadUtils`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/profiling/`

### `src/main/java/net/vulkanmod/render/profiling/BuildTimeProfiler.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `BuildTimeProfiler`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/profiling/Profiler.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `Profiler`
- L149 class `ProfilerResults`
- L174 class `Result`
- L187 class `Node`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/profiling/ProfilerOverlay.java`
Upstream VulkanMod.
<!-- auto -->
- L22 class `ProfilerOverlay`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/shader/`

### `src/main/java/net/vulkanmod/render/shader/ShaderLoadUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L19 class `ShaderLoadUtil`
- L23 `loadShaders(pipelineBuilder, config, configName, ...)`
- L37 `loadShader(pipelineBuilder, configName, path, type)`
- L45 `loadShader(pipelineBuilder, configName, path, sh...)`
- L58 `getConfigFilePath(path, rendertype)`
- L81 `getJsonConfig(path, rendertype)`
- L113 `getShaderSource(basePath, rendertype, shaderName, type)`
- L152 `getFileName(path)`
- L157 `removeNameSpace(path)`
- L162 `splitPath(path)`
- L168 `getInputStream(path)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/sky/`

### `src/main/java/net/vulkanmod/render/sky/CloudRenderer.java`
Upstream VulkanMod.
<!-- auto -->
- L24 class `CloudRenderer`
- L52 `CloudRenderer()`
- L56 `loadTexture()`
- L60 `renderClouds(level, poseStack, modelView, projecti...)`
- L165 `resetBuffer()`
- L172 `buildClouds(tesselator, centerCellX, centerCellZ,...)`
- L271 `putVertex(bufferBuilder, x, y, z, color)`
- L275 `createCloudGrid(textureLocation)`
- L297 class `CloudGrid`
- L302 `CloudGrid(pixels, width)`
- L309 `computeRenderFaces()`
- L352 `getTexelWrapped(x, z)`
- L372 `getWrappedIdx(x, z)`
- L379 `getIdx(x, z)`
- L383 `hasColor(pixel)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/texture/`

### `src/main/java/net/vulkanmod/render/texture/ImageUploadHelper.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `ImageUploadHelper`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/texture/SpriteUpdateUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `SpriteUpdateUtil`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/util/`

### `src/main/java/net/vulkanmod/render/util/DrawUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L13 class `DrawUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/util/MathUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `MathUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/util/SortUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `SortUtil`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/vertex/`

### `src/main/java/net/vulkanmod/render/vertex/CustomVertexFormat.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `CustomVertexFormat`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/vertex/QuadSorter.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `QuadSorter`
- L23 `setQuadSortOrigin(x, y, z)`
- L29 `getSortState()`
- L33 `restoreSortState(sortState)`
- L42 `setupQuadSortingPoints(bufferPtr, vertexCount, format)`
- L93 `putSortedQuadIndices(bufferBuilder, indexType)`
- L125 `putSortedQuadIndices(bufferBuilder, indexType)`
- L157 `reset()`
- L161 `getVertexCount()`
- L165 `getIndexCount()`
- L169 class `SortState`
- L175 `SortState(vertexCount, sortingPoints, distances...)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/vertex/TerrainBufferBuilder.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `TerrainBufferBuilder`
- L31 `setMaterial(word)`
- L35 `TerrainBufferBuilder(size, vertexSize, vertexBuilder)`
- L43 `ensureCapacity()`
- L47 `ensureCapacity(size)`
- L55 `resize(i)`
- L65 `endVertex()`
- L70 `vertex(x, y, z, color, u, v, light, packedNo...)`
- L77 `end()`
- L80 `clear()`
- L85 `getBuffer()`
- L89 `getPtr()`
- L93 `getVertices()`
- L97 `getNextElementByte()`
- L102 `addVertex(x, y, z)`
- L113 `setColor(r, g, b, a)`
- L122 `setUv(u, v)`
- L128 `setLight(i)`
- L135 `setNormal(f, g, h)`
- L144 `setUv1(i, j)`
- L149 `setUv2(i, j)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/vertex/TerrainBuilder.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `TerrainBuilder`
- L37 `TerrainBuilder(size)`
- L54 `getBufferBuilder(i)`
- L58 `ensureIndexCapacity(size)`
- L66 `resizeIndexBuffer(i)`
- L76 `setupQuadSorting(x, y, z)`
- L81 `getSortState()`
- L85 `restoreSortState(sortState)`
- L91 `setIndexOnly()`
- L95 `begin()`
- L103 `setupQuadSortingPoints()`
- L111 `endDrawing()`
- L139 `getIndexBuffer()` — TODO hardcoded index type size
- L145 `ensureDrawing()`
- L151 `reset()`
- L158 `clear()`
- L167 `setBlockAttributes(blockState)` — Sets the material word every vertex of this block gets (a table row from the material table).
- L172 `setCoreAttributes(word)` — The same for the solid cube inside a block with a clear shell (Materials.wordForCore).
- L175 `setFluidAttributes(blockState, fluidState)` — The same for the fluid part of a block.
- L182 `materialWord()` — The material word of the block being meshed (bit 16: it sways, bit 17: its foot stays still).
- L184 `setMaterialWord(word)`
- L189 record `DrawState`
- L192 `indexBufferSize()`
- L196 `indexCount()`
- L200 `indexType()`
- L204 `indexOnly()`
- L208 `sequentialIndex()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/vertex/TerrainRenderType.java`
Upstream VulkanMod.
<!-- auto -->
- L11 enum `TerrainRenderType`
- L12 `SOLID(0.0f)`
- L13 `CUTOUT_MIPPED(0.5f)`
- L14 `CUTOUT(0.1f)`
- L15 `TRANSLUCENT(0.0f)`
- L16 `TRIPWIRE(0.1f)`
- L40 `TerrainRenderType(alphaCutout)`
- L44 `setCutoutUniform()`
- L48 `get(renderType)`
- L52 `get(name)`
- L63 `getRenderType(renderType)`
- L73 `updateMapping()`
- L88 `getRemapped(renderType)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/render/vertex/VertexBuilder.java`
Upstream VulkanMod.
<!-- auto -->
- L5 interface `VertexBuilder`
- L6 `vertex(ptr, x, y, z, color, u, v, light, pac...)`
- L8 `position(ptr, x, y, z)`
- L10 `color(ptr, color)`
- L12 `uv(ptr, u, v)`
- L14 `light(ptr, light)`
- L16 `normal(ptr, normal)`
- L18 `getStride()`
- L20 class `DefaultVertexBuilder`
- L23 `vertex(ptr, x, y, z, color, u, v, light, pac...)`
- L41 `position(ptr, x, y, z)` — TODO
- L46 `color(ptr, color)`
- L51 `uv(ptr, u, v)`
- L56 `light(ptr, light)`
- L61 `normal(ptr, normal)`
- L66 `getStride()`
- L71 class `CompressedVertexBuilder`
- L80 `vertex(ptr, x, y, z, color, u, v, light, pac...)`
- L99 `position(ptr, x, y, z)`
- L110 `color(ptr, color)`
- L115 `uv(ptr, u, v)`
- L121 `light(ptr, light)`
- L127 `normal(ptr, normal)`
- L132 `getStride()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/render/vertex/format/`

### `src/main/java/net/vulkanmod/render/vertex/format/I32_SNorm.java`
Upstream VulkanMod.
<!-- auto -->
- L3 class `I32_SNorm`
- L6 `packNormal(x, y, z)`
- L14 `packNormal(x, y, z)`
- L18 `unpackX(i)`
- L22 `unpackY(i)`
- L26 `unpackZ(i)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/`

### `src/main/java/net/vulkanmod/vulkan/Drawer.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `Drawer`
- L45 `Drawer()`
- L55 `setCurrentFrame(currentFrame)`
- L59 `createResources(framesNum)`
- L87 `resetBuffers(currentFrame)`
- L93 `draw(vertexData, mode, vertexFormat, verte...)`
- L97 `draw(vertexData, indexData, mode, vertexFo...)`
- L125 `drawIndexed(vertexBuffer, indexBuffer, indexCount)`
- L129 `drawIndexed(vertexBuffer, indexBuffer, indexCount...)`
- L140 `draw(vertexBuffer, vertexCount)`
- L150 `bindIndexBuffer(commandBuffer, indexBuffer, indexType)`
- L154 `cleanUpResources()`
- L175 `getQuadsIndexBuffer()`
- L179 `getLinesIndexBuffer()`
- L183 `getTriangleFanIndexBuffer()`
- L187 `getTriangleStripIndexBuffer()`
- L191 `getDebugLineStripIndexBuffer()`
- L195 `getUniformBuffer()`
- L199 `getAutoIndexBuffer(mode, vertexCount)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/Renderer.java`
Upstream VulkanMod.
<!-- auto -->
- L50 class `Renderer`
- L58 `initRenderer()`
- L63 `getInstance()`
- L67 `getDrawer()`
- L71 `getCurrentFrame()`
- L75 `getCurrentImage()`
- L107 `Renderer()`
- L112 `setLineWidth(width)`
- L119 `init()`
- L137 `allocateCommandBuffers()`
- L165 `createSyncObjects()`
- L206 `preInitFrame()`
- L225 `beginFrame()`
- L292 `beginRenderPass(stack)`
- L313 `endFrame()`
- L340 `submitFrame()` — Also when the window changed meanwhile (events are read just before this): the swapchain is made again in b...
- L388 `flushCmds()` — Called in case draw results are needed before the end of the frame
- L420 `endRenderPass()`
- L424 `endRenderPass(commandBuffer)`
- L439 `beginRendering(renderPass, framebuffer)`
- L455 `addUsedPipeline(pipeline)`
- L459 `removeUsedPipeline(pipeline)`
- L463 `waitFences()`
- L470 `resetDescriptors()`
- L480 `waitForSwapChain()`
- L497 `recreateSwapChain()`
- L534 `cleanUpResources()`
- L548 `destroySyncObjects()`
- L556 `addOnResizeCallback(runnable)`
- L560 `bindGraphicsPipeline(pipeline)`
- L576 `uploadAndBindUBOs(pipeline)`
- L581 `pushConstants(pipeline)`
- L596 `getBoundPipeline()`
- L600 `setBoundFramebuffer(framebuffer)`
- L604 `getBoundFramebuffer()`
- L608 `setBoundRenderPass(boundRenderPass)`
- L612 `getBoundRenderPass()`
- L616 `setMainPass(mainPass)`
- L620 `getMainPass()`
- L624 `getSwapChain()`
- L629 `forgetPipeline()` — Other work was recorded between two render passes (docs/base): the next draw binds its pipeline again.
- L635 `resetDynamicState(commandBuffer)`
- L641 `setDepthBias(constant, slope)`
- L647 `clearAttachments(v)`
- L655 `clearAttachments(v, width, height)`
- L714 `setInvertedViewport(x, y, width, height)`
- L718 `resetViewport()`
- L725 `setViewportState(x, y, width, height)`
- L729 `setViewport(x, y, width, height)`
- L735 `setViewport(x, y, width, height, stack)`
- L750 `setScissor(x, y, width, height)`
- L767 `resetScissor()`
- L777 `pushDebugSection(s)`
- L791 `popDebugSection()`
- L799 `popPushDebugSection(s)`
- L804 `getFramesNum()`
- L808 `getCommandBuffer()`
- L812 `isRecording()`
- L816 `scheduleSwapChainUpdate()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/Synchronization.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `Synchronization` — Upload command buffers and when they may be reused.
- L32 class `Epoch`
- L36 `waitAndRecycle()`
- L49 `setEpochs(count)` — At start and when the number of frames in flight changes (device idle).
- L56 `epoch()`
- L61 `addOrdered(commandBuffer)` — An upload submitted to the graphics queue: ordered before the frame by the queue itself.
- L66 `whenUploadsDone(r)` — Runs once the uploads recorded so far have finished on the GPU (a temporary staging buffer's free).
- L71 `endFrame()` — Before the frame is submitted.
- L77 `Synchronization(allocSize)`
- L81 `addCommandBuffer(commandBuffer)`
- L86 `addFence(fence)`
- L95 `waitFences()` — Waits for every upload submitted so far.
- L100 `waitTransfers()`
- L117 `waitFence(fence)`
- L123 `checkFenceStatus(fence)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/SystemInfo.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `SystemInfo`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/VRenderSystem.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `VRenderSystem`
- L62 `initRenderer()`
- L66 `getScreenSize()`
- L71 `updateScreenSize()`
- L78 `setWindow(window)`
- L82 `getModelOffset()`
- L86 `maxSupportedTextureSize()`
- L90 `applyMVP(MV, P)`
- L96 `applyModelViewMatrix(mat)`
- L100 `applyProjectionMatrix(mat)`
- L106 `calculateMVP()`
- L111 `setTextureMatrix(mat)`
- L115 `getTextureMatrix()`
- L119 `getModelViewMatrix()`
- L123 `getProjectionMatrix()`
- L127 `getMVP()`
- L131 `setModelOffset(x, y, z)`
- L138 `setShaderColor(f1, f2, f3, f4)`
- L142 `setShaderFogColor(f1, f2, f3, f4)`
- L146 `getShaderColor()`
- L150 `getShaderFogColor()`
- L154 `setClearColor(f1, f2, f3, f4)`
- L158 `clear(mask)`
- L162 `clearDepth(depth)`
- L168 `disableDepthTest()`
- L172 `depthMask(b)`
- L176 `setPrimitiveTopologyGL(mode)`
- L184 `setPolygonModeGL(mode)`
- L193 `setLineWidth(width)`
- L199 `colorMask(b, b1, b2, b3)`
- L203 `getColorMask()`
- L207 `enableDepthTest()`
- L211 `enableCull()`
- L215 `disableCull()`
- L219 `depthFunc(depthFun)`
- L223 `enableBlend()`
- L227 `disableBlend()`
- L231 `blendFunc(srcFactor, dstFactor)`
- L235 `blendFuncSeparate(srcFactorRGB, dstFactorRGB, srcFactor...)`
- L239 `blendOp(op)`
- L243 `enableColorLogicOp()`
- L247 `disableColorLogicOp()`
- L251 `logicOp(glLogicOp)`
- L255 `polygonOffset(slope, biasConstant)`
- L264 `enablePolygonOffset()`
- L271 `disablePolygonOffset()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/Vulkan.java`
Upstream VulkanMod.
<!-- auto -->
- L39 class `Vulkan`
- L63 `getRequiredExtensionSet()`
- L73 `debugCallback(messageSeverity, messageType, pCallba...)`
- L95 `createDebugUtilsMessengerEXT(instance, createInfo)`
- L105 `destroyDebugUtilsMessengerEXT(instance, debugMessenger, allocationC...)`
- L113 `getVkDevice()`
- L117 `getAllocator()`
- L138 `initVulkan(window)`
- L157 `createStagingBuffers()`
- L171 `setupDepthFormat()`
- L176 `waitIdle()` — The only way to wait for the whole device: a presenter that shows frames from its own thread is let finish ...
- L181 `cleanUp()`
- L210 `freeStagingBuffers()`
- L214 `createInstance()`
- L264 `checkValidationLayerSupport()`
- L284 `populateDebugMessengerCreateInfo(debugCreateInfo)`
- L293 `setupDebugMessenger()`
- L314 `setDebugLabel(stack, objectType, handle, label)`
- L325 `createSurface(handle)`
- L339 `createVma()`
- L363 `createCommandPool()`
- L384 `withDlss(names, stack)` — The game's instance extensions and, with NVIDIA's files there, those DLSS wants.
- L392 `getRequiredInstanceExtensions()`
- L412 `checkResult(result, errorMessage)`
- L418 `setVsync(b)`
- L426 `getDefaultDepthFormat()`
- L430 `getSurface()`
- L434 `getCommandPool()`
- L438 `getStagingBuffer()`
- L442 `getDevice()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/device/`

### `src/main/java/net/vulkanmod/vulkan/device/Device.java`
Upstream VulkanMod.
<!-- auto -->
- L21 class `Device`
- L39 `Device(device)`
- L72 `decodeVendor(i)`
- L83 `decDefVersion(v)`
- L90 `decodeDvrVersion(v, i)` — 0x10DE = Nvidia: https://pcisig.com/membership/member-companies?combine=Nvidia https://registry.khronos.org...
- L102 `decIntelVersion(v)` — Source: https://www.intel.com/content/www/us/en/support/articles/000005654/graphics.html Won't Work with ol...
- L107 `decodeNvidia(v)`
- L111 `getVkVer()`
- L123 `getUnsupportedExtensions(requiredExtensions)`
- L145 `isDrawIndirectSupported()`
- L151 `isAMD()` — Added these to allow detecting GPU vendor, to allow handling vendor specific circumstances: (e.g. such as i...
- L155 `isNvidia()`
- L159 `isIntel()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/device/DeviceManager.java`
Upstream VulkanMod.
<!-- auto -->
- L29 class `DeviceManager`
- L48 `init(instance)`
- L59 `getAvailableDevices(instance)`
- L87 `getSuitableDevices(instance)`
- L100 `pickPhysicalDevice()`
- L123 `autoPickDevice()`
- L156 `createLogicalDevice()`
- L257 `getRequiredExtensions()`
- L276 `isDeviceSuitable(device)`
- L301 `getAvailableExtension(stack, device)`
- L313 `findDepthFormat(use24BitsDepthFormat)` — Use the optimal most performant depth format for the specific GPU Nvidia performs best with 24 bit depth, w...
- L324 `findSupportedFormat(tiling, features, formatCandidates)`
- L345 `getAvailableDevicesInfo()`
- L375 `destroy()`
- L383 `getGraphicsQueue()`
- L387 `getPresentQueue()`
- L391 `getTransferQueue()`
- L395 `getComputeQueue()`
- L399 `querySurfaceProperties(device, stack)`
- L426 class `SurfaceProperties`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/framebuffer/`

### `src/main/java/net/vulkanmod/vulkan/framebuffer/Framebuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `Framebuffer`
- L39 `Framebuffer()` — SwapChain
- L41 `Framebuffer(builder)`
- L59 `createImages()`
- L78 `resize(newWidth, newHeight)`
- L87 `createFramebuffer(renderPass)`
- L118 `beginRenderPass(commandBuffer, renderPass, stack)`
- L133 `getFramebufferId(renderPass)`
- L137 `viewport(stack)`
- L149 `scissor(stack)`
- L157 `cleanUp()`
- L161 `cleanUp(cleanImages)`
- L175 `vkDestroyFramebuffer(device, id, null)`
- L182 `getDepthImageView()`
- L186 `getDepthAttachment()`
- L190 `getColorAttachment()`
- L194 `getWidth()`
- L198 `getHeight()`
- L202 `getFormat()`
- L206 `getDepthFormat()`
- L210 `builder(width, height, colorAttachments, hasD...)`
- L214 `builder(colorAttachment, depthAttachment)`
- L218 class `Builder`
- L233 `Builder(width, height, colorAttachments, hasD...)`
- L251 `Builder(colorAttachment, depthAttachment)`
- L268 `build()`
- L272 `setFormat(format)`
- L278 `setLinearFiltering(b)`
- L284 `setDepthLinearFiltering(b)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/framebuffer/RenderPass.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `RenderPass`
- L23 `RenderPass(framebuffer, colorAttachmentInfo, dep...)`
- L42 `createRenderPass()`
- L137 `beginRenderPass(commandBuffer, framebufferId, stack)`
- L167 `endRenderPass(commandBuffer)`
- L179 `beginDynamicRendering(commandBuffer, stack)`
- L222 `endDynamicRendering(commandBuffer)`
- L226 `getFramebuffer()`
- L230 `cleanUp()`
- L239 `getId()`
- L243 class `AttachmentInfo`
- L250 `AttachmentInfo(type, format)`
- L259 `setOps(loadOp, storeOp)`
- L266 `setLoadOp(loadOp)`
- L272 `setFinalLayout(finalLayout)`
- L278 enum `Type`
- L290 `builder(framebuffer)`
- L294 class `Builder`
- L299 `Builder(framebuffer)`
- L308 `build()`
- L312 `setLoadOp(loadOp)`
- L324 `getColorAttachmentInfo()`
- L328 `getDepthAttachmentInfo()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/framebuffer/SwapChain.java`
Upstream VulkanMod.
<!-- auto -->
- L30 class `SwapChain`
- L43 `SwapChain()`
- L53 `recreate()`
- L67 `createSwapChain()`
- L170 `createFramebuffers(renderPass)`
- L200 `createDepthResources()`
- L208 `getFramebufferId(renderPass)`
- L213 `cleanUp()`
- L227 `getId()`
- L231 `getImages()`
- L235 `getImageId(i)`
- L239 `getExtent()`
- L243 `getDepthAttachment()`
- L247 `getColorAttachment()`
- L251 `getImageView(i)`
- L255 `getFormat(availableFormats)`
- L274 `getPresentMode(availablePresentModes)`
- L291 `getDisplayModeString(requestedMode)`
- L300 `getExtent(capabilities)`
- L323 `checkPresentMode(requestedModes)`
- L337 `isVsync()`
- L341 `setVsync(vsync)`
- L345 `getImagesNum()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/memory/`

### `src/main/java/net/vulkanmod/vulkan/memory/MemoryManager.java`
Upstream VulkanMod.
<!-- auto -->
- L31 class `MemoryManager`
- L57 `getInstance()`
- L61 `createInstance(frames)`
- L67 `MemoryManager()`
- L84 `initFrame(frame)`
- L92 `setCurrentFrame(frame)`
- L97 `freeAllBuffers()`
- L107 `freeLeftovers()` — At exit only: destroy whatever nobody freed, such as the game's GL textures (docs/base).
- L112 `createBuffer(size, usage, properties, pBuffer, pBu...)`
- L135 `createBuffer(buffer, size, usage, properties)`
- L158 `createImage(width, height, mipLevels, format, til...)`
- L193 `addImage(image)`
- L199 `MapAndCopy(allocation, consumer)`
- L209 `Map(allocation)`
- L217 `freeBuffer(buffer, allocation)`
- L223 `freeBuffer(bufferInfo)`
- L236 `freeImage(imageId, allocation)`
- L243 `addToFreeable(buffer)`
- L254 `addToFreeable(image)`
- L258 `addFrameOp(runnable)`
- L262 `doFrameOps(frame)`
- L270 `freeBuffers(frame)`
- L283 `freeImages(frame)`
- L297 `checkBuffer(bufferInfo)`
- L303 `freeSegments(frame)`
- L313 `addToFreeSegment(areaBuffer, offset)`
- L317 `getNativeMemoryMB()`
- L321 `getAllocatedDeviceMemoryMB()`
- L325 `getDeviceMemoryMB()`
- L329 `bytesInMb(bytes)`
- L333 `getHeapStats()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/MemoryType.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `MemoryType`
- L14 `MemoryType(type, vkMemoryType, vkMemoryHeap)`
- L20 `createBuffer(buffer, size)`
- L22 `copyToBuffer(buffer, src, size, srcOffset, dstOffset)`
- L24 `copyFromBuffer(buffer, bufferSize, byteBuffer)`
- L26 `mappable()`
- L28 `getType()`
- L32 enum `Type`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/MemoryTypes.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `MemoryTypes`
- L20 `createMemoryTypes()`
- L61 class `DeviceLocalMemory`
- L63 `DeviceLocalMemory(vkMemoryType, vkMemoryHeap)`
- L68 `createBuffer(buffer, size)`
- L75 `copyToBuffer(buffer, src, size, srcOffset, dstOffset)`
- L83 `copyFromBuffer(buffer, bufferSize, byteBuffer)`
- L87 `copyBuffer(src, dst)`
- L96 `mappable()`
- L101 class `MappableMemory`
- L103 `MappableMemory(type, vkMemoryType, vkMemoryHeap)`
- L108 `copyToBuffer(buffer, src, size, srcOffset, dstOffset)`
- L113 `copyFromBuffer(buffer, size, byteBuffer)`
- L119 `mappable()`
- L124 class `HostCoherentMemory`
- L126 `HostCoherentMemory(vkMemoryType, vkMemoryHeap)`
- L131 `createBuffer(buffer, size)`
- L139 class `HostLocalFallbackMemory`
- L141 `HostLocalFallbackMemory(vkMemoryType, vkMemoryHeap)`
- L146 `createBuffer(buffer, size)`
- L153 class `DeviceMappableMemory`
- L155 `DeviceMappableMemory(vkMemoryType, vkMemoryHeap)`
- L160 `createBuffer(buffer, size)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/memory/buffer/`

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/Buffer.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `Buffer`
- L21 `Buffer(usage, type)`
- L26 `createBuffer(bufferSize)`
- L34 `resizeBuffer(newSize)`
- L39 `copyBuffer(byteBuffer, size)`
- L49 `copyBuffer(byteBuffer, size, dstOffset)`
- L59 `scheduleFree()`
- L63 `reset()`
- L67 `getAllocation()`
- L71 `getUsedBytes()`
- L75 `getOffset()`
- L79 `getId()`
- L83 `getBufferSize()`
- L87 `getDataPtr()`
- L91 `setBufferSize(size)`
- L95 `setId(id)`
- L99 `setAllocation(allocation)`
- L103 `getBufferInfo()`
- L107 record `BufferInfo`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/IndexBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L7 class `IndexBuffer`
- L11 `IndexBuffer(size, type)`
- L15 `IndexBuffer(size, type, indexType)`
- L22 enum `IndexType`
- L23 `UINT16(2, VK_INDEX_TYPE_UINT16)`
- L29 `IndexType(size, value)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/IndirectBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `IndirectBuffer`
- L18 `IndirectBuffer(size, type)`
- L23 `recordCopyCmd(byteBuffer)`
- L47 `submitUploads()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/StagingBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `StagingBuffer`
- L18 `StagingBuffer()`
- L22 `StagingBuffer(size)`
- L27 `copyBuffer(size, byteBuffer)`
- L31 `copyBuffer(size, scrPtr)`
- L46 `align(alignment)`
- L57 `submitUploads()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/UniformBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `UniformBuffer`
- L12 `getAlignedSize(uploadSize)`
- L16 `UniformBuffer(size, memoryType)`
- L21 `checkCapacity(size)`
- L27 `updateOffset(alignedSize)`
- L31 `getPointer()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/VertexBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `VertexBuffer`
- L10 `VertexBuffer(size)`
- L14 `VertexBuffer(size, type)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/memory/buffer/index/`

### `src/main/java/net/vulkanmod/vulkan/memory/buffer/index/AutoIndexBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `AutoIndexBuffer`
- L20 `AutoIndexBuffer(vertexCount, type)`
- L26 `createIndexBuffer(vertexCount)`
- L60 `checkCapacity(vertexCount)`
- L71 `getIndexBuffer()`
- L73 `freeBuffer()`
- L76 `getIndexCount(vertexCount)`
- L80 `getIndexCount(drawType, vertexCount)`
- L95 `maxVertexCount(drawType, maxIndexCount)`
- L103 `genQuadIndices(vertexCount)`
- L125 `genIntQuadIndices(vertexCount)`
- L147 `genLinesIndices(vertexCount)`
- L169 `genTriangleFanIndices(vertexCount)`
- L186 `genTriangleStripIndices(vertexCount)`
- L204 `genDebugLineStripIndices(vertexCount)`
- L221 `roundUpToDivisible(n, d)`
- L225 enum `DrawType`
- L226 `QUADS(7)`
- L227 `TRIANGLE_FAN(6)`
- L228 `TRIANGLE_STRIP(5)`
- L229 `DEBUG_LINE_STRIP(4)`
- L230 `DEBUG_LINES(3)`
- L231 `LINES(1)`
- L235 `DrawType(n)`
- L239 `getQuadIndexCount(vertexCount)`
- L243 `getTriangleStripIndexCount(vertexCount)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/pass/`

### `src/main/java/net/vulkanmod/vulkan/pass/DefaultMainPass.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `DefaultMainPass`
- L22 `create()`
- L34 `DefaultMainPass()`
- L42 `createRenderPasses()`
- L60 `begin(commandBuffer, stack)`
- L76 `end(commandBuffer)`
- L92 `cleanUp()`
- L98 `onResize()`
- L102 `rebindMainTarget()`
- L120 `bindAsTexture()`
- L137 `getColorAttachment()`
- L141 `createSwapChainTextures()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/pass/MainPass.java`
Upstream VulkanMod.
<!-- auto -->
- L7 interface `MainPass`
- L9 `begin(commandBuffer, stack)`
- L11 `end(commandBuffer)`
- L13 `cleanUp()`
- L15 `onResize()`
- L17 `mainTargetBindWrite()`
- L19 `mainTargetUnbindWrite()`
- L21 `rebindMainTarget()`
- L23 `bindAsTexture()`
- L25 `getColorAttachment()`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/queue/`

### `src/main/java/net/vulkanmod/vulkan/queue/CommandPool.java`
Upstream VulkanMod.
<!-- auto -->
- L16 class `CommandPool`
- L103 class `CommandBuffer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/queue/ComputeQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `ComputeQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/queue/GraphicsQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `GraphicsQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/queue/PresentQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `PresentQueue`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/queue/Queue.java`
Upstream VulkanMod.
<!-- auto -->
- L20 class `Queue`
- L73 enum `Family`
- L194 class `QueueFamilyIndices`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/queue/TransferQueue.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `TransferQueue`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/shader/`

### `src/main/java/net/vulkanmod/vulkan/shader/GraphicsPipeline.java`
Upstream VulkanMod.
<!-- auto -->
- L23 class `GraphicsPipeline`
- L32 `GraphicsPipeline(builder)`
- L55 `getHandle(state)`
- L59 `createGraphicsPipeline(state)`
- L79 — > VERTEX STAGE <
- L86 — > ASSEMBLY STAGE <
- L95 — > VIEWPORT & SCISSOR
- L103 — > RASTERIZATION STAGE <
- L118 — > MULTISAMPLING <
- L125 — > DEPTH TEST <
- L137 — > COLOR BLENDING <
- L162 — > DYNAMIC STATES <
- L214 `createShaderModules(vertSpirv, fragSpirv)`
- L219 `cleanUp()`
- L239 class `VertexInputDescription`
- L243 `VertexInputDescription(vertexFormat)`
- L248 `cleanUp()`
- L254 `getBindingDescription(vertexFormat)`
- L264 `getAttributeDescriptions(vertexFormat)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/Pipeline.java`
Upstream VulkanMod.
<!-- auto -->
- L43 class `Pipeline`
- L49 `createPipelineCache()`
- L65 `destroyPipelineCache()`
- L69 `recreateDescriptorSets(frames)`
- L87 `Pipeline(name)`
- L91 `createDescriptorSetLayout()`
- L129 `createPipelineLayout()`
- L131 — > PIPELINE LAYOUT CREATION <
- L156 `createDescriptorSets(frames)`
- L163 `scheduleCleanUp()`
- L167 `cleanUp()`
- L169 `destroyDescriptorSets()`
- L177 `getManualUBO()`
- L181 `resetDescriptorPool(i)`
- L187 `getPushConstants()`
- L191 `getLayout()`
- L195 `getImageDescriptors()`
- L199 `bindDescriptorSets(commandBuffer, frame)`
- L204 `bindDescriptorSets(commandBuffer, uniformBuffer, frame)`
- L208 `createShaderModule(spirvCode)`
- L227 class `DescriptorSets`
- L239 `DescriptorSets(pipeline)`
- L253 `bindSets(commandBuffer, uniformBuffer, bindPoint)`
- L264 `updateUniforms(globalUB)`
- L285 `needsUpdate(uniformBuffer)`
- L318 `checkPoolSize(stack)`
- L331 `updateDescriptorSet(stack, uniformBuffer)`
- L406 `createDescriptorSets(stack)`
- L427 `createDescriptorPool(stack)`
- L467 `resetIdx()`
- L471 `cleanUp()`
- L480 class `Builder`
- L496 `Builder(vertexFormat, path)`
- L501 `Builder(vertexFormat)`
- L505 `Builder()`
- L509 `createGraphicsPipeline()`
- L520 `setUniforms(UBOs, imageDescriptors)`
- L525 `setSPIRVs(vertShaderSPIRV, fragShaderSPIRV)`
- L530 `compileShaders(name, vsh, fsh)`
- L535 `setVertShaderSPIRV(vertShaderSPIRV)`
- L539 `setFragShaderSPIRV(fragShaderSPIRV)`
- L543 `parseBindings(jsonObject)`
- L573 `setUniformSupplierGetter(Function<Uniform.Info, uniformSupplie...)`
- L577 `parseUboNode(jsonelement)`
- L621 `parseManualUboNode(jsonelement)`
- L633 `parseSamplerNode(jsonelement)`
- L642 `parsePushConstantNode(jsonArray)`
- L661 `getStageFromString(s)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/PipelineState.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `PipelineState`
- L21 `getCurrentPipelineState(renderPass)`
- L34 `getBlendState()`
- L38 `getAssemblyRasterState()`
- L42 `getDepthState()`
- L53 `getLogicOpState()`
- L71 `PipelineState(assemblyRasterState, blendState, dept...)`
- L82 `checkEquals(assemblyRasterState, blendState, dept...)`
- L91 `equals(o)`
- L105 `hashCode()`
- L109 `defaultBlendInfo()`
- L114 class `BlendInfo`
- L122 `BlendInfo(enabled, srcRgbFactor, dstRgbFactor, ...)`
- L132 `setBlendFunction(sourceFactor, destFactor)`
- L139 `setBlendFuncSeparate(srcRgb, dstRgb)`
- L148 `setBlendFunction(sourceFactor, destFactor)` — gl to Vulkan conversion
- L156 `setBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha)` — gl to Vulkan conversion
- L163 `setBlendOp(i)`
- L168 `createBlendState()`
- L172 `glToVulkanBlendOp(value)`
- L190 `glToVulkanBlendFactor(value)`
- L222 class `BlendState`
- L234 `getState(blendInfo)`
- L246 `enable(i)`
- L250 `encode(i, offset, mask)`
- L254 `decode(i, offset, bits)`
- L258 `getSrcRgbFactor(s)`
- L262 `getDstRgbFactor(s)`
- L266 `getSrcAlphaFactor(s)`
- L270 `getDstAlphaFactor(s)`
- L274 `blendOp(state)`
- L280 class `LogicOpState`
- L286 `enable(i)`
- L290 `encodeLogicOpFun(glFun)`
- L296 `decodeFun(state)`
- L300 `glToVulkan(f)`
- L311 class `AssemblyRasterState`
- L322 `encode(cull, topology, polygonMode)`
- L329 `decodeTopology(state)`
- L333 `decodePolygonMode(state)`
- L337 `decodeCullMode(state)`
- L342 class `ColorMask`
- L344 `getColorMask(r, g, b, a)`
- L353 class `DepthState`
- L360 `depthTest(i)`
- L364 `depthMask(i)`
- L368 `encodeDepthFun(glFun)`
- L374 `decodeDepthFun(state)`
- L378 `glToVulkan(value)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/SPIRVUtils.java`
Upstream VulkanMod.
<!-- auto -->
- L24 class `SPIRVUtils`
- L42 `initCompiler()`
- L68 `addIncludePath(path)`
- L75 `compileShader(filename, source, shaderKind)`
- L102 enum `ShaderKind`
- L103 `VERTEX_SHADER(shaderc_glsl_vertex_shader)`
- L104 `GEOMETRY_SHADER(shaderc_glsl_geometry_shader)`
- L105 `FRAGMENT_SHADER(shaderc_glsl_fragment_shader)`
- L110 `ShaderKind(kind)`
- L115 class `ShaderIncluder`
- L120 `invoke(user_data, requested_source, type, re...)`
- L149 class `ShaderReleaser` — TODO: Don't actually need the Releaser at all, (MemoryStack frees this for us) But ShaderC won't let us cre...
- L152 `invoke(user_data, include_result)`
- L157 class `SPIRV`
- L162 `SPIRV(handle, bytecode)`
- L167 `bytecode()`
- L172 `free()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/Uniforms.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `Uniforms`
- L21 `setupDefaultUniforms()`
- L58 `getUniformSupplier(type, name)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/shader/converter/`

### `src/main/java/net/vulkanmod/vulkan/shader/converter/CodeParser.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `CodeParser`
- L15 `parseCodeLine(line)`
- L76 `checkTokenMapping(token)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/converter/GlslConverter.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `GlslConverter`
- L19 `process(vertShader, fragShader)`
- L48 `processShaderFile(stage, shader)`
- L111 `charOccurences(s, c)`
- L122 `parseLine(line)`
- L165 `feedToken(token)`
- L172 `setShaderStage(shaderStage)`
- L178 `createUBO()`
- L182 `getSamplerList()`
- L186 `getVshConverted()`
- L190 `getFshConverted()`
- L194 enum `ShaderStage`
- L199 enum `State`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/converter/InputOutputParser.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `InputOutputParser`
- L25 `InputOutputParser(converterInstance)`
- L29 `parseToken(token)`
- L64 `resetState()`
- L70 `createInOutCode()`
- L101 `setShaderStage(shaderStage)`
- L105 record `Attribute`
- L107 class `AttributeSet`
- L111 `add(type, name)`
- L116 `contains(type, name)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/converter/UniformParser.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `UniformParser`
- L24 `UniformParser(converterInstance)`
- L32 `parseToken(token)`
- L62 `setCurrentUniforms(shaderStage)`
- L66 `resetSate()`
- L72 `createUniformsCode()`
- L85 `createSamplersCode(shaderStage)`
- L99 `createUBO()`
- L115 `createSamplerList()`
- L131 `removeSemicolon(s)`
- L138 `getGlobalUniforms()`
- L142 `getSamplers()`
- L146 record `Uniform`
- L149 class `StageUniforms`
- L153 enum `State`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/shader/descriptor/`

### `src/main/java/net/vulkanmod/vulkan/shader/descriptor/Descriptor.java`
Upstream VulkanMod.
<!-- auto -->
- L3 interface `Descriptor`
- L5 `getBinding()`
- L7 `getType()`
- L9 `getStages()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/descriptor/ImageDescriptor.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `ImageDescriptor`
- L22 `ImageDescriptor(binding, type, name, imageIdx)`
- L26 `ImageDescriptor(binding, type, name, imageIdx, isStor...)`
- L39 `getBinding()`
- L44 `getType()`
- L49 `getStages()`
- L53 `setLayout(layout)`
- L58 `getLayout()`
- L62 `setMipLevel(mipLevel)`
- L66 `getMipLevel()`
- L70 `getImage()`
- L74 `getImageView(image)`
- L85 class `State`
- L88 `State(imageView, sampler)`
- L92 `set(imageView, sampler)`
- L97 `isCurrentState(imageView, sampler)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/descriptor/ManualUBO.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `ManualUBO`
- L12 `ManualUBO(binding, type, size)`
- L17 `update(ptr)`
- L23 `setSrc(ptr, size)`
- L28 `setUpdate(update)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/descriptor/UBO.java`
Upstream VulkanMod.
<!-- auto -->
- L11 class `UBO`
- L17 `UBO(binding, stages, size, infoList)`
- L23 `getBinding()`
- L28 `getType()`
- L32 `getStages()`
- L36 `getUniformBuffer()`
- L40 `setUniformBuffer(uniformBuffer)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/shader/layout/`

### `src/main/java/net/vulkanmod/vulkan/shader/layout/AlignedStruct.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `AlignedStruct`
- L39 class `Builder`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/layout/Mat3.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `Mat3`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/layout/PushConstants.java`
Upstream VulkanMod.
<!-- auto -->
- L5 class `PushConstants`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/layout/Uniform.java`
Upstream VulkanMod.
<!-- auto -->
- L9 class `Uniform`
- L98 class `Info`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/layout/Vec1f.java`
Upstream VulkanMod.
<!-- auto -->
- L8 class `Vec1f`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/shader/layout/Vec1i.java`
Upstream VulkanMod.
<!-- auto -->
- L10 class `Vec1i`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/texture/`

### `src/main/java/net/vulkanmod/vulkan/texture/ImageUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `ImageUtil`
- L20 `copyBufferToImageCmd(stack, commandBuffer, buffer, image)`
- L37 `downloadTexture(image, ptr)`
- L65 `copyImageToBuffer(image, buffer, mipLevel)`
- L82 `copyImageToBufferCmd(stack, commandBuffer, buffer, image)`
- L99 `blitFramebuffer(dstImage, srcX0, srcY0, srcX1, srcY1,...)`
- L137 `generateMipmaps(image)`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/texture/SamplerManager.java`
Upstream VulkanMod.
<!-- auto -->
- L19 class `SamplerManager`
- L24 `getTextureSampler(maxLod, flags)`
- L36 `createTextureSampler(maxLod, flags)`
- L104 `cleanUp()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/texture/VTextureSelector.java`
Upstream VulkanMod.
<!-- auto -->
- L12 class `VTextureSelector`
- L23 `bindTexture(texture)`
- L27 `bindTexture(i, texture)`
- L37 `bindImage(i, texture, level)`
- L47 `uploadSubTexture(mipLevel, width, height, xOffset, yOf...)`
- L56 `getTextureIdx(name)`
- L70 `bindShaderTextures(pipeline)`
- L88 `getImage(i)`
- L92 `setLightTexture(texture)`
- L96 `setOverlayTexture(texture)`
- L100 `setActiveTexture(activeTexture)`
- L109 `getBoundTexture()`
- L113 `getBoundTexture(i)`
- L117 `getWhiteTexture()`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/texture/VulkanImage.java`
Upstream VulkanMod.
<!-- auto -->
- L27 class `VulkanImage`
- L53 `VulkanImage(name, id, format, mipLevels, width, h...)` — Used for already allocated images e.g. swap chain images
- L71 `VulkanImage(builder)`
- L84 `createTextureImage(builder)`
- L103 `createDepthImage(format, width, height, usage, blur, c...)`
- L114 `createWhiteTexture()`
- L132 `createImage()`
- L155 `getAspect(format)`
- L167 `isDepthFormat(format)`
- L176 `createImageView(image, format, aspectFlags, mipLevels)`
- L180 `createImageView(image, format, aspectFlags, baseMipLe...)`
- L205 `uploadSubTextureAsync(mipLevel, width, height, xOffset, yOf...)`
- L211 `uploadSubTextureAsync(mipLevel, width, height, xOffset, yOf...)`
- L241 `transferDstLayout(stack, commandBuffer)`
- L245 `readOnlyLayout()`
- L262 `readOnlyLayout(stack, commandBuffer)`
- L266 `updateTextureSampler(blur, clamp, mipmaps)`
- L274 `updateTextureSampler(flags)`
- L278 `updateTextureSampler(maxLod, flags)`
- L282 `transitionImageLayout(stack, commandBuffer, newLayout)`
- L286 `transitionImageLayout(stack, commandBuffer, image, newLayout)`
- L349 `transitionLayout(stack, commandBuffer, image, image.cu...)`
- L353 `transitionLayout(stack, commandBuffer, image, oldLayou...)`
- L355 `transitionLayout(stack, commandBuffer, image, 0, oldLa...)`
- L359 `transitionLayout(stack, commandBuffer, image, baseLeve...)`
- L380 `vkCmdPipelineBarrier(commandBuffer)`
- L390 `hasStencilComponent(format)`
- L394 `free()`
- L398 `doFree()`
- L413 `getCurrentLayout()`
- L417 `setCurrentLayout(currentLayout)`
- L421 `getId()`
- L425 `getAllocation()`
- L429 `getImageView()`
- L433 `getLevelImageView(i)`
- L437 `getLevelImageViews()`
- L441 `getSampler()`
- L445 `builder(width, height)`
- L449 class `Builder`
- L463 `Builder(width, height)`
- L468 `setName(name)`
- L473 `setFormat(format)`
- L478 `setMipLevels(n)`
- L487 `setUsage(usage)`
- L492 `addUsage(usage)`
- L497 `setLinearFiltering(b)`
- L502 `setClamp(b)`
- L507 `setSamplerReductionModeMin()`
- L512 `setLevelViews(b)`
- L517 `createVulkanImage()`
- L523 `formatSize(format)`
<!-- /auto -->

## `src/main/java/net/vulkanmod/vulkan/util/`

### `src/main/java/net/vulkanmod/vulkan/util/ColorUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L6 class `ColorUtil`
- L23 class `ARGB`
- L65 class `RGBA`
- L107 interface `ColorConsumer`
- L135 class `DefaultColorConsumer`
- L153 class `GammaColorConsumer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/util/DrawUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L18 class `DrawUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/util/MappedBuffer.java`
Upstream VulkanMod.
<!-- auto -->
- L7 class `MappedBuffer`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/util/Pair.java`
Upstream VulkanMod.
<!-- auto -->
- L3 class `Pair`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/util/VUtil.java`
Upstream VulkanMod.
<!-- auto -->
- L15 class `VUtil`
<!-- /auto -->

### `src/main/java/net/vulkanmod/vulkan/util/VkResult.java`
Upstream VulkanMod.
<!-- auto -->
- L3 class `VkResult`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/halcyon/`

### `src/main/resources/assets/vulkanmod/halcyon/air_lay.comp`
Lays fog over the picture: distant fog walked per pixel, the first 256 blocks from the near grid.
<!-- auto -->
- L7 binding 0: sampler3D `nearAir`
- L8 binding 1: sampler3D `air`
- L9 binding 2: sampler2D `gHitT`
- L10 binding 3: sampler2D `fogMap`
- L11 binding 4: sampler2D `hazeSun`
- L12 binding 5: sampler3D `cloudLight`
- L13 binding 6: sampler2D `transLut`
- L14 binding 7: image2D `colour`
- L15 binding 8: uniform `SkyParams`
- L17 include skycommon.glsl
- L18 include skylookup.glsl
- L19 include farparams.glsl
- L20 push constants
- L21 include airgrid.glsl
- L22 include airslices.glsl
- L23 include cloudshade.glsl
- L24 include hazeshadow.glsl
- L25 include skypicture.glsl
- L26 include neargrid.glsl
- L28 include fog.glsl
- L38 `below(d, from, to)` — Where a ray lies lower than any fog: from x to y blocks.
- L45 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/airgrid.glsl`
Size and layers of the haze grid.
<!-- auto -->
- L5 `airRoundAt(d)`
- L10 `airRoundWay(at)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/airslices.glsl`
Where the slices of the haze end along a ray, closer together toward the ground when looking down from high up (`airWay`, `airSliceEnd`, `airSlice`).
<!-- auto -->
- L13 `airSliceEnd(way, s)`
- L18 `airSlice(d, t)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/celestial.glsl`
What a ray that leaves the world sees: sun, corona, moon, planets, stars, Milky Way. `docs/plans/M3/astronomy.md`.
<!-- auto -->
- L4 binding 33: buffer `Stars`
- L5 binding 34: sampler2D `milkyWay`
- L6 binding 35: sampler2D `moonMap`
- L15 `starSky(d)` — The sky behind the air along d, per lux and cd/m2.
- L46 `celestial(d, skyLum, eye)` — skyLum: the air's own light along d.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud.glsl`
What cloud there is at a place: maps, lean, table, billows, detail.
<!-- auto -->
- L11 `cloudRead(of, p, l)`
- L20 `cloudPlace(at)`
- L31 `cloudShape(s, h, inst, lid)` — The table of shapes: density, fray, billow.
- L37 `cloudDensity(at, c, fine)` — How thick the cloud is at a place, 1 / block.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_build.comp`
The clouds' half-size picture from one ray in four and the last picture.
<!-- auto -->
- L6 binding 0: sampler2D `rays`
- L7 binding 1: sampler2D `raysFar`
- L8 binding 2: sampler2D `last`
- L9 binding 3: sampler2D `lastFar`
- L10 binding 4: image2D `outLight`
- L11 binding 5: image2D `outFar`
- L12 include farparams.glsl
- L13 push constants
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_lay.comp`
Lays the clouds over the picture, before the upscaler.
<!-- auto -->
- L5 binding 0: sampler2D `cloudSeen`
- L6 binding 1: sampler2D `cloudFar`
- L7 binding 2: sampler2D `gHitT`
- L8 binding 3: sampler3D `air`
- L9 binding 4: sampler2D `skyViewLut`
- L10 binding 5: sampler2D `transLut`
- L11 binding 6: image2D `colour`
- L12 binding 7: image2D `gMotion`
- L13 binding 8: uniform `SkyParams`
- L14 include skycommon.glsl
- L15 include skylookup.glsl
- L16 include farparams.glsl
- L18 push constants
- L19 include airgrid.glsl
- L20 include airslices.glsl
- L28 `flashNoise(p)`
- L35 `hash(v)`
- L42 `crook(up, seed, size)` — How far aside a line with this seed runs at a height (0 its foot, 1 the cloud): kinks at four sizes.
- L52 `boltLit(d, pixel, near_)` — The bolt: a crooked line from the cloud down to its foot with two branches.
- L75 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_light.comp`
Volume of how much cloud lies toward the sun or moon.
<!-- auto -->
- L6 binding 0: sampler3D `cloudMapA`
- L7 binding 1: sampler3D `cloudMapB`
- L8 binding 2: sampler3D `cloudTable`
- L9 binding 3: sampler3D `cloudNoise`
- L10 binding 4: sampler3D `cloudLight`
- L11 binding 5: sampler3D `cloudMapC`
- L12 binding 6: sampler2DArray `veilFibres`
- L13 binding 7: sampler2DArray `veilCells`
- L14 binding 8: image3D `outLight`
- L15 include farparams.glsl
- L16 push constants
- L17 include cloudshade.glsl
- L18 include cloud.glsl
- L19 include veil.glsl
- L20 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_map.comp`
Maps of where clouds stand, three sizes around the eye.
<!-- auto -->
- L6 binding 0: sampler2D `flatNoise`
- L7 binding 1: sampler3D `cloudTable`
- L8 binding 2: sampler2D `weather0`
- L9 binding 3: sampler2D `weather1`
- L10 binding 4: image3D `outA`
- L11 binding 5: image3D `outB`
- L12 binding 6: image3D `outC`
- L13 include farparams.glsl
- L14 push constants
- L17 include weathermap.glsl
- L19 `shape(s, h, inst, lid)`
- L24 `cut(cover)`
- L32 `strength(p, a, w, thin)` — How strong the cloud is at a place.
- L44 `towerAt(p, y, a, lid, w)` — How solid a tower is at a height over a place, 0 to 1 (a, b, w: the weather there, as strength wants it).
- L50 `fedBy(p, a, lid, w, wind)` — Towers feed the layers above with their damp air: x around them the middle one closes, y the high one sprea...
- L74 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_march.comp`
Clouds along the camera's rays, with their light.
<!-- auto -->
- L7 binding 0: sampler2D `gHitT`
- L8 binding 1: sampler2D `fogMap`
- L9 binding 2: sampler3D `cloudNoise`
- L10 binding 3: image2D `outLight`
- L11 binding 4: image2D `outFar`
- L12 include farparams.glsl
- L13 push constants
- L15 include smoke.glsl
- L19 `smokeMarch(d, from, to, jitter, dist)` — Each step longer than the one before by the same share.
- L43 binding 0: sampler3D `cloudMapA`
- L44 binding 1: sampler3D `cloudMapB`
- L45 binding 2: sampler3D `cloudTable`
- L46 binding 3: sampler3D `cloudNoise`
- L47 binding 4: sampler3D `cloudLight`
- L48 binding 5: sampler2D `transLut`
- L49 binding 6: sampler2D `skyViewLut`
- L50 binding 7: sampler3D `air`
- L51 binding 8: sampler2D `gHitT`
- L52 binding 9: sampler2D `hazeSun`
- L53 binding 10: sampler3D `cloudMapC`
- L54 binding 11: sampler2DArray `veilFibres`
- L55 binding 12: sampler2DArray `veilCells`
- L56 binding 13: sampler2D `fogMap`
- L57 binding 14: image2D `outLight`
- L58 binding 15: image2D `outFar`
- L59 binding 16: uniform `SkyParams`
- L60 include skycommon.glsl
- L61 include skylookup.glsl
- L62 include farparams.glsl
- L63 include airgrid.glsl
- L64 push constants
- L66 include cloudshade.glsl
- L67 include cloud.glsl
- L68 include hazeshadow.glsl
- L69 include veil.glsl
- L70 include rainair.glsl
- L72 include fog.glsl
- L73 include cloudmarch.glsl
- L75 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_noise.comp`
Once: 3D noise of billows and detail.
<!-- auto -->
- L4 binding 0: image3D `outNoise`
- L5 `hash(p, seed)`
- L12 `slope(p, n, seed)`
- L17 `perlin(u, n, seed)`
- L30 `middle(u, n, seed)` — The square of the way to the nearest middle of a head: 1 - it is round on top and sharp in the hollows betw...
- L42 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloud_veil.comp`
Makes those patterns: noise drawn out along a bending way (FIBRES), or small puffs in rows.
<!-- auto -->
- L5 binding 0: image2DArray `outVeil`
- L6 push constants
- L9 `hash(p, seed)`
- L17 `perlin(u, n, seed)`
- L27 `value(u, way)` — x: threads, y: the soft bodies they lie in, drawn out along the same bending ways but less
- L42 `heads(u, n, seed)`
- L55 `value(u, way)`
- L63 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloudmarch.glsl`
The clouds along a ray, low ones marched, the middle and high layer laid in where the ray meets them; shared by cloud_march.comp and sky_picture.comp.
<!-- auto -->
- L9 `meets(Y, d, flat_)` — Where the ray is at a height: the first and the second time, -1 for never.
- L23 `lightAt(l, full, at)` — The sun or the moon where a cloud is, before the clouds: the higher and the nearer to where it set, the lon...
- L28 `answer(before, phase, up, inst, column)` — What a place in a cloud sends on of it.
- L45 `veilShine(at, before, half_, phaseS, phaseM, ri...)`
- L54 `ring(c)` — Light passing ice at 22 degrees and a little more is what most crystals send: a ring, red inside.
- L58 `highLayer(d, flat_, land, t)`
- L75 `middleSends(at, c, h, full, dens, wide, above)` — Around towers and under rain it is as grey below as they are (deep): there is far more cloud over it than t...
- L84 `middleWay(d, flat_, land, full)` — Where a ray is in the middle layer: from x to y blocks (y not beyond x: nowhere).
- L100 `middleLayer(d, flat_, a, b, full, jitter, t)` — A piece of that way.
- L129 `cloudSetup(d)` — The light on all clouds of a ray, once.
- L153 `cloudSends(at, p, spot)` — What a place in a low cloud sends on of the light that falls on it.
- L206 `rainOf(at, column)` — The rain of a place (x, z from the eye, y in the world) as the cloud map has it: how much mist it makes (mi...
- L217 `rainAround(y, full, sine)` — The sky's light from all sides on rain at a height: fogAround of fog.glsl, so that the near grid and the ma...
- L227 `softSetup(d, flat_, land, jitter)`
- L254 `softUpTo(t, d, flat_, sum, light, mean, begins)` — Every piece whose middle lies before t: its rain (the shafts, the near grid's look) and its fog, lit by the...
- L294 `layIn(v, at, sum, light, mean, begins)`
- L303 `cloudsAlong(d, land, jitter, finer, dist)` — The clouds along a ray from the height gEyeY over the camera's place, up to the land.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/cloudshade.glsl`
What light arrives under and between clouds; the grey sky.
<!-- auto -->
- L3 `cloudLevel(p)` — The light under and between clouds (docs/plans/V2/clouds.md).
- L12 `cloudAbove(at)` — How much cloud lies between a place and the sun or the moon: optical thickness, from the volume of slanted ...
- L25 `cloudShade(at)` — The share of the sun or the moon that arrives at a place.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/denoise_common.glsl`
Denoiser UBO, surface classes and the packed guide texel.
<!-- auto -->
- L23 `octDecode(e)`
- L31 `packGuide(oct, rough, frames, blur, z, cls)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/denoise_filter.comp`
Edge-stopping filter pass (FIRST / MIDDLE / LAST); the last one puts the lobe colours back.
<!-- auto -->
- L5 binding 0: usampler2D `guide`
- L6 binding 1: usampler2D `workA`
- L7 binding 2: usampler2D `workB`
- L8 binding 3: sampler2D `codes`
- L11 binding 4: sampler2D `counts`
- L13 binding 4: usampler2D `extra`
- L15 binding 5: usampler2D `colours`
- L17 binding 6: image2D `outColor`
- L20 binding 6: usampler2D `direct`
- L21 binding 7: image2D `outColor`
- L26 binding 4: sampler2D `counts`
- L27 binding 5: sampler2D `moments`
- L36 include packlight.glsl
- L37 include denoise_common.glsl
- L38 push constants
- L56 `lieDown(tilt, nv)`
- L65 `tapOn(k)` — A tap squeezed onto the pixel itself goes further along instead.
- L75 `seenThrough(px, own)` — Water bends red less than blue (docs/plans/V2/water.md, "Colours apart"): what one sees through it, its col...
- L93 `store(px, cls, i, d, s, v, flags)`
- L112 `clearFilter(px, size, g, w0)` — Water and glass: two pictures, each filtered along the surfaces it shows (their normals and places as seen ...
- L191 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/denoise_temporal.comp`
Finds each surface in the last frame and averages its light over time.
<!-- auto -->
- L6 binding 0: sampler2D `hitT`
- L7 binding 1: sampler2D `normals`
- L8 binding 2: usampler2D `ids`
- L9 binding 3: sampler2D `material`
- L10 binding 4: sampler2D `motionTex`
- L11 binding 5: usampler2D `sigLight`
- L12 binding 6: usampler2D `sigDirect`
- L13 binding 7: usampler2D `oldGuide`
- L14 binding 8: sampler2D `oldIndirect`
- L15 binding 9: sampler2D `oldDirect`
- L16 binding 10: sampler2D `oldSpecular`
- L17 binding 11: sampler2D `oldMoments`
- L18 binding 12: sampler2D `oldTile`
- L19 binding 13: sampler2D `oldTileVar`
- L20 binding 14: sampler2D `oldChange`
- L21 binding 15: uimage2D `outGuide`
- L22 binding 16: image2D `outIndirect`
- L23 binding 17: image2D `outDirect`
- L24 binding 18: image2D `outSpecular`
- L25 binding 19: image2D `outMoments`
- L26 binding 20: image2D `outTile`
- L27 binding 21: image2D `outTileVar`
- L28 binding 22: image2D `outChange`
- L29 binding 23: uimage2D `outWorkA`
- L30 binding 24: uimage2D `outWorkB`
- L33 include packlight.glsl
- L34 include denoise_common.glsl
- L44 `same(g, q, cls, n, P, z)` — Is last frame's texel q the surface that stood at P (relative to last frame's camera)?
- L52 — light that changed (docs/plans/M5/repairs.md, R4). One pixel of a cave tells nothing: most of its samples are black. So every tile compares what its
- L60 `changeAt(at, factor, sure, recent)`
- L69 `judge(now, was, var, samples, need, factor,...)` — How far the new samples (now) are from the history they met (was), given the variance of one sample and the...
- L78 `tile()`
- L120 `main()`
- L128 — water and glass: what is seen through and what is reflected each lie at a place of their own behind the surface, are followed there, and count only
- L131 `clearHistory(mirror, V, dist, code, n, size, h, mo...)` — ---- water and glass: what is seen through and what is reflected each lie at a place of their own behind th...
- L175 `clearPixel(px, size, z, d, oct, n, rough, throug...)`
- L226 `pixel()`
- L250 — where this surface was
- L343 — light that changed
- L374 — reflections: on smooth surfaces the picture moves with the reflected object, behind the surface
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/dlss_guides.comp`
Noisy picture, lobe colours, normal + roughness and reflected distance for Ray Reconstruction.
<!-- auto -->
- L5 binding 0: usampler2D `ids`
- L6 binding 1: sampler2D `shadeNormal`
- L7 binding 2: sampler2D `material`
- L8 binding 3: sampler2D `albedo`
- L9 binding 4: usampler2D `light`
- L10 binding 5: usampler2D `direct`
- L11 binding 6: usampler2D `extra`
- L12 binding 7: usampler2D `colours`
- L13 binding 8: image2D `outColor`
- L14 binding 9: image2D `outDiffuse`
- L15 binding 10: image2D `outSpecular`
- L16 binding 11: image2D `outNormal`
- L17 binding 12: image2D `outDistance`
- L18 include packlight.glsl
- L22 `octDecode(e)`
- L28 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/earth.comp`
Lights the planet below the End once: day and night, air, clouds and their shadows, the sea's glint; makes one up without a source.
<!-- auto -->
- L6 binding 0: sampler2D `ground`
- L7 binding 1: sampler2D `transLut`
- L8 binding 2: sampler2D `msLut`
- L9 binding 3: image2D `outEarth`
- L10 push constants
- L11 include skycommon.glsl
- L12 include skyintegrate.glsl
- L14 `hash3(p)`
- L19 `noise(p)`
- L27 `fbm(p, octaves, less)`
- L39 `clouds(e)` — Clouds over a place of the globe (y: north): belts by latitude, fronts wound up by turbulence, fields of sm...
- L51 `made(e, toSun)`
- L60 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/exposure.comp`
Log2 luminance histogram and the smoothed exposure, written for the tone mapper and FSR 4.1.
<!-- auto -->
- L7 binding 0: sampler2D `src`
- L8 binding 1: buffer `State`
- L17 binding 2: image2D `outExposure`
- L18 binding 3: image2D `outFsr`
- L20 push constants
- L42 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/far.comp`
Far land behind the loaded chunks: hit, sun shadow up to a quarter of the reach, sky light from a table, water, haze.
<!-- auto -->
- L6 binding 0: sampler2D `skyViewLut`
- L7 binding 1: sampler2D `transLut`
- L8 binding 2: sampler3D `air`
- L9 binding 3: usampler2D `gIds`
- L10 binding 4: sampler2D `gNormal`
- L11 binding 5: usampler2D `sigDirect`
- L12 binding 6: usampler2D `sigExtra`
- L13 binding 7: sampler3D `cloudLight`
- L14 binding 8: sampler2D `skyPicture`
- L15 binding 9: sampler2D `fogMap`
- L16 binding 10: usampler2D `hits`
- L17 binding 11: sampler2D `blockAtlas`
- L20 binding 12: sampler2D `weather0`
- L21 binding 13: sampler2D `weather1`
- L22 binding 14: usampler2D `seaHit`
- L23 binding 15: sampler2DArray `smallMap`
- L24 binding 16: sampler3D `airRound`
- L25 binding 17: image2D `gHitT`
- L26 binding 18: image2D `gMotion`
- L27 binding 19: image2D `colour`
- L28 binding 20: uniform `SkyParams`
- L29 include skycommon.glsl
- L30 include skylookup.glsl
- L31 include farparams.glsl
- L32 include waves.glsl
- L34 push constants
- L35 include farwalk.glsl
- L37 include airgrid.glsl
- L38 include cloudshade.glsl
- L39 include skypicture.glsl
- L41 include fog.glsl
- L42 include weathermap.glsl
- L43 include gusts.glsl
- L44 include smallwaves.glsl
- L46 include water.glsl
- L47 include airslices.glsl
- L48 include farlight.glsl
- L51 include watercolumn.glsl
- L55 `roomLeft(d)` — What the water around a room under it leaves of sky and far land (waterOn in shade.comp).
- L62 include packlight.glsl
- L64 `octDecode(e)`
- L69 `move(px, d, t, ndc)`
- L74 `throughClear(px, z, d, ndc)` — Water and glass that show mostly far land move on the screen like that land, not like their own surface: th...
- L87 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/far_air.comp`
Tables for far.comp: haze by direction and distance, the sky's light on a block's six sides.
<!-- auto -->
- L8 binding 0: sampler2D `transLut`
- L9 binding 1: sampler2D `msLut`
- L10 binding 2: sampler2D `skyViewLut`
- L11 binding 3: sampler2D `hazeSun`
- L12 binding 4: sampler2D `weather0`
- L13 binding 5: sampler2D `weather1`
- L14 binding 6: sampler3D `cloudLight`
- L15 binding 7: sampler2D `skySoft`
- L16 binding 8: image3D `outAir`
- L17 binding 9: uniform `SkyParams`
- L18 include skycommon.glsl
- L19 include skyintegrate.glsl
- L20 include skylookup.glsl
- L21 include farparams.glsl
- L22 push constants
- L23 include farwalk.glsl
- L24 include airgrid.glsl
- L25 include airslices.glsl
- L26 include cloudshade.glsl
- L27 include hazeshadow.glsl
- L28 include skypicture.glsl
- L50 include weathermap.glsl
- L51 include hazeair.glsl
- L53 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/far_beam.comp`
How far the rays of 8 x 8 pixels can go before far land: `far.comp` starts there. Exact, never too far.
<!-- auto -->
- L6 binding 0: image2D `beams`
- L7 include farparams.glsl
- L8 push constants
- L9 include farwalk.glsl
- L12 `highest(L, c, m)` — Highest block (from the floor) of the square of 1 << m columns that column c of a level lies in.
- L29 `beam(o, d, s, t)` — s: no ray's direction lies further from d than that.
- L81 `way(px)`
- L87 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/far_sun.comp`
Table around the camera: from which height on the lower and the upper edge of the sun clear all far land; read by shade.comp.
<!-- auto -->
- L8 binding 0: sampler2D `skyViewLut`
- L9 binding 1: sampler2D `transLut`
- L10 binding 2: image2D `outSun`
- L11 binding 3: uniform `SkyParams`
- L12 include skycommon.glsl
- L13 include skylookup.glsl
- L14 include farparams.glsl
- L15 push constants
- L23 include farwalk.glsl
- L27 `standing(tile, code)` — The top of what stands on the ground in this column, crowns of trees included.
- L44 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/far_walk.comp`
Far land, first half: what each pixel's ray meets in Farfield's columns, plants included; `far.comp` lights it.
<!-- auto -->
- L6 binding 0: sampler2D `gHitT`
- L7 binding 1: sampler2D `beams`
- L8 binding 2: sampler2D `blockAtlas`
- L15 binding 3: uimage2D `hits`
- L16 include farparams.glsl
- L17 push constants
- L18 include farwalk.glsl
- L20 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/farlight.glsl`
Light of a far hit (sun, sky table, lamps, water, steps thinner than a pixel), shared by far.comp and shade.comp.
<!-- auto -->
- L13 `airTo(d, uv, t)` — d: the ray's direction, uv: its place in the picture.
- L24 `airAlong(d, t)` — The air on t blocks along any direction in the world.
- L41 `farSky()`
- L51 `farSeason(x)` — Yellow, orange, grey at a place: x and z from the eye, y world height.
- L66 `farTurned(c, plant, s)` — c in sRGB; plant: 1 autumn, 2 evergreen, 3 grass, its autumn colour from bit 8 on.
- L76 `farColourAt(i, side, x)` — The colour of a side of a block where it stands.
- L108 `farAround(side, y)` — The sky's light on a side of a block, at a height: the open one's, or that under the clouds.
- L113 `farFalls(n, side, kind, c, y, s, sun, open)` — What falls on the side of a block: from the sun if nothing stands before it, and from all around.
- L125 `farStands(n, fill, d, c, y, s, sun, open)` — What falls on them: they stand upright and, as on the loaded chunks from 48 blocks on, let no light through...
- L136 `farMeadow(i, kind, x, d, s, drawn, c, sun, open)` — The top of block i with the plants on it: colour and light of both together.
- L158 `farLamps(at, wide, y, side)` — What lamps throw on a column (FarLamps.java).
- L170 `farCaveLit(tile, p)` — The light in a cave (CaveSpace.java) at a place in the tile: x and z in columns, y in blocks above the floor.
- L196 `farSteps(at, wide, d, slope, h, share)`
- L218 `farSea(d, t, n, rough, fine, bed, ground, fo...)` — The sea of far land with its waves (sea.comp), t blocks along d.
- L252 `farLight(o, d, h, from)` — o, d, h, from as in farSee; what h left in farUnder is needed, too.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/farparams.glsl`
What the shaders read of far land: parameters, tiles, colours, lamps.

### `src/main/resources/assets/vulkanmod/halcyon/farwalk.glsl`
The walk of a ray through far columns, and where it may look.
<!-- auto -->
- L9 `farMorton(c)`
- L36 `farPlant(colour, at)` — Is the plant's picture there no hole?
- L48 `farCross(o, d, h)` — The walk stopped at a block with a plant (side 6, deep: the height of its top): does the ray meet it, or go...
- L71 `farColumn(plants, tile, code, y0, y1, entered, ...)` — Where a ray that is at height y0 when it comes into the column and y1 when it leaves meets it.
- L102 `farWaterWay(v, d)` — Blocks of water before a ray that is in it where the loaded chunks end: 0 when the column it comes into has...
- L124 `farWalkOf(plants, near_, o, d, t, tmax, h)` — o: from the eye in x and z, world height in y.
- L245 `farChunkShown(c)`
- L254 `farSee(o, d, h, from)` — A ray through far land: only where no chunk stands in the scene (NearMask.java).
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/final_depth.comp`
The traced picture's depth at screen size, in the format of the game's depth buffer.
<!-- auto -->
- L6 binding 0: sampler2D `hitT`
- L7 binding 1: sampler2D `behindT`
- L8 binding 2: sampler2D `normals`
- L9 binding 3: usampler2D `ids`
- L10 binding 4: buffer `Depth`
- L11 binding 5: uniform `Camera`
- L13 `octDecode(e)`
- L18 `ray(uv)`
- L23 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/flash.comp`
A flash of lightning on the open land, and its bolt, over the picture before the upscaler.
<!-- auto -->
- L5 binding 0: sampler2D `gHitT`
- L6 binding 1: sampler2D `gAlbedo`
- L7 binding 2: sampler2D `gNormal`
- L8 binding 3: image2D `colour`
- L9 include farparams.glsl
- L12 push constants
- L17 `hash(v)`
- L28 `flashLand(px, d, land)` — What a flash lights: the open land around it.
- L47 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/foam.glsl`
What foam covers: from the share left on the water to lace and threads, and the wind's mean cover far out.
<!-- auto -->
- L13 `foamCovers(left, q, wide)` — How much of a pixel is white.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/foam_lace.comp`
Makes the 512x512 foam pattern once: lace in x, soft lumps in y.
<!-- auto -->
- L4 binding 0: image2D `tile`
- L6 `hash(c, n, salt)`
- L14 `lump(p, n, salt)`
- L23 `web(p, n, salt)` — 0 on the borders between bubbles
- L35 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/fog.glsl`
Fog at a place, between two heights, what sunlight passes; fogOnLand, fogAround.
<!-- auto -->
- L3 `fogOf(p)` — Fog as a layer on the land (docs/plans/V2/fog.md): a map says how thick it is and how high it reaches, its ...
- L15 `fogBetween(f, y0, y1, len)` — Between two heights, on a way of so many blocks.
- L32 `caveFog(v)` — Damp air deep in caves, 1 / blocks at a place (from the eye, y in the world): thicker and thicker down to t...
- L41 `fogAround(y, full, sine)` — Mean light from all sides in the open at a height (y in the world), with what the land throws back: needs t...
- L48 `fogAlong(v, d, len, dir, full)` — The fog a ray meets that is not the picture's: in mirrors, behind water (the picture's own is taken by the ...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/fog_ground.comp`
Land height and water of 32-block places from far land's columns.
<!-- auto -->
- L5 binding 0: image2D `outGround`
- L6 include farparams.glsl
- L7 push constants
- L8 include farwalk.glsl
- L16 `groundAt(p, known)` — Top of the ground at a place (from the eye), whether it is water, whether a tree stands over it.
- L54 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/fog_map.comp`
Density, top and softness of fog from the land's hollows, water and the weather.
<!-- auto -->
- L5 binding 0: sampler2D `ground`
- L6 binding 1: sampler2D `weather0`
- L7 binding 2: sampler2D `weather1`
- L8 binding 3: image2D `outMap`
- L9 include farparams.glsl
- L10 push constants
- L11 include weathermap.glsl
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/glass_lay.comp`
Tint and mirrored light of the panes before the first surface, over the picture with its water, haze and fog.
<!-- auto -->
- L6 binding 0: usampler2D `panes`
- L8 binding 1: sampler2D `colour`
- L9 binding 2: image2D `bent`
- L11 `main()`
- L18 binding 1: sampler2D `mirrored`
- L19 binding 2: sampler2D `bent`
- L20 binding 3: image2D `colour`
- L22 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/gusts.glsl`
Wind at a place on the water with its drifting gusts; shared by small waves, foam and spray.
<!-- auto -->
- L2 `smallHash(c)` — The wind over the water at a place, and its gusts (docs/plans/V2/water.md, "Waves").
- L10 `gustNoise(i, p, size)` — Gusts: patches of stronger and weaker wind that drift with it and never come again; about -1 to 1
- L17 `gustAt(p, wide)`
- L24 `patchNoise(v, c, kind)` — The wind is nowhere even, and films on the water keep lanes of it smooth until the wind tears them (5 to 9 ...
- L31 `patchAt(p, u, wide)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/hazeair.glsl`
Haze of a place in the air, shared by far_air.comp and near_air.comp.
<!-- auto -->
- L5 `hazy(plain, h, w)` — The air at a height h (km above the sea) with this haze in it, plain: the sky's own.
- L14 `hazeAbove(h, w)` — How much air the haze puts between a height and space, straight up, more than the sky's own has.
- L18 `throughHaze(above, sine)` — The share of a light at a height above the horizon (its sine) that comes straight through it.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/hazeshadow.glsl`
How much sun or moon reaches a place in the air past the land (table of `far_sun.comp`); shared by `far_air.comp` and `cloud_march.comp`.
<!-- auto -->
- L3 `shadowed(p, y)` — Shadows of the land in the air (HazeSun.java, far_sun.comp), for the haze and the clouds.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/heldair.glsl`
What the near grid held a frame ago at a place (`heldAt`), shared by near_air.comp and near_smoke.comp.
<!-- auto -->
- L2 `heldAt(v, held)` — Of glowing things in hands (HeldLights.java), at a place in the air from the eye.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/hulls.glsl`
`inHull`: is a place inside a boat, where no water is.
<!-- auto -->
- L2 `inHull(p)` — Is a place (from the camera) inside a boat's hull, where no water is (Hulls.java)?
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/lava_fog.comp`
Inside lava: everything fades into a slowly swirling glow after a block, or five with Fire Resistance.
<!-- auto -->
- L4 binding 0: sampler2D `gHitT`
- L5 binding 1: sampler2D `gAlbedo`
- L6 binding 2: sampler3D `cloudNoise`
- L7 binding 3: image2D `colour`
- L9 push constants
- L11 `swirl(p, t)`
- L16 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/lightcells.comp`
Fills the light list of every cell from the tree (at most 24 entries).
<!-- auto -->
- L5 include lighttree.glsl
- L7 binding 1: buffer `Cells`
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/lighttree.glsl`
Reads the light tree and the cells: entries, blocks, wrapped positions (include).
<!-- auto -->
- L14 `lightEntry(c)`
- L24 `lightBlock(at, k, corner)` — Glowing block k (from 0) of a leaf: its word (place in the section, level, colour) and its lowest corner
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/near_air.comp`
Adds up fog and haze with their light from the eye to 256 blocks.
<!-- auto -->
- L6 binding 0: sampler2D `transLut`
- L7 binding 1: sampler2D `msLut`
- L8 binding 2: sampler3D `rays`
- L9 binding 3: sampler3D `open`
- L10 binding 4: sampler2D `weather0`
- L11 binding 5: sampler2D `weather1`
- L12 binding 6: sampler2D `fogMap`
- L14 binding 7: sampler3D `cloudMapA`
- L15 binding 8: sampler3D `cloudMapB`
- L16 binding 9: sampler3D `cloudMapC`
- L17 binding 10: sampler3D `cloudTable`
- L18 binding 11: sampler3D `cloudNoise`
- L19 binding 12: sampler3D `cloudLight`
- L20 binding 13: sampler3D `air`
- L21 binding 14: sampler2D `hazeSun`
- L22 binding 15: sampler2DArray `veilFibres`
- L23 binding 16: sampler2DArray `veilCells`
- L24 binding 17: image3D `outAir`
- L25 binding 18: uniform `SkyParams`
- L27 binding 7: image3D `outAir`
- L28 binding 8: uniform `SkyParams`
- L31 include skycommon.glsl
- L32 include skyintegrate.glsl
- L33 include skylookup.glsl
- L34 include farparams.glsl
- L35 push constants
- L36 include neargrid.glsl
- L37 include weathermap.glsl
- L38 include hazeair.glsl
- L39 include rainair.glsl
- L42 include airgrid.glsl
- L43 include cloudshade.glsl
- L44 include cloud.glsl
- L45 include hazeshadow.glsl
- L46 include veil.glsl
- L47 include cloudmarch.glsl
- L48 include skypicture.glsl
- L50 include fog.glsl
- L52 include heldair.glsl
- L54 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/near_smoke.comp`
The Nether's smoke in the near grid, lit by the grid's rays.
<!-- auto -->
- L6 binding 0: sampler3D `rays`
- L7 binding 1: sampler2D `fogMap`
- L8 binding 2: sampler3D `cloudNoise`
- L9 binding 3: image3D `outAir`
- L10 include farparams.glsl
- L11 push constants
- L12 include neargrid.glsl
- L13 include heldair.glsl
- L15 include smoke.glsl
- L17 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/neargrid.glsl`
Size and slices of the near grid.

### `src/main/resources/assets/vulkanmod/halcyon/packlight.glsl`
Light packed in 32 bits, noise in 30, lobe colours in 32: shared by the shading pass and the denoiser.
<!-- auto -->
- L3 `packLight(c)` — Light in 32 bits: 9 bits a channel and a shared 5 bit exponent (steps of 0.2 to 0.4% of the brightest chann...
- L10 `packNoise(v)`
- L16 `packColour(c)` — A lobe's colour (0 to 2): square root, 11 + 11 + 10 bits.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/precip.comp`
The display pass while rain or snow falls: the falling layers, exposure and the tone curve.
<!-- auto -->
- L7 binding 0: sampler2D `src`
- L8 binding 1: sampler2D `exposure`
- L9 binding 2: sampler2D `gHitT`
- L10 binding 3: sampler2D `gBehind`
- L11 binding 4: usampler2D `gIds`
- L12 binding 5: sampler2D `skyViewLut`
- L13 binding 6: sampler2D `transLut`
- L15 binding 7: sampler3D `rays`
- L16 include neargrid.glsl
- L18 binding 8: sampler2D `mistHalf`
- L20 binding 9: image2D `dst`
- L22 binding 9: image2D `dst`
- L24 binding 10: uniform `SkyParams`
- L25 include skycommon.glsl
- L26 include skylookup.glsl
- L27 include tonemap.glsl
- L28 include sway.glsl
- L43 push constants
- L47 `mixBits(v)`
- L55 `airLight(d, uv, t, lamp)` — The light a place in the air sends on, t along the ray at uv: from all sides, and from the sun or moon behi...
- L76 `column(p)` — The column under a place given from the camera; 0 outside the table.
- L81 `rayAt(uv)`
- L87 `seesTo(uv, land)` — How far one sees: through glass and water to what is behind them (below water the heights hide all).
- L95 `lattice(c)`
- L101 `lumps(p, mask)` — Random lumps one unit wide, smooth between, 0 to 1; they repeat after mask + 1 units.
- L109 `puffs(w)` — Two layers of them, about 2 and 1 blocks wide.
- L116 `splashAlong(d, far_)`
- L175 `main()`
- L186 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/primary.comp`
Primary pass compute shader: ray query per pixel, alpha test, vertex fetch through the shading table and area addresses, G-buffer writes, depth comparison counters, debug views (2.6).
<!-- auto -->
- L17 binding 0: accelerationStructureEXT `tlas`
- L18 binding 1: uniform `Frame`
- L36 binding 2: buffer `Table`
- L37 binding 3: sampler2D `atlasTex`
- L38 binding 4: sampler2D `rasterDepth`
- L39 binding 5: image2D `gHitT`
- L40 binding 6: image2D `gBehind`
- L41 binding 7: image2D `gAlbedo`
- L42 binding 8: image2D `gNormal`
- L43 binding 9: image2D `gMaterial`
- L44 binding 10: uimage2D `gIds`
- L45 binding 11: image2D `gMotion`
- L46 binding 12: buffer `Cnt`
- L47 binding 13: buffer `Mats`
- L48 binding 14: image2D `gDebug`
- L49 binding 17: sampler2D `packMaterial`
- L50 binding 18: sampler2D `packNormal`
- L51 binding 19: image2D `gShadeNormal`
- L52 binding 20: uimage2D `gRelief`
- L54 binding 21: uimage2D `gPane`
- L56 binding 15: buffer `Areas`
- L59 include rtcommon.glsl
- L60 include sway.glsl
- L61 include soak.glsl
- L64 include relief.glsl
- L69 `reliefEnter(at, d, size, scale, least, edges, rec...)` — Follows the camera's ray through a face's relief.
- L100 `openEdge(p, away, n)` — Whether a face ends at p (a point of its edge) with nothing beside it: neither the next block's face nor a ...
- L109 `swayWeight(instId, geom, prim, b)` — x how much of the sway the hit point has: the sway bits of its vertices and how open they lie, interpolated...
- L124 `alphaPass(rq)` — Only cutout geometry (not flagged opaque) comes here as a candidate; water, glass and entities are always k...
- L148 include hulls.glsl
- L153 `trace(o, d, mask, tmin, inst, geom, prim, bary)` — Closest hit of the given instance masks; t < 0 when none.
- L173 `octEncode(n)`
- L180 `hash3(x)`
- L185 `ramp(v)`
- L194 `shade(id)`
- L519 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/radcache.glsl`
Radiance cache on the GPU: table layout, keys and sizes of cells, `rcRead` (read and ask), `rcFar` (light of far lamps on a surface seen).
<!-- auto -->
- L9 binding 26: buffer `Cache`
- L24 `rcAsk(now, n)`
- L32 `rcPlace(w, n, level, key)` — Where the cell of the point w (wrapped) with normal n is kept: first of its four places, check of its full key
- L41 `rcFind(w, n, level)` — The cell of that size at the place w, if there is one with light to show
- L51 `rcRead(p, n, level, light)`
- L92 `rcFar(p, n, u)` — Light of far lamps on a surface seen: its own cell is asked for, one a random step of up to half a cell awa...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/rainair.glsl`
Rain and snow in the air, for the fog grid and the far curtains: how much mist by intensity, the sheets of a downpour, the scattering of drops and flakes, the bow, a stroke of lightning.
<!-- auto -->
- L14 `bow(back)` — The bow: drops send the sun back at 42 degrees from straight behind it, red outside; faint again at 51, the...
- L22 `rainCell(c)` — The downpour's shafts: random lumps stretched upright, falling and leaning with the wind, about 1 on the mean.
- L27 `rainLumps(u, mask)`
- L35 `rainShafts(p, wide)`
- L50 `rainDensity(amount, t)` — How much one block takes t blocks off where so much mist falls (mistOf), without the shafts.
- L59 `strikeLight(from)` — A stroke of lightning is a lamp in the air (from: the place from the camera).
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/relief.glsl`
Parallax: a face with a height map as a field of columns, one per texel. Depth scale and distance fade, the next cell, the word the G-buffer keeps for the light, and whether a column keeps a light ray off.
<!-- auto -->
- L9 `reliefScale(size, t)` — How many texels deep a height of 0 is, t blocks from the camera: fades to nothing before a texel is as smal...
- L19 `reliefPack(at, u, v, n, size)` — What the light of the first surface needs, two words: place in texels of the atlas (13 + 7 bits each), dire...
- L29 `reliefBlocks(r, n, t, L)` — Whether the relief around the point itself keeps light from direction L off it.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/ripplemap.glsl`
Looks at the ripples around the eye: slope, height and what no pixel shows.
<!-- auto -->
- L4 `ripplesAt(p, y, d, across)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/ripples.comp`
One step of the ripples: waves on the water's skin, pushed by bodies and rain, thrown back by shores.
<!-- auto -->
- L6 binding 0: sampler2D `before`
- L7 binding 1: image2D `after`
- L8 include waves.glsl
- L9 push constants
- L22 `was(px)`
- L33 `over(at, half_, turn)` — How much of a body is over a point: 1 in its middle, soft at the rim, more so where the points lie wide apart
- L38 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/rtcommon.glsl`
Shared ray code of primary.comp and shade.comp: kinds, masks, triangle fetch from the shading table, slim alpha test, visibility().
<!-- auto -->
- L12 `quadCorners(prim, v0, v1, v2)` — Index pattern of the shared quad index buffer: (0,1,2) and (0,2,3) of each quad.
- L24 `entityTexel(wd, v0, v1, v2, b)` — Its texture there (sRGB, alpha); lod 0: these textures have no mips worth reading.
- L35 `entityMap(wd, v0, v1, v2, b, which)` — The pack's maps there: which = 16 material (0: none), 24 normal.
- L43 `geometryBase(instId, geom, addr, stride, mask)` — Where a geometry's vertices are, through the shading table; false when the instance or its area is gone.
- L69 `coneLodOf(worldArea, texArea, t)` — Mip level for a hit at distance t: the pixel footprint against the texel density of this triangle (a ray co...
- L83 `packTilt(texel, strength, d1, d2, e1, e2)` — A texel of a pack's normal map (PbrAtlas.java) as a tilt along the texture's two directions in the world: d...
- L110 `alphaPassSlim(rq)`
- L156 `sunVisibility(o, d, wide, tmax, leafLight, scattere...)` — The sun's visibility ray: how much of the sun gets from o, as a colour.
- L222 `visibility(o, d, tmax)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/runningwater.glsl`
Waves on water that runs: carried down slopes in two layers that take turns, drawn out down falls; added to the smooth normal by sea.comp.
<!-- auto -->
- L6 `runTile(i, v, long_, over)` — Both halves of a tile: slopes along v, as far as pixels show them
- L14 `runsAt(p, N, d, wide)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sea.comp`
After the first rays: moves what they met on the flat sea onto the waves, with the small waves in its normal; far land's sea in an image of its own.
<!-- auto -->
- L8 binding 0: sampler2DArray `seaMap`
- L9 binding 1: sampler2DArray `smallMap`
- L10 binding 2: sampler2D `weather0`
- L11 binding 3: sampler2D `weather1`
- L12 binding 4: sampler2D `lace`
- L13 binding 5: sampler2DArray `raw`
- L14 binding 6: sampler2D `ripples`
- L15 binding 7: sampler2DArray `chopMap`
- L16 binding 8: image2D `gHitT`
- L17 binding 9: image2D `gBehind`
- L18 binding 10: image2D `gNormal`
- L19 binding 11: uimage2D `gIds`
- L20 binding 12: image2D `gMotion`
- L21 binding 13: image2D `gRough`
- L22 binding 14: uimage2D `seaHit`
- L23 include farparams.glsl
- L24 include waves.glsl
- L26 push constants
- L27 include seamap.glsl
- L28 include weathermap.glsl
- L29 include gusts.glsl
- L30 include smallwaves.glsl
- L31 include ripplemap.glsl
- L32 include runningwater.glsl
- L34 include foam.glsl
- L37 include hulls.glsl
- L40 include waterpacked.glsl
- L43 `foamRides(ride, d)` — Foam lies on the ripples, not on a flat sea (user, 2026-12-31: it seemed to float over the water): it swims...
- L49 `foamAt(x, left, across, long_, ride)` — How much of a pixel at x (from the eye) foam covers.
- L72 `octEncode(n)`
- L76 `chunkShown(c)`
- L81 `octDecode(e)`
- L87 `longAt(p)` — The long waves at p, of the wind there, as far as the depth lets them: variance of their slopes, how high t...
- L105 `skinGap(p, t, gap, side)` — gap: blocks to the long waves' surface; side 1: from over it, -1: from under it
- L115 `meet(d, eye, most, s, steps)` — The first place where a ray from above comes down through the surface; below 0: none before most.
- L169 `leave(d, eye, most, s, steps)` — The first place where a ray that began in the water comes out of it; below 0: none before most
- L206 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/seamap.glsl`
Looks at the map of the sea: height, slope, folding at a place.
<!-- auto -->
- L3 `seaAt(p)` — Looks at the map of the sea (wave_map.comp).
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/shade.comp`
Shading compute shader: one sun ray and one cosine sky ray per pixel and frame from the G-buffer; mode 1 accumulates the reference in a float image.
<!-- auto -->
- L23 binding 0: accelerationStructureEXT `tlas`
- L24 binding 1: uniform `Frame`
- L37 binding 2: buffer `Table`
- L38 binding 3: sampler2D `atlasTex`
- L39 binding 4: buffer `Areas`
- L40 binding 5: buffer `Mats`
- L41 binding 6: image2D `gHitT`
- L42 binding 7: image2D `gAlbedo`
- L43 binding 8: image2D `gNormal`
- L44 binding 9: image2D `gMaterial`
- L45 binding 10: uimage2D `gIds`
- L46 binding 27: sampler2D `packMaterial`
- L47 binding 29: sampler2D `packRelief`
- L48 binding 28: image2D `gShadeNormal`
- L49 binding 30: uimage2D `gRelief`
- L50 binding 11: image2D `accum`
- L52 binding 12: image2D `gDebug`
- L54 binding 12: image2D `gDebug`
- L60 binding 17: uimage2D `sigLight`
- L62 binding 17: uimage2D `sigLight`
- L64 binding 18: uimage2D `sigDirect`
- L65 binding 19: uimage2D `sigExtra`
- L66 binding 20: uimage2D `sigColours`
- L68 binding 13: uniform `SkyParams`
- L69 binding 14: sampler2D `skyViewLut`
- L70 binding 15: sampler2D `transLut`
- L72 include lighttree.glsl
- L73 binding 25: buffer `Cells`
- L75 include farparams.glsl
- L77 push constants
- L82 binding 23: buffer `Ground`
- L88 binding 22: buffer `Rest`
- L100 include packlight.glsl
- L101 include tonemap.glsl
- L103 include waterpacked.glsl
- L104 include rtcommon.glsl
- L107 include watercolumn.glsl
- L109 include relief.glsl
- L110 include skycommon.glsl
- L111 include skylookup.glsl
- L112 include celestial.glsl
- L114 binding 47: uimage2D `gPane`
- L115 binding 48: image2D `paneLight`
- L116 binding 50: image2D `paneBent`
- L121 binding 31: sampler3D `air`
- L122 binding 46: sampler3D `airRound`
- L123 binding 32: sampler2D `farSunMap`
- L124 binding 36: sampler3D `cloudLight`
- L125 binding 37: sampler2D `skyPicture`
- L126 binding 38: sampler2D `skySoft`
- L127 include airgrid.glsl
- L128 include cloudshade.glsl
- L129 include skypicture.glsl
- L130 binding 43: sampler2D `fogMap`
- L132 binding 39: image3D `raysNow`
- L133 binding 40: image3D `openNow`
- L134 binding 41: sampler3D `raysBefore`
- L135 binding 42: sampler3D `openBefore`
- L136 include neargrid.glsl
- L139 include fog.glsl
- L140 include smoke.glsl
- L141 binding 44: sampler2D `weather0`
- L142 binding 45: sampler2D `weather1`
- L143 include weathermap.glsl
- L145 include water.glsl
- L146 binding 49: sampler3D `shineMap`
- L147 include watershine.glsl
- L149 `farSunClear(o)` — How much of the sun (or the moon) is clear of far mountains and of clouds.
- L160 include farwalk.glsl
- L161 include airslices.glsl
- L162 include farlight.glsl
- L165 `farBeyond(o, d, inWater, before, most, light, t...)` — A ray that has left the loaded chunks (o, d as for traceHit), before: blocks from the eye to o, most: block...
- L199 `airOn(o, d, before, len, toSky)`
- L214 include water.glsl
- L218 `octDecode(e)`
- L224 `octEncode(n)`
- L229 `pcg(v)`
- L239 `basis(n, t, b)`
- L248 include radcache.glsl
- L297 `inRelief(L)` — The relief of the surface seen keeps light from L off this point.
- L305 `lightWeight(v, h, n, level, power)`
- L317 `lightCell(p)` — The word of the cell p (wrapped) lies in (lighttree.glsl); CELL_NONE outside the grids
- L333 `listEntry(list, k)` — Block light at the point o with normal n, divided by pi (the same factor the sun's light carries).
- L343 `viewKey(area, e)` — Most far lamps are behind rock.
- L348 `viewShare(area, e)`
- L371 `blockLight(o, n)`
- L452 `heldLight(o, n, seen, beside)` — Light of glowing items in hands (HeldLights.java) at the point o with normal n, divided by pi.
- L478 `groundTop(e)` — Does a ray that found nothing end in the open?
- L513 `rockAbove(o, d)` — Below ground nearly every ray to the sun ends at rock.
- L521 `openSky(o, d, len)`
- L547 `traceHit(o, d, mask, tmax, h)`
- L653 `envAB(rough, nv)` — Directional albedo of the single scattering GGX lobe as scale and bias on F0 (Karis' analytic fit of the sp...
- L661 `sampleVndf(ve, a, u1, u2)` — Visible-normal sampling of GGX (Heitz 2018); ve is the view direction in the tangent frame (z = normal), re...
- L674 — water and glass (docs/plans/M4/water.md)
- L679 `fresnelDielectric(cosi, eta)` — Unpolarised Fresnel reflectance of a dielectric; eta = n_incident / n_transmitted.
- L706 `offClear(d, n, row, pack)` — The way light bounces off the outside of glass or ice: as smooth as the pack's map (or the table) says, a m...
- L735 `waterTransmit(o, d, tmax, inW, sig)` — Light that survives the water and glass between o and o + d * tmax on a straight ray: absorption while insi...
- L765 `waterBefore(o, d, far)` — What the water between a place and a lamp leaves of its light.
- L781 `waterOn(o, d)` — Blocks of water over a place that light from the sky along d comes through on its way to it, -1: none.
- L813 `waterShine(p, n, deep, got, over, seen)` — The pattern of the waves in the sun's light on what the eye sees in water (watershine.glsl).
- L830 `sunWide(o)` — A ray to a random point of the sun's (or the moon's) disc, and the second one through leaves: a disc pc.lea...
- L837 `sunRay(lightDir, wide, L, Lw)`
- L849 binding 21: uimage2D `gSun`
- L856 `directLight(o, n, v, s, skip)` — Direct light at a surface point, already multiplied by the surface's response: the sun (or the moon), one s...
- L949 `wholeAlbedo(s, nv)` — What a rough surface sends on of the light that arrives, both lobes together: for light known without its d...
- L960 `shadePath(vo, vn, V, cur, throughput)` — Path: at every vertex the direct light (sun/moon + one block light); then one ray, either a GGX reflection ...
- L1118 `flatSea(h)` — Is it the flat sea of the scene, while the eye is in its waves?
- L1125 `transparentWalk(o, d, inM)`
- L1252 `packNormal(n)` — The same for the denoiser (docs/plans/M5/repairs.md, R5): at the first water or glass surface both ways are...
- L1261 `splitWalk(o, d, inM, tFirst)`
- L1513 `farWeight(e, o, n)`
- L1520 `farLamp(o, n, level)`
- L1564 `rcStep(now, mean, n, about)` — A new sample for a mean of n.
- L1568 `main()`
- L1722 `main()` — Lights the bounces of the list: finds the hit again with a ray two centimetres long, and adds what it sends...
- L1773 `main()`
- L1855 `paneSees(o, d, way, tints)` — Plain glass before a pixel (docs/plans/V2/water.md, "Behind glass"): what its first pane mirrors, and where...
- L1918 `paneShown(viewProj, to, sky, water)` — Where the picture without glass shows a point (to, from the eye; sky: a direction), if it does: how many pi...
- L1937 `paneFollows(h, d)` — Whether other glass begins right behind a way out of glass.
- L1946 `paneBends(dir, n, t)` — Where two kinds of glass touch, two faces lie in one place and either may be met first: in glass, a face th...
- L2003 `main()`
- L2026 `main()` — The sun's (or the moon's) ray of every surface seen, for the shading pass that follows (directLight, SUN_SP...
- L2109 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sky_multiscatter.comp`
Sky kernel 2: multiple scattering table, 64 directions per workgroup.
<!-- auto -->
- L6 binding 0: sampler2D `transLut`
- L7 binding 1: sampler2D `msLut`
- L8 binding 2: image2D `outMs`
- L10 binding 0: uniform `SkyParams`
- L11 binding 1: sampler2D `transLut`
- L12 binding 2: sampler2D `msLut`
- L13 binding 4: image2D `outMs`
- L15 include skycommon.glsl
- L16 include skyintegrate.glsl
- L21 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sky_picture.comp`
The clouds of the whole sky for water, mirrors and the light on the land, one pixel in 16 a frame; SOFT: its small copy.
<!-- auto -->
- L5 include farparams.glsl
- L7 binding 0: sampler2D `picture`
- L8 binding 1: image2D `outSoft`
- L9 `main()`
- L27 binding 0: sampler3D `cloudMapA`
- L28 binding 1: sampler3D `cloudMapB`
- L29 binding 2: sampler3D `cloudTable`
- L30 binding 3: sampler3D `cloudNoise`
- L31 binding 4: sampler3D `cloudLight`
- L32 binding 5: sampler2D `transLut`
- L33 binding 6: sampler2D `skyViewLut`
- L34 binding 7: sampler3D `air`
- L35 binding 8: sampler2D `hazeSun`
- L36 binding 9: sampler3D `cloudMapC`
- L37 binding 10: sampler2DArray `veilFibres`
- L38 binding 11: sampler2DArray `veilCells`
- L39 binding 12: image2D `picture`
- L40 binding 13: uniform `SkyParams`
- L41 include skycommon.glsl
- L42 include skylookup.glsl
- L43 include airgrid.glsl
- L44 push constants
- L45 include cloudshade.glsl
- L46 include cloud.glsl
- L47 include hazeshadow.glsl
- L48 include veil.glsl
- L49 include rainair.glsl
- L50 include cloudmarch.glsl
- L51 include skypicture.glsl
- L52 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sky_transmittance.comp`
Sky kernel 1: transmittance table, once per planet.
<!-- auto -->
- L5 binding 0: sampler2D `transLut`
- L6 binding 1: image2D `outTrans`
- L8 binding 0: uniform `SkyParams`
- L9 binding 1: sampler2D `transLut`
- L10 binding 2: sampler2D `msLut`
- L11 binding 3: image2D `outTrans`
- L13 include skycommon.glsl
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sky_view.comp`
Sky kernel 3: sky view table around the camera for the current sun.
<!-- auto -->
- L5 binding 0: uniform `SkyParams`
- L6 binding 1: sampler2D `transLut`
- L7 binding 2: sampler2D `msLut`
- L8 binding 5: image2D `outSky`
- L9 include skycommon.glsl
- L10 include skyintegrate.glsl
- L12 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/skycommon.glsl`
Atmosphere constants, medium, phases, ray-sphere and the three LUT parameter mappings (Earth km).
<!-- auto -->
- L20 `medium(h)`
- L38 `raySphere(o, d, r)` — Nearest non-negative hit of a sphere at the origin, or -1 (from inside: the exit).
- L48 — transmittance LUT (256 x 64): (view height, view zenith cosine) <-> uv
- L49 `transUvToParams(uv, r, mu)` — ---- transmittance LUT (256 x 64): (view height, view zenith cosine) <-> uv
- L55 `transParamsToUv(r, mu)`
- L63 `transmittanceTo(r, mu)`
- L73 — sky view LUT (192 x 108): (view zenith, angle between view and sun azimuth) <-> uv, dense at the horizon
- L75 `skyUvToParams(uv, r, cosZ, lightViewCos)`
- L88 `skyParamsToUv(r, cosZ, lightViewCos)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/skyintegrate.glsl`
Scattering integration shared by the multiple scattering and sky view kernels.
<!-- auto -->
- L3 `msLookup(sunCos, r)` — Scattering integration shared by the multiple scattering and sky view kernels (Hillaire 2020).
- L10 `integrateScattering(P0, D, sunDir, ground, N, useMs)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/skylookup.glsl`
What shade.comp takes from the sky tables: skyRadiance, sunLight, moonLight, celestial (discs and stars).
<!-- auto -->
- L11 `earthAt(d, lod)`
- L26 `skyTable(r, mu, hs, hv, table)`
- L33 `skyOf(d, r, table)`
- L50 `aboveHorizon(mu, r)` — 1 when a direction with elevation sine mu is above the planet's horizon seen from the camera, else 0.
- L66 `airStart(d)` — Blocks along d until the air gets thicker (40 km up): the tables of far land's haze spend none of their ste...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/skypicture.glsl`
Where a direction lies in the picture of the sky, and the sky with its clouds as a place on the land sees it (skyOver).
<!-- auto -->
- L3 `skyPicAt(d)` — The whole sky with its clouds as the land under the camera sees it (docs/plans/V2/whole-sky.md), upper half...
- L8 `skyPicWay(uv)`
- L16 `skyOver(d, y, grey, picture, haze)` — The sky seen from a place on the land or among the clouds; grey: a covered sky's light on level ground, for...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/smallwaves.glsl`
The ripples at a place, for sea.comp and far.comp: wind there, shelter, drifting gusts, tiles that do not show their repeating.
<!-- auto -->
- L7 `smallPatch(i, c, rel)` — Slopes out of a tile without its repeating: the plane is cut into triangles, each corner takes the tile fro...
- L14 `smallTileAt(i, v)`
- L29 `shelterAt(p, y, sea)` — How much of the wind reaches water at p, y blocks over the eye, and log2 of the blocks it came over water.
- L61 `smallWind(p, y, wide, sea)` — How strong they are at p; false: there are none.
- L79 `smallSeen(p, d, wide)`
- L106 `limitOf(first, across, at)` — The small waves' height (user, 2026-12-31: as in the photos, where they hide one another), those of the two...
- L117 `chopAt(p, much)`
- L124 `chopMeets(p, d, slope, much)` — How far along d from p, where the ray meets the surface without them, it meets them (slope: of that surface).
- L138 `waveLeaned(n, d, rough, all_)` — A side that faces away is hidden behind one that does not: what one sees there leans toward the eye as much.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/smoke.glsl`
The Nether's smoke: density by height, billows, its light from the map of open lava, and the closed form for mirrors.
<!-- auto -->
- L7 `smokeMean(y)` — Taken a block at a height (y in the world), without the billows.
- L15 `smokeLumps(v, wide)` — v: from the eye, y in the world; wide: how far apart the places lie where it is read (billows finer than th...
- L29 `smokeLit(v)` — The mean light from all sides at a place, by the open lava below and around it and the smoke in between.
- L37 `smokeAlong(v, d, len)` — All of it on len blocks along d from v, in closed form and without billows: for mirrors and what is seen th...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/soak.glsl`
Rain-wet ground written into the G-buffer: darker, smoother, puddles and drop rings.
<!-- auto -->
- L8 `soakNoise(at, cell)` — Value noise that wraps with the camera's place: cell must divide 1024.
- L17 `openShare(P, n)` — How much of the rain gets to a place, 0 to 1.
- L33 `soakIn(P, n, t, share, plant, albedo, rough,...)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/spray.comp`
Spray torn off breaking crests: half-size march near the eye; LAY puts it over the picture.
<!-- auto -->
- L7 binding 0: sampler2D `thin`
- L8 binding 1: image2D `colour`
- L9 `main()`
- L18 binding 0: sampler2D `gHitT`
- L19 binding 1: sampler2DArray `seaMap`
- L20 binding 2: sampler2DArray `foam`
- L21 binding 3: sampler2D `lace`
- L22 binding 4: sampler2D `transLut`
- L23 binding 5: sampler3D `air`
- L24 binding 6: sampler3D `rays`
- L25 binding 7: sampler3D `cloudLight`
- L26 binding 8: image2D `dst`
- L27 binding 9: uniform `SkyParams`
- L29 include skycommon.glsl
- L30 include skylookup.glsl
- L31 include farparams.glsl
- L32 include waves.glsl
- L33 push constants
- L34 include seamap.glsl
- L35 include airgrid.glsl
- L36 include cloudshade.glsl
- L37 include skypicture.glsl
- L38 include neargrid.glsl
- L45 `sprayAt(p)`
- L51 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sway.comp`
Writes the swayed positions of one foliage vertex range.
<!-- auto -->
- L5 include sway.glsl
- L10 push constants
- L17 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/sway_spike.comp`
Spike compute pass that writes swayed foliage positions.
<!-- auto -->
- L9 push constants
- L11 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/tonemap.comp`
After the upscaler: linear HDR at display size to the 8 bit sRGB picture.
<!-- auto -->
- L5 binding 0: sampler2D `src`
- L6 binding 1: image2D `dst`
- L7 binding 2: sampler2D `exposure`
- L8 push constants
- L9 include tonemap.glsl
- L10 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/tonemap.glsl`
The tone curve and colour transfer functions shared by shade.comp and tonemap.comp.
<!-- auto -->
- L7 `pbrNeutral(color)` — Khronos PBR Neutral (glTF spec, tone mapping): keeps texture colours up to about 0.76, then rolls highlight...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/trace_probe.comp`
TraceProbe compute shader: mode 0 grid rays per instance mask with water surface counting, mode 1 primary rays counting hits.
<!-- auto -->
- L9 binding 0: accelerationStructureEXT `tlas`
- L10 binding 1: buffer `Out`
- L11 binding 2: buffer `Cnt`
- L12 push constants
- L21 `first(o, d, mask, tmin, tmax, inst)`
- L34 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/upscale_bilinear.comp`
The bilinear upscaler: one linear fetch of the render-size colour per display pixel.
<!-- auto -->
- L5 binding 0: sampler2D `src`
- L6 binding 1: image2D `dst`
- L7 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/upscale_depth.comp`
hitT to the game's projective depth at the jittered sample, render size, for the FSR depth input.
<!-- auto -->
- L5 binding 0: sampler2D `hitT`
- L6 binding 1: image2D `depthOut`
- L7 push constants
- L8 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/veil.glsl`
How thick the middle and the high clouds are at a place.
<!-- auto -->
- L6 `veilAt(p)` — x: strength of the middle layer in spreads of its noise, y: 0 a sheet, 1 cells, z: strength of the high one...
- L13 `veilNoise(of, uv, turn, blocks, foot)` — Both channels in spreads.
- L20 `highCloud(p, c, foot)` — Optical thickness of the ice clouds straight up: soft bodies, and threads in them that are strong in one pl...
- L32 `middleLift(p, c, foot, up)` — Its height wanders by some 70 blocks to either side: seen along it, one height is a ruler's line before eve...
- L39 `middleStrength(p, c, foot)` — Of the middle layer: how strong it is at a place, and from that its optical thickness straight up at a heig...
- L47 `middleCloud(s, restless, h)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/water.glsl`
Water as a body: contents to rates a block, mirror, bending, the light water sends back in a closed formula. The only place with water's numbers.
<!-- auto -->
- L7 `waterOf(what)` — what: earth, small plants, peat, 0 to 1 each (Geoforge's WaterBody)
- L14 `waterWhat(p)` — p: from the eye
- L31 `waterMirror(sine)` — How much flat water mirrors from above; sine: of the ray's height over it.
- L38 `waterMirrored(d, n, rough)`
- L44 `glintHash(c)`
- L53 `waterFacet(p, d, wide, rough, steep)` — Ripples finer than a pixel do not blur the sun (user, 2026-12-31: pin sharp at any distance): in their plac...
- L72 `waterGlitter(d, n, l, rough, fine, t)` — The sun (l: to it) in those waves: what comes back of its light, given as sunLight() (that is what falls on...
- L84 `waterSum(rate, see, depth, down, len)` — All of exp(-rate * depth) * exp(-see * s) along a way of len blocks that begins depth blocks down and gets ...
- L106 `waterLies(d, l, high)` — Shadows lie on the ripples as on ground that rises and falls (user, 2026-12-31: seen through them, bent by ...
- L118 `waterThrough(d, n, l, w, wide, rough)` — How much more or less of the sun's light (l: to it) a wave (n) sends to the eye along d than flat water.
- L134 `waterGlow(w, d, dir, full, up, depth, len)` — What the water itself sends along a way (d, in water) of len blocks that begins depth blocks down.
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/water_fog.comp`
Light shafts for an eye in water: 160 x 90 x 48 cells over 64 blocks (water.md, step 6).
<!-- auto -->
- L6 binding 0: sampler3D `rays`
- L7 binding 1: sampler3D `open`
- L8 binding 2: sampler3D `cloudLight`
- L9 binding 3: sampler3D `shineMap`
- L10 binding 4: sampler3D `air`
- L11 binding 5: sampler2D `transLut`
- L12 binding 6: sampler2D `weather0`
- L13 binding 7: sampler2D `weather1`
- L14 binding 8: image3D `outFog`
- L15 binding 9: uniform `SkyParams`
- L17 include skycommon.glsl
- L18 include skylookup.glsl
- L19 include farparams.glsl
- L20 push constants
- L21 include weathermap.glsl
- L23 include water.glsl
- L24 include watershine.glsl
- L25 include airgrid.glsl
- L26 include cloudshade.glsl
- L27 include skypicture.glsl
- L28 include neargrid.glsl
- L30 include waterfog.glsl
- L32 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/water_glow.comp`
Adds the light water itself scatters to the eye, from above and from inside, shadowed by the fog's near grid.
<!-- auto -->
- L6 binding 0: sampler2D `gHitT`
- L7 binding 1: usampler2D `gIds`
- L8 binding 2: sampler2D `gNormal`
- L9 binding 3: usampler2D `sigDirect`
- L10 binding 4: sampler2D `transLut`
- L11 binding 5: sampler3D `air`
- L12 binding 6: sampler3D `rays`
- L13 binding 7: sampler3D `open`
- L14 binding 8: sampler2D `weather0`
- L15 binding 9: sampler2D `weather1`
- L16 binding 10: sampler3D `cloudLight`
- L17 binding 11: sampler2D `gRough`
- L18 binding 12: usampler2D `sunHere`
- L19 binding 13: usampler2D `seaHit`
- L20 binding 14: sampler3D `fog`
- L21 binding 15: image2D `colour`
- L22 binding 16: uniform `SkyParams`
- L24 include skycommon.glsl
- L25 include skylookup.glsl
- L26 include farparams.glsl
- L28 push constants
- L29 include weathermap.glsl
- L31 include water.glsl
- L32 include airgrid.glsl
- L33 include cloudshade.glsl
- L34 include skypicture.glsl
- L35 include neargrid.glsl
- L36 include waterfog.glsl
- L39 include watercolumn.glsl
- L41 `octDecode(e)`
- L48 `reaches(v, cloud)` — How much of the sun (x) and of the sky (y) a place from the eye gets; where the grid does not reach, as at ...
- L58 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/water_light.comp`
Map of how much waves and ripples gather the sun's light under the water, two layers.
<!-- auto -->
- L7 binding 0: sampler2DArray `seaMap`
- L8 binding 1: sampler2DArray `smallMap`
- L9 binding 2: sampler2D `weather0`
- L10 binding 3: sampler2D `weather1`
- L11 binding 4: sampler2D `ripples`
- L12 binding 5: image3D `shine`
- L13 binding 6: uniform `SkyParams`
- L14 include farparams.glsl
- L15 include waves.glsl
- L16 push constants
- L17 include seamap.glsl
- L18 include weathermap.glsl
- L19 include gusts.glsl
- L20 include smallwaves.glsl
- L21 include ripplemap.glsl
- L25 `levelAt(p, y)` — Height of the water at p over the eye; false: there is none under the open sky, or nobody knows
- L36 `bulge(g, h, var, k)` — One half of a tile: g its slopes, h its height, both for the variance 0.5; var: the variance of the slopes ...
- L41 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/water_specks.comp`
Small things adrift in the water, close to an eye in it.
<!-- auto -->
- L6 binding 0: sampler3D `rays`
- L7 binding 1: sampler3D `open`
- L8 binding 2: sampler3D `cloudLight`
- L9 binding 3: sampler3D `shineMap`
- L10 binding 4: sampler3D `air`
- L11 binding 5: sampler2D `transLut`
- L12 binding 6: sampler2D `weather0`
- L13 binding 7: sampler2D `weather1`
- L14 binding 8: sampler2D `gHitT`
- L15 binding 9: image2D `colour`
- L16 binding 10: uniform `SkyParams`
- L18 include skycommon.glsl
- L19 include skylookup.glsl
- L20 include farparams.glsl
- L21 push constants
- L22 include weathermap.glsl
- L24 include water.glsl
- L25 include watershine.glsl
- L26 include airgrid.glsl
- L27 include cloudshade.glsl
- L28 include skypicture.glsl
- L29 include neargrid.glsl
- L31 include waterfog.glsl
- L35 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/watercolumn.glsl`
The same columns read in shaders: `waterOver` (blocks of water over a place) and `waterTop` (the surface over where a ray came in).
<!-- auto -->
- L5 `waterColumn(p)` — x the surface of the highest water in p's column, y where it ends below, z where the next begins; as p.y is...
- L13 `waterOver(p, c)` — Blocks of water straight over p, -1: none.
- L21 `waterMet(o, way, top, tries, unknown)` — Does water stand at the height top where a way from o gets to it?
- L30 `waterTop(p, n)` — The surface over a place just behind p, where a ray came into water through a face with the normal n: p its...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/waterfog.glsl`
Slices of the shafts' grid, and `waterLight`: what light arrives at a place in the water.
<!-- auto -->
- L8 `waterSunNow()`
- L21 `waterLight(v, at, deep, w, s, straight, wide)` — straight: what goes on straight sends to the eye of the sun's light, round: of what has gone anywhere
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/waterpacked.glsl`
Packs the small waves' variance and height into one number for the shading normal's image.

### `src/main/resources/assets/vulkanmod/halcyon/watershine.glsl`
How the waves gather the sun's light under water: looks it up in the pattern water_light.comp makes.
<!-- auto -->
- L6 `shineLook(p, wide, much, layer)` — The map stays where it is in the world and goes on at its other side: what was made a frame or two ago stil...
- L10 `shineAt(v, deep, lit, l, wide)` — v: from the eye, deep: blocks of water over it, lit: what light loses there, l: to the sun or the moon over...
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/wave_chop.comp`
Height of the short waves around the eye, for *3D waves: Displacement* (sea.comp walks rays to it).
<!-- auto -->
- L6 binding 0: sampler2DArray `smallMap`
- L7 binding 1: sampler2D `weather0`
- L8 binding 2: sampler2D `weather1`
- L9 binding 3: image2DArray `chopMap`
- L10 include farparams.glsl
- L11 include waves.glsl
- L12 push constants
- L13 include weathermap.glsl
- L14 include gusts.glsl
- L15 include smallwaves.glsl
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/wave_map.comp`
Four maps of the sea's height around the eye, from 64 wave trains (SUM), then slopes and folding.
<!-- auto -->
- L6 include waves.glsl
- L9 push constants
- L10 binding 0: image2DArray `raw`
- L13 `main()`
- L41 binding 0: sampler2DArray `raw`
- L43 binding 1: sampler2DArray `old`
- L44 binding 2: sampler2D `weather0`
- L45 binding 3: sampler2D `weather1`
- L46 binding 4: sampler2D `lace`
- L47 binding 5: image2DArray `map`
- L48 include farparams.glsl
- L49 push constants
- L50 include weathermap.glsl
- L51 include gusts.glsl
- L52 include foam.glsl
- L54 binding 1: sampler2DArray `foam`
- L55 binding 2: image2DArray `map`
- L56 push constants
- L59 `grid(first, across, at)`
- L64 `limitAt(p)`
- L73 `main()`
- L128 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/wave_small.comp`
Three repeating tiles of small waves' slopes.
<!-- auto -->
- L7 binding 0: image2DArray `tiles`
- L8 include waves.glsl
- L11 push constants
- L13 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/halcyon/waves.glsl`
Layout of the waves' buffer (WavePass.java writes it).

### `src/main/resources/assets/vulkanmod/halcyon/weathermap.glsl`
Reads the weather images at a place (three squares, two marks).
<!-- auto -->
- L3 `weatherOf(of, first, p, g)` — Numbers of the weather at a place, from the three squares of points (HazeAir.java).
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/basic/blit/`

### `src/main/resources/assets/vulkanmod/shaders/basic/blit/blit.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 0: sampler2D `DiffuseSampler`
- L9 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/basic/blit/blit.vsh`
Upstream VulkanMod.
<!-- auto -->
- L15 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/basic/clouds/`

### `src/main/resources/assets/vulkanmod/shaders/basic/clouds/clouds.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 1: uniform `UBO`
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/basic/clouds/clouds.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/basic/terrain/`

### `src/main/resources/assets/vulkanmod/shaders/basic/terrain/terrain.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L6 binding 2: sampler2D `Sampler0`
- L8 binding 1: uniform `UBO`
- L21 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/basic/terrain/terrain.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L5 include sway.glsl
- L7 binding 0: uniform `UniformBufferObject`
- L14 push constants
- L18 binding 3: sampler2D `Sampler2`
- L44 `getVertexPosition()`
- L54 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/basic/terrain_earlyZ/`

### `src/main/resources/assets/vulkanmod/shaders/basic/terrain_earlyZ/terrain_earlyZ.fsh`
Upstream VulkanMod.
<!-- auto -->
- L5 include light.glsl
- L6 include fog.glsl
- L8 binding 2: sampler2D `Sampler0`
- L10 binding 1: uniform `UBO`
- L22 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/blit_screen/`

### `src/main/resources/assets/vulkanmod/shaders/core/blit_screen/blit_screen.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 0: sampler2D `DiffuseSampler`
- L9 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/blit_screen/blit_screen.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/entity/`

### `src/main/resources/assets/vulkanmod/shaders/core/entity/entity.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L21 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/entity/entity.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L13 binding 0: uniform `UniformBufferObject`
- L19 binding 3: sampler2D `Sampler1`
- L20 binding 4: sampler2D `Sampler2`
- L28 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/glint/`

### `src/main/resources/assets/vulkanmod/shaders/core/glint/glint.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/glint/glint.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L8 binding 0: uniform `UniformBufferObject`
- L16 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/gui/`

### `src/main/resources/assets/vulkanmod/shaders/core/gui/gui.fsh`
Upstream VulkanMod.
<!-- auto -->
- L5 binding 1: uniform `UBO`
- L11 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/gui/gui.vsh`
Upstream VulkanMod.
<!-- auto -->
- L6 binding 0: uniform `UniformBufferObject`
- L12 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/lightmap/`

### `src/main/resources/assets/vulkanmod/shaders/core/lightmap/lightmap.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 0: uniform `UniformBufferObject`
- L19 `get_brightness(level)`
- L24 `notGamma(x)`
- L29 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/particle/`

### `src/main/resources/assets/vulkanmod/shaders/core/particle/particle.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/particle/particle.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L10 binding 0: uniform `UniformBufferObject`
- L14 binding 3: sampler2D `Sampler2`
- L20 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position/`

### `src/main/resources/assets/vulkanmod/shaders/core/position/position.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 1: uniform `UBO`
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position/position.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L7 binding 0: uniform `UniformBufferObject`
- L13 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_color/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_color/position_color.fsh`
Upstream VulkanMod.
<!-- auto -->
- L5 binding 1: uniform `UBO`
- L11 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_color/position_color.vsh`
Upstream VulkanMod.
<!-- auto -->
- L6 binding 0: uniform `UniformBufferObject`
- L12 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_color_lightmap/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_lightmap/position_color_lightmap.fsh`
Upstream VulkanMod.
<!-- auto -->
- L6 binding 1: uniform `UBO`
- L10 binding 2: sampler2D `Sampler2`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_lightmap/position_color_lightmap.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_color_normal/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_normal/position_color_normal.fsh`
Upstream VulkanMod.
<!-- auto -->
- L1 — version 150
- L3 — moj_import <fog.glsl>
- L28 binding 2: sampler2D `Sampler0`
- L30 binding 1: uniform `UBO`
- L43 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_normal/position_color_normal.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L17 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex/position_color_tex.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex/position_color_tex.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex_lightmap/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex_lightmap/position_color_tex_lightmap.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_color_tex_lightmap/position_color_tex_lightmap.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_tex/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex/position_tex.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L13 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex/position_tex.vsh`
Upstream VulkanMod.
<!-- auto -->
- L6 binding 0: uniform `UniformBufferObject`
- L12 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color/position_tex_color.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color/position_tex_color.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color_normal/`

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color_normal/position_tex_color_normal.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/position_tex_color_normal/position_tex_color_normal.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L17 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_cutout_no_cull/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_cutout_no_cull/rendertype_armor_cutout_no_cull.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_cutout_no_cull/rendertype_armor_cutout_no_cull.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L18 binding 3: sampler2D `Sampler2`
- L24 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_entity_glint/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_entity_glint/rendertype_armor_entity_glint.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_armor_entity_glint/rendertype_armor_entity_glint.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L8 binding 0: uniform `UniformBufferObject`
- L16 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_beacon_beam/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_beacon_beam/rendertype_beacon_beam.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 0: uniform `UniformBufferObject`
- L9 binding 1: uniform `UBO`
- L16 binding 2: sampler2D `Sampler0`
- L23 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_beacon_beam/rendertype_beacon_beam.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L15 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_breeze_wind/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_breeze_wind/rendertype_breeze_wind.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_breeze_wind/rendertype_breeze_wind.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L10 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L24 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_clouds/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_clouds/rendertype_clouds.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L5 binding 1: uniform `UBO`
- L16 `main()`
- L20 — version 150
- L22 — moj_import <fog.glsl>
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_clouds/rendertype_clouds.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L10 binding 0: uniform `UniformBufferObject`
- L21 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_crumbling/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_crumbling/rendertype_crumbling.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_crumbling/rendertype_crumbling.vsh`
Upstream VulkanMod.
<!-- auto -->
- L8 binding 0: uniform `UniformBufferObject`
- L15 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout/rendertype_cutout.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout/rendertype_cutout.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L23 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout_mipped/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout_mipped/rendertype_cutout_mipped.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_cutout_mipped/rendertype_cutout_mipped.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L23 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_end_portal/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_end_portal/rendertype_end_portal.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 `mat2_rotate_z(radians)`
- L12 binding 1: uniform `UniformBufferObject`
- L17 binding 2: sampler2D `Sampler0`
- L18 binding 3: sampler2D `Sampler1`
- L46 `end_portal_layer(layer)`
- L63 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_end_portal/rendertype_end_portal.vsh`
Upstream VulkanMod.
<!-- auto -->
- L4 `projection_from_position(position)` — projection.glsl
- L13 binding 0: uniform `UniformBufferObject`
- L19 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_energy_swirl/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_energy_swirl/rendertype_energy_swirl.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_energy_swirl/rendertype_energy_swirl.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L18 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_alpha/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_alpha/rendertype_entity_alpha.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 1: sampler2D `Sampler0`
- L10 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_alpha/rendertype_entity_alpha.vsh`
Upstream VulkanMod.
<!-- auto -->
- L8 binding 0: uniform `UniformBufferObject`
- L16 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_decal/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_decal/rendertype_entity_decal.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L20 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_decal/rendertype_entity_decal.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L13 binding 0: uniform `UniformBufferObject`
- L19 binding 3: sampler2D `Sampler1`
- L20 binding 4: sampler2D `Sampler2`
- L27 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint/rendertype_entity_glint.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint/rendertype_entity_glint.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L8 binding 0: uniform `UniformBufferObject`
- L16 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint_direct/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint_direct/rendertype_entity_glint_direct.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_glint_direct/rendertype_entity_glint_direct.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L8 binding 0: uniform `UniformBufferObject`
- L16 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_no_outline/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_no_outline/rendertype_entity_no_outline.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_no_outline/rendertype_entity_no_outline.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L18 binding 3: sampler2D `Sampler2`
- L24 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_shadow/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_shadow/rendertype_entity_shadow.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_shadow/rendertype_entity_shadow.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_solid/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_solid/rendertype_entity_solid.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L21 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_solid/rendertype_entity_solid.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L13 binding 0: uniform `UniformBufferObject`
- L19 binding 3: sampler2D `Sampler1`
- L20 binding 4: sampler2D `Sampler2`
- L28 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_cull/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_cull/rendertype_entity_translucent_cull.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_cull/rendertype_entity_translucent_cull.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L13 binding 0: uniform `UniformBufferObject`
- L19 binding 3: sampler2D `Sampler2`
- L25 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_emissive/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_emissive/rendertype_entity_translucent_emissive.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_entity_translucent_emissive/rendertype_entity_translucent_emissive.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L18 binding 3: sampler2D `Sampler1`
- L19 binding 4: sampler2D `Sampler2`
- L26 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_eyes/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_eyes/rendertype_eyes.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L18 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_eyes/rendertype_eyes.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L17 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_item_entity_translucent_cull/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_item_entity_translucent_cull/rendertype_item_entity_translucent_cull.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_item_entity_translucent_cull/rendertype_item_entity_translucent_cull.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L18 binding 3: sampler2D `Sampler2`
- L24 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_leash/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_leash/rendertype_leash.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 1: uniform `UBO`
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_leash/rendertype_leash.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L14 binding 2: sampler2D `Sampler2`
- L19 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lightning/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lightning/rendertype_lightning.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 1: uniform `UBO`
- L15 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lightning/rendertype_lightning.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L8 binding 0: uniform `UniformBufferObject`
- L15 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lines/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lines/rendertype_lines.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 1: uniform `UBO`
- L16 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_lines/rendertype_lines.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L25 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_outline/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_outline/rendertype_outline.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_outline/rendertype_outline.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_solid/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_solid/rendertype_solid.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_solid/rendertype_solid.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L23 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text/rendertype_text.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text/rendertype_text.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L10 binding 0: uniform `UniformBufferObject`
- L14 binding 3: sampler2D `Sampler2`
- L20 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background/rendertype_text_background.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 1: uniform `UBO`
- L16 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background/rendertype_text_background.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L9 binding 0: uniform `UniformBufferObject`
- L13 binding 2: sampler2D `Sampler2`
- L18 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background_see_through/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background_see_through/rendertype_text_background_see_through.fsh`
Upstream VulkanMod.
<!-- auto -->
- L5 binding 1: uniform `UBO`
- L11 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_background_see_through/rendertype_text_background_see_through.vsh`
Upstream VulkanMod.
<!-- auto -->
- L6 binding 0: uniform `UniformBufferObject`
- L12 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity/rendertype_text_intensity.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity/rendertype_text_intensity.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include fog.glsl
- L10 binding 0: uniform `UniformBufferObject`
- L14 binding 3: sampler2D `Sampler2`
- L20 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity_see_through/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity_see_through/rendertype_text_intensity_see_through.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_intensity_see_through/rendertype_text_intensity_see_through.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_see_through/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_see_through/rendertype_text_see_through.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_text_see_through/rendertype_text_see_through.vsh`
Upstream VulkanMod.
<!-- auto -->
- L7 binding 0: uniform `UniformBufferObject`
- L14 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent/rendertype_translucent.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent/rendertype_translucent.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L23 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_moving_block/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_moving_block/rendertype_translucent_moving_block.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_moving_block/rendertype_translucent_moving_block.vsh`
Upstream VulkanMod.
<!-- auto -->
- L9 binding 0: uniform `UniformBufferObject`
- L13 binding 3: sampler2D `Sampler2`
- L18 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_no_crumbling/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_no_crumbling/rendertype_translucent_no_crumbling.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 2: sampler2D `Sampler0`
- L5 binding 1: uniform `UBO`
- L14 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_translucent_no_crumbling/rendertype_translucent_no_crumbling.vsh`
Upstream VulkanMod.
<!-- auto -->
- L8 binding 0: uniform `UniformBufferObject`
- L12 binding 3: sampler2D `Sampler2`
- L17 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_tripwire/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_tripwire/rendertype_tripwire.fsh`
Upstream VulkanMod.
<!-- auto -->
- L2 include fog.glsl
- L4 binding 2: sampler2D `Sampler0`
- L6 binding 1: uniform `UBO`
- L19 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_tripwire/rendertype_tripwire.vsh`
Upstream VulkanMod.
<!-- auto -->
- L3 include light.glsl
- L4 include fog.glsl
- L12 binding 0: uniform `UniformBufferObject`
- L17 binding 3: sampler2D `Sampler2`
- L23 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/core/rendertype_water_mask/`

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_water_mask/rendertype_water_mask.fsh`
Upstream VulkanMod.
<!-- auto -->
- L3 binding 1: uniform `UniformBufferObject`
- L9 `main()`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/core/rendertype_water_mask/rendertype_water_mask.vsh`
Upstream VulkanMod.
<!-- auto -->
- L5 binding 0: uniform `UniformBufferObject`
- L9 `main()`
<!-- /auto -->

## `src/main/resources/assets/vulkanmod/shaders/include/`

### `src/main/resources/assets/vulkanmod/shaders/include/fog.glsl`
Upstream VulkanMod.
<!-- auto -->
- L1 `linear_fog(inColor, vertexDistance, fogStart, fo...)`
- L5 `linear_fog_fade(vertexDistance, fogStart, fogEnd)`
- L15 `fog_distance(pos, shape)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/include/light.glsl`
Upstream VulkanMod.
<!-- auto -->
- L2 — pragma once
- L6 `minecraft_mix_light(lightDir0, lightDir1, normal, color)`
- L15 `minecraft_sample_lightmap(lightMap, uv)`
- L20 `sample_lightmap(lightMap, uv)`
- L24 `sample_lightmap2(lightMap, uv)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/include/matrix.glsl`
Upstream VulkanMod.
<!-- auto -->
- L1 `mat2_rotate_z(radians)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/include/projection.glsl`
Upstream VulkanMod.
<!-- auto -->
- L1 `projection_from_position(position)`
<!-- /auto -->

### `src/main/resources/assets/vulkanmod/shaders/include/sway.glsl`
Upstream VulkanMod.
<!-- auto -->
- L6 `swayGust(w, drift)` — Foliage in the wind (docs/plans/M4/foliage.md, rt/SwayWind.java).
- L14 `swayOffset(w, drift, push, plant)`
<!-- /auto -->

## `src/test/java/net/vulkanmod/halcyon/bench/`

### `src/test/java/net/vulkanmod/halcyon/bench/SectionCensusTest.java`
Unit tests of the air flood.
<!-- auto -->
- L12 class `SectionCensusTest` — The air flood that tells open caves from sealed ones.
- L15 `floodReachesConnectedAirOnly()` — 5x5x5 of rock with a shaft from the top down to a gallery, and one buried pocket.
- L27 `sidesCanCountAsAWayOut()`
- L34 `at(x, y, z)`
<!-- /auto -->

## `src/test/java/net/vulkanmod/halcyon/material/`

### `src/test/java/net/vulkanmod/halcyon/material/LampColourTest.java`
The lamp colour's strength and hue.
<!-- auto -->
- L7 class `LampColourTest`
- L9 `strengthIsThatOfTheGlowingTexels()`
- L18 `darkColoursKeepTheirHue()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/material/MaterialsTest.java`
Unit tests of the material table (row dedup, block/fluid words, reserved fields).
<!-- auto -->
- L8 class `MaterialsTest` — The material table: rows are shared and row 0 is the default.
- L10 `defaultIsRowZero()`
- L16 `equalMaterialsShareARow()`
- L25 `differentMaterialsGetDifferentRowsBelowTheLimit()`
- L33 `unknownRowFallsBackToDefault()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/material/PbrAtlasTest.java`
Reading LabPBR texels and their mips.
<!-- auto -->
- L8 class `PbrAtlasTest` — LabPBR texels into the packed maps, and what averaging does to them.
- L9 `maps(w, h)`
- L23 `smoothnessBecomesRoughnessAndAlpha255MeansNoGlow()`
- L25 `assertEquals(40, 255, 1)`
- L32 `metalsAndUnsaidReflectance()`
- L38 `assertEquals(0.2f, to[3, 1e-6)`
- L42 `flatStaysFlatAtEveryLevel()`
- L52 `lostReliefBecomesRoughness()`
- L61 `onlyTexturesARayCanWalkThroughGetASize()`
- L64 `assertEquals(0, PbrAtlas.sizeCode(16, 32, 0, 0)`
- L68 `assertEquals(0, PbrAtlas.sizeCode(16, 16, 8, 0)`
- L72 `heightsAreLiftedToTheFace()`
- L74 `assertFalse(PbrAtlas.level(m.n)`
- L82 `theSizeSharesAByteWithTheOcclusion()`
- L94 `aTextureWithoutMapsSaysNothing()`
<!-- /auto -->

## `src/test/java/net/vulkanmod/halcyon/prof/`

### `src/test/java/net/vulkanmod/halcyon/prof/FrameStatsTest.java`
Unit tests of FrameStats.
<!-- auto -->
- L8 class `FrameStatsTest` — The numbers every result is judged on (docs/profiler).
- L10 `averageMaxAndOnePercentLow()`
- L16 `assertEquals(40, s.low1()`
- L22 `fewerThanAHundredFramesStillUsesOne()`
- L30 `emptyIsZero()`
<!-- /auto -->

## `src/test/java/net/vulkanmod/halcyon/rt/`

### `src/test/java/net/vulkanmod/halcyon/rt/AreaAddressesTest.java`
Area numbers follow reallocated buffers, freed areas read 0, shading entry encoding.
<!-- auto -->
- L11 class `AreaAddressesTest` — AreaAddresses (docs/plans/M2/gbuffer.md): stable numbers, current address per area, the shading table encod...
- L13 `areasKeepTheirNumberAndFollowTheirBuffer()`
- L31 `entryEncodingSetsTheHighBitAndKeepsTheOffset()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/AstronomyTest.java`
Checks `Astronomy` against real eclipses, the sun's path and how often eclipses come.
<!-- auto -->
- L7 class `AstronomyTest`
- L8 `sky(earthDays)`
- L9 `day(gameDays)`
- L10 `degrees(v)`
- L12 `realEclipses()`
- L19 `theFirstDayHasAFullMoonAndIsSpring()`
- L22 `assertEquals(45, degrees(a.sun)`
- L27 `theYearHasSixtyDays()`
- L30 `assertEquals(45, degrees(day(30.42)`
- L35 `theMoonKeepsItsMonth()` — The moon's distance from the sun in the sky, so its phases and the days of new and full moons, do not depen...
- L42 `theSunsPath()`
- L54 `theStarsTurnAroundThePole()`
- L64 `discs()`
- L71 `eclipsesComeButNotEveryMonth()` — What the docs quote: the first eclipses of the sun and the moon seen at 45 degrees north.
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CaveCutTest.java`
Unit tests of the cave cut decisions.
<!-- auto -->
- L9 class `CaveCutTest` — Which unseen sections are left out, and when the camera counts as underground.
- L11 `cutsOnlyFarSectionsWhollyBelowTheGround()`
- L19 `undergroundHasHysteresis()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CaveSpaceTest.java`
A slab is open in all its columns; light stays in its hall.
<!-- auto -->
- L10 class `CaveSpaceTest`
- L12 `colour(state, tints)`
- L13 `lamp(colour)`
- L17 `caves(level)` — One hall that bends up and down, with smaller caves under it; a lamp under its roof every 16 columns.
- L32 `aSlabIsOpenInAllItsColumns()`
- L49 `lightStaysInItsHall()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/ChunkAccelMathTest.java`
Unit test: the structure decode matches the vertex shader decode for every stored short; transform layout.
<!-- auto -->
- L8 class `ChunkAccelMathTest` — The acceleration structure must see chunk vertices where the vertex shader draws them.
- L10 `asDecodeMatchesShaderDecodeEverywhereVerticesCanBe()`
- L18 `transformIsRowMajorScaleAndOffset()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CloudModelTest.java`
Clouds follow the air; rain always has thick cloud.
<!-- auto -->
- L9 class `CloudModelTest`
- L12 `air(kv)`
- L18 `cloud(kv)`
- L24 `heightsFollowTheCurve()`
- L29 `drierAirHasAHigherBase()`
- L31 `assertEquals(400, cloud(DEW_POINT, 10)`
- L34 `mountainsRiseThroughClouds()` — A range does not carry its clouds up with it: 500 blocks over the plain it stands above an ordinary layer.
- L39 `baseNeverBelow110()`
- L40 `dampAirCloses()`
- L41 `dryNightIsClear()`
- L42 `heapsNeedRisingAir()`
- L48 `stormReachesTheTop()`
- L54 `rainHasThickCloud()` — What Geoforge promises where it rains: the air at the height of low cloud is full, and rises (its WeatherTe...
- L62 `leanIsBounded()`
- L68 `dryAboveHasNoLayers()` — Without damp air up there nothing is up there: the scenes of low clouds alone stay as they are.
- L73 `layersAboveFollowTheirAir()`
- L75 `assertEquals(1, cloud(RAIN, 0.5)`
- L77 `assertEquals(0, cloud(HUMIDITY_MID, 0.95)`
- L80 `layersAboveAreCarriedByTheirWind()`
- L86 `neighboursAreSmooth()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CloudNoiseTest.java`
Noise repeats, cover comes out as asked.
<!-- auto -->
- L7 class `CloudNoiseTest`
- L10 `evenSpread()`
- L20 `noiseTiles()` — The step over the seam is no larger than the steps inside.
- L33 `cutGivesTheCover()` — Two lives of two sizes of cells, at any moment of their blending: the share of the sky is what was asked for.
- L46 `cutHasEnds()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CloudPassTest.java`
Places keep their pixel, lives overlap, light follows its column, grey light.
<!-- auto -->
- L7 class `CloudPassTest`
- L9 `pictureSizes()` — The clouds' picture at each resolution: of 2560 and of an odd width, rounded up so that no row of the scree...
- L21 `placesKeepTheirPixel()` — A place keeps its pixel wherever the camera is.
- L30 `headsKeepTheirPlace()` — The noise volume repeats after 1: the eye's place in it wraps, so it may only be multiplied by whole numbers.
- L42 `number(glsl, name)`
- L48 `edgesAreNeverRead()` — What a row stands for may be as old as a whole round: at 2,000 blocks a second that is still beyond what is...
- L53 `livesOverlap()` — Each life is born and dies unseen, and one of them is always there.
- L60 `assertEquals(0, 2)`
- L61 `assertEquals(1, CloudPass.share(CloudPass.LIFE)`
- L66 `aColumnFollowsTheLight()` — The light passes a place and goes on toward the sun: both lie on one slanted column.
- L78 `sunGivesWayToTheMoonUnseen()` — A closed deck leaves 15 to 40 % of the light of a clear noon, a thin one most of it.
- L80 `assertTrue(-0.2f, high)`
- L89 `greyLightIsLess()`
- L94 `aStormStandsAlone()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CloudPreview.java`
The clouds drawn by the processor without the game (`./gradlew cloudPreview`), to tune their shapes.
<!-- auto -->
- L9 class `CloudPreview` — The clouds of cloud.glsl and cloud_march.comp drawn by the processor, without the game, in 2 to 4 seconds: ...
- L12 `cl(x)`
- L13 `ss(a, b, x)`
- L14 `mix(a, b, w)`
- L15 `exp(x)`
- L16 — noise volume
- L17 `hash(x, y, z, seed)` — ---- noise volume
- L18 `perlin(ux, uy, uz, n, seed)`
- L29 `near(ux, uy, uz, n, seed)`
- L38 `heads(x, y, z, n, seed)`
- L39 `round(x, y, z, n, seed)`
- L40 `makeNoise()`
- L55 `noise(x, y, z, c)`
- L63 `n(at, c)`
- L64 — table: [inst][lid][h][s]
- L65 `shape(s, h, inst, lid, o)` — ---- table: [inst][lid][h][s]
- L72 — maps: s, base, thick, column, inst, lid, wet, steep; two levels
- L75 `flatAt(u, v, c)`
- L80 `blend(a, b, w)`
- L81 `strength(x, z, cover, inst, thin)`
- L88 `maps(v)`
- L107 class `P`
- L108 `read(x, z, o, n)`
- L114 `read1(x, z, o)`
- L118 `density(x, y, z, p, fine)`
- L119 `density(x, y, z, p, fine, of)`
- L145 `volume(lx, ly, lz)` — cloud_light.comp
- L162 `above(x, y, z)`
- L171 `before(x, y, z, p, q, lx, ly, lz, spot)`
- L194 `hg(c, g)`
- L195 `height(t, dy, f)`
- L197 `scene(text, x, y, z, yaw, pitch, sunUp, sun...)`
- L248 `main(a)`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CloudShapesTest.java`
Bounds of the shape table, painted or made.
<!-- auto -->
- L9 class `CloudShapesTest` — The picture we ship: assets/vulkanmod/halcyon/clouds/shape.png, painted over or not.
- L11 `load()`
- L15 `density(s, h, i, l)`
- L17 `edge(h, i, l)` — Strength from which on it is cloud at this height, 2 where never.
- L22 `anvilOverhangsItsBase()`
- L26 `anvilIsWiderThanItsNeck()`
- L27 `heapsNarrowUpward()`
- L32 `deckIsFlat()`
- L33 `baseIsOneEdge()`
- L34 `nothingAboveOrBelow()`
- L36 `neighbouringTilesAreClose()` — From tile to tile a cloud's edge moves by little, so blending two of them makes one edge and not two.
- L43 `rainIsNeverThin()` — Under rain the sky is closed: even its thinnest places are ten times as thick as one can see through.
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/CoincidentQuadsTest.java`
Layers of a mob at the same place come apart outward, others stay.
<!-- auto -->
- L9 class `CoincidentQuadsTest` — Layers of a mob drawn at the very same place come apart, everything else stays where it was.
- L14 `put(at, q, first)`
- L18 `z(at, quad)`
- L24 `laterLayersLieOutside()`
- L42 `growsPastItsFirstSize()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/DenoiserBasisTest.java`
The denoiser's pixel-to-position maths against the projection matrices.
<!-- auto -->
- L11 class `DenoiserBasisTest` — The denoiser finds a pixel's position as eye + (a + b x + c y) z: it must be the point the frame's matrices...
- L13 `positionsProjectBackOntoTheirPixel()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/EarthPassTest.java`
The End's sun and moon, and that shaders look where the planet was painted.
<!-- auto -->
- L12 class `EarthPassTest` — The End's sky stands still, and the shaders look where the picture was painted.
- L13 `constant(name)`
- L22 `shadersKnowThePicture()`
- L32 `sunLowMoonOpposite()`
- L39 `assertEquals(143, Math.toDegrees(Math.acos(apart)`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/EntryPlacesTest.java`
Places stay, never overlap, and gaps are closed.
<!-- auto -->
- L11 class `EntryPlacesTest` — Chunk instances keep the place of their shading entries, and no two ever share one.
- L12 `of(geoms)`
- L14 `check(p, all)`
- L24 `othersStayWhereTheyAreWhenOneChanges()`
- L37 `neverSharedAndNeverMuchLargerThanNeeded()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/EyeOffsetTest.java`
Shows that the view bobbing's eye shift swings a naively rebuilt ray by over 5 degrees and that subtracting the eye offset fixes it.
<!-- auto -->
- L16 class `EyeOffsetTest` — The shaders rebuild a pixel's ray from the unprojected point at depth 0.5, which is only 0.1 blocks ahead o...
- L17 `direction(view, proj, nx, ny, subtractEye)`
- L26 `bobbingDoesNotSwingTheRay()`
- L39 `eyeIsTheCameraWithoutBobbing()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FarLampsTest.java`
Lamps light what they see, fade with distance and do not light whole hills from coarse columns.
<!-- auto -->
- L9 class `FarLampsTest` — FarLamps: light falls off evenly, does not stop at a tile's border, and lamps inside buildings throw none.
- L12 `at(light, x, z)`
- L17 `one(tile, x, z)`
- L23 `fallsOffWithTheSquareOfTheDistance()`
- L33 `goesOnInTheNextTile()`
- L39 `lavaTakenTogetherIsAsBright()`
- L49 `lampsInsideBuildingsAreLeftOut()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FarLayoutTest.java`
What the shader reads of a far tile is the tile; ranges of RunPool never overlap.
<!-- auto -->
- L11 class `FarLayoutTest` — FarLayout and RunPool: what the shader reads of a far tile is the tile.
- L14 `tile(r, top)`
- L28 `at(f, x, z, y)` — The colour at a height as the shader finds it.
- L34 `whatCanBeSeenIsKept()`
- L52 `theBedUnderWaterIsKept()`
- L63 `assertEquals(4, at(solid, 30, 30, 39)`
- L66 `highestBlocksCoverTheirSquares()`
- L81 `rangesNeverOverlapAndComeBack()`
- L100 `colour(state, tints)`
- L101 `plant(state)`
- L102 `under(state, plant, tints)`
- L104 `meadow(level, plant)`
- L110 `aFlowerStandsOnItsBlock()`
- L122 `fromAfarItOnlyTints()`
- L131 `theGroundOfAWoodIsDark()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FarParamsTest.java`
farparams.glsl and the Java that writes it agree on every place.
<!-- auto -->
- L14 class `FarParamsTest` — farparams.glsl and the Java that writes it agree on where things are (fog was 16 bytes off, and nothing sai...
- L16 `placesAgree()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FarQualityTest.java`
Far land settings: every distance is reached at every detail, odd distances round to an offered one, small cards get Low.
<!-- auto -->
- L9 class `FarQualityTest`
- L11 `everyDistanceIsReachedAtEveryDetail()`
- L19 `assertEquals(8, FarQuality.levels(8, FarQuality.USUAL)`
- L23 `oddDistancesGoToOneThatIsOffered()`
- L32 `littleMemoryGivesLowDetail()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FarSeasonsTest.java`
Far plants: colour numbers, the grid, the shader's mix against Geoforge's own answers.
<!-- auto -->
- L15 class `FarSeasonsTest` — Plants of far land in the colours of the season: numbers of colours, the grid, and the shader's formula aga...
- L16 `plantsOfOneGreenThatTurnDifferentlyHaveTwoNumbers()`
- L26 `theTexturesOwnHueStaysInAutumn()` — A leaf's texture need not be grey: a loaded larch is its blueish texture times gold.
- L39 class `Fake`
- L41 `planetRadius()`
- L42 `floor()`
- L43 `request(q, f, b, r)`
- L44 `threads(count)`
- L45 `seasons(x0, z0, step, across, y0, yStep, high...)`
- L51 `theGridAndItsPlace()`
- L63 `number(name)`
- L70 `turned(c, kind, autumn, yellow, orange, grey)` — farTurned in farlight.glsl, line by line, with the numbers that stand there.
- L83 `light(c)`
- L85 `theShaderMixesAsGeoforge()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FoamTest.java`
Foam history: small steps back of the clock keep it, time jumps clear it; drift and layout.
<!-- auto -->
- L11 class `FoamTest`
- L15 `point(at, eye, drift, step, points)` — Which point of a square a place is, as the shaders have it: the corner whole points from the eye, the drift...
- L21 `foamStaysOnItsPoints()` — A fleck that drifts with the foam is found again in the frame before, at the very same point, however the e...
- L52 `aJumpInTimeBeginsAnew()`
- L61 `assertEquals(0, f.dt()`
- L63 `assertEquals(0, b.getFloat(28)`
- L70 `theMiddleOfAHull()`
- L77 `assertEquals(3, Hulls.middle(rows, 0, 0)`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/FogModelTest.java`
When there is fog and when not.
<!-- auto -->
- L9 class `FogModelTest`
- L10 `valley(air)`
- L11 `steam(air)`
- L14 `clearDampNightsFillHollows()`
- L22 `warmWaterSteamsIntoColdStillAir()`
- L30 `theCardGetsBoth()`
- L41 `dampForestsHoldFog()`
- L48 `deepCavesByTheirBiome()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/HazeModelTest.java`
Damp, plants, dust, frost, lid.
<!-- auto -->
- L9 class `HazeModelTest`
- L10 `air(t, rh, wind)`
- L19 `haze(v)`
- L22 `dampIsHazier()`
- L25 `assertEquals(haze(air(20, 0.95, 0)`
- L29 `whatIsInTheAir()`
- L33 `assertEquals(1.5, haze(storm)`
- L37 `assertEquals(1.5, haze(sea)`
- L41 `aLidHoldsItDown()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/HazeSunTest.java`
Where the wide sun table lies and when it is filled.
<!-- auto -->
- L8 class `HazeSunTest`
- L10 `squares()`
- L11 `assertEquals(128, HazeSun.wideSpot(65_536)`
- L13 `assertEquals(16, HazeSun.wideSpot(1_000)`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/HullsTest.java`
A turned and leaning hull keeps water out from its floor to a little over the rim, nowhere else.
<!-- auto -->
- L9 class `HullsTest`
- L12 `keepsWaterOutOfALeaningHull()` — The game's box, 28 x 3 x 16 pixels, somewhere, turned and leaning.
- L31 `in(r, m, x, y, z)`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/JitterMotionTest.java`
Tests the jitter sequence (stays in the pixel, repeats after the phase count) and the motion vector formula against double precision far from the origin (`docs/plans/M4/motion.md`).
<!-- auto -->
- L12 class `JitterMotionTest` — The jitter sequence and the motion vector rule of docs/plans/M4/motion.md (the shader's formula, run in flo...
- L14 `jitterStaysInsideThePixelAndCoversIt()`
- L28 `motionIsJitterFreeAndPreciseFarFromTheOrigin()` — A static point seen from two camera positions far from the origin: the motion vector (previous ndc minus cu...
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/LightTreeTest.java`
Tree: every glowing block once, inside its boxes, power kept, changes local.
<!-- auto -->
- L10 class `LightTreeTest` — The light tree (docs/plans/M5/lights.md, 5.1): what the shader walks holds every glowing block once, inside...
- L13 `tree()`
- L21 `walk(t)` — World blocks of the tree as "x y z level colour" (wrapped), reached from the root; checks each entry's boun...
- L27 `entry(t, at, Map<String, out, depth)`
- L58 `above(v, corner)`
- L60 `name(x, y, z, l, c)`
- L63 `fill(t, blocks)` — Puts blocks (x, y, z, level, colour) into their sections.
- L75 `random(r, n, ox, oy, oz, spread)`
- L85 `aFewLampsSitAtTheRoot()`
- L94 `everyBlockIsFoundOnce()`
- L104 `changesLeaveNothingBehind()`
- L131 `onlyChangedPagesAreNew()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/OffViewMeshingTest.java`
Unit test of the build order.
<!-- auto -->
- L13 class `OffViewMeshingTest` — The order chunk columns are built in when they are out of view.
- L15 `theBuildBudgetFollowsTimeNotFrames()`
- L24 `aBlockChangeTouchesTheSectionsThatShareItsFaces()`
- L31 `coversEveryColumnOnceNearestFirst()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/OffViewMobsTest.java`
Distance limit and names of the setting.
<!-- auto -->
- L7 class `OffViewMobsTest`
- L9 `halfIsHalfTheSimulationDistance()`
- L11 `assertEquals(48, OffViewMobs.limitSqr(OffViewMobs....)`
- L16 `unknownNamesGiveTheDefault()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/OverlayTest.java`
What the rays take, what is drawn over the picture, what is dropped.
<!-- auto -->
- L10 class `OverlayTest`
- L11 `world(shader, format, mode)`
- L13 `raysTakeMobsAndBlocks()`
- L19 `whatRaysCannotDrawIsKept()`
- L27 `whatRaysDrawThemselvesIsDropped()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/RipplesTest.java`
Tests the ripples' square, steps and how deep bodies stand.
<!-- auto -->
- L7 class `RipplesTest`
- L8 `aColumnKeepsItsLevel()`
- L17 `aBodyPushesByWhatStandsInTheWater()`
- L18 `assertEquals(0, Ripples.deep(63, 63.2, 1.8)`
- L19 `assertEquals(0.4, Ripples.deep(63, 62.6, 0.56)`
- L20 `assertEquals(1, Ripples.deep(63, 61.5, 1.8)`
- L21 `assertEquals(0, Ripples.deep(63, 50, 1.8)`
- L26 `stepsStayShort()` — Further than a wave may run in a step the square blows up: at any setting and at 60 frames a second there i...
- L33 `theShaderKnowsTheSameSizes()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/RtSupportTest.java`
Unit tests of the support decision.
<!-- auto -->
- L12 class `RtSupportTest` — What decides between ray tracing and the plain-raster fallback (docs/base).
- L16 `nothingMissingOnACapableCard()`
- L21 `namesEveryMissingExtensionAndFeature()`
- L22 `assertEquals(List.of("VK_KHR_acceleration_structur...)`
- L28 `anExtensionWithoutItsFeatureIsNotEnough()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/ShaderAheadTest.java`
A shader needed now does not wait its turn; built once; never built when dropped; errors reach the asker.
<!-- auto -->
- L12 class `ShaderAheadTest`
- L14 `neededNowDoesNotWaitItsTurn()` — Entering a world stood still for ten seconds: a small shader needed at once waited behind the large ones fo...
- L23 `builtOnce()`
- L31 `droppedBeforeItBeganIsNeverBuilt()`
- L39 `anErrorReachesTheOneWhoNeedsIt()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/ShaderSourceTest.java`
Checks that both compute shaders expand their includes and keep one #version line.
<!-- auto -->
- L8 class `ShaderSourceTest` — The compute shaders are assembled from a shared include (ShaderSource); a broken include would only show in...
- L10 `includesAreExpandedInBothShaders()`
- L21 `versionLineStaysFirst()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/ShelterTest.java`
Open water has all the wind, a roof with a hole none, lee of a hill, ponds, what is not loaded.
<!-- auto -->
- L8 class `ShelterTest` — How much wind reaches water (docs/plans/V2/water.md, "Waves").
- L14 `land(y)`
- L15 `water(x0, z0, x1, z1, y)`
- L16 `measure(wx, wz)`
- L17 `at(x, z)`
- L20 `openWaterHasAllTheWind()`
- L29 `aRoofKeepsItOffAndAHoleInItLetsNoneIn()`
- L30 `land(130)`
- L38 `theLeeOfAHillIsCalm()`
- L50 `aShipHardlyCalmsTheSea()`
- L60 `aPondIsTooSmallForLongWaves()`
- L68 `whatIsNotLoadedIsOpen()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/SmokeTest.java`
The smoke's sight at three heights, the settings' amounts, biomes, and sight inside lava.
<!-- auto -->
- L10 class `SmokeTest`
- L13 `seesAsFarAsPlanned()` — The user's design: some 50 blocks over the lava, 130 halfway up, 400 and more under the roof.
- L22 `shaderThinsTheSame()`
- L28 `biomes()`
- L40 `lavaAsTheGame()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/SwayWindTest.java`
Plants' sway follows the wind.
<!-- auto -->
- L7 class `SwayWindTest`
- L8 `after(speed)`
- L18 `moreWindMovesMore()` — More wind bends, swings and rustles more, nothing moves by itself in still air but a little life, and even ...
- L34 `leansDownwind()` — They lean with the wind, whatever its direction.
- L47 `noJumps()` — The wind turns and freshens at once (a front, /time set): between two frames a plant moves no more than it ...
- L65 `near(d, by)`
- L68 `turbulence()`
- L76 `gustsAreThoseOfThePlants()` — The gusts of sway.glsl, for what has to sway with the plants: none in smooth air, carried along by the wind...
- L93 `rainLeansWithTheWind()` — Rain leans by the wind over its fall speed, and no farther than a limit, in the wind's direction.
- L105 `mistGrowsWithTheRain()` — A drizzle hardly mists, a downpour mists twice as much as a heavy rain.
- L114 `thunderstormsHaveMuchThickerMist()` — Rain turns to snow around the freezing point; its mist stays in rooms near the land and not down in caves.
- L120 `theGroundSoaksInAMinuteAndSplashesGrowWithTheRain()`
- L131 `snowByTheColdAndNoRainMistInCaves()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/VeilPreview.java`
The middle and high clouds without the game: runs their own shaders in a hidden window (veilPreview); prints mean and spread of the patterns.
<!-- auto -->
- L20 class `VeilPreview` — The middle and the high clouds without the game: runs cloud_veil.comp, veil.glsl and the layers of cloudmar...
- L24 `main(a)`
- L63 `pattern(size, define, unit)` — One of the two patterns with all its directions and sizes.
- L88 `program(source)`
- L100 `without(s, begins)` — The source without one function.
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/VertexPinsTest.java`
Tests of the vertex pin counts, with an area number used again.
<!-- auto -->
- L8 class `VertexPinsTest` — Vertices stay in place, and an area keeps its number, for as long as any structure was built from them.
- L10 `aSegmentIsHeldUntilTheLastStructureLetsGo()`
- L27 `anAreaNumberIsUsedAgainOnlyWhenNothingPointsAtIt()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/WaterColumnTest.java`
Depth in open sea, in and under rooms, under water high in the air, and where there is none.
<!-- auto -->
- L8 class `WaterColumnTest` — The water over a place: all of it, not only up to the next air.
- L12 `column(runs)` — Water from (included) to (left out), pairs; the top block of each stands 8/9 high.
- L27 `over(want, column, y)`
- L29 `openSea()`
- L34 `over(112.9, c, -60)`
- L37 `roomsInTheDeep()`
- L41 `over(54.9, half, 4)`
- L42 `over(82.9, half, -20)`
- L46 `waterHighInTheAir()`
- L53 `noWater()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/WaterTest.java`
water.glsl's numbers against what the design asks of each kind of water.
<!-- auto -->
- L13 class `WaterTest` — water.glsl's own numbers against what the design asks of each kind of water, and WaterHere's names.
- L15 record `Look` — Blocks one sees, blocks until a hundredth of the light is left, and the colour that comes back from the deep.
- L17 `row(line)`
- L24 `look(dirt, plants, peat)`
- L41 `everyWaterLooksItsPart()`
- L53 `waterByTheNameOfABiome()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/rt/WeatherGridTest.java`
Blending, jumps, fast flight, failing sources.
<!-- auto -->
- L8 class `WeatherGridTest`
- L13 `ground(g)`
- L16 `marks()`
- L23 `corners()`
- L33 `inTime()` — The clock runs: what is shown is exactly in time, between the mark before and the one after.
- L46 `jump()` — The clock is set: the old picture stays until the new grids are there, then two seconds of blending, and no...
- L70 `standingClock()` — The clock stands (doDaylightCycle off) and a command changes the air: it is seen within seconds, and the mo...
- L87 `notReady()` — Nobody knows the weather: nothing of it is drawn, and it comes and goes over two seconds.
- L102 `flight()` — Flying keeps the eye inside the finest grid.
- L114 `failing()`
<!-- /auto -->

## `src/test/java/net/vulkanmod/halcyon/ui/`

### `src/test/java/net/vulkanmod/halcyon/ui/HalcyonSettingsTest.java`
Settings round trip and broken-file handling.
<!-- auto -->
- L15 class `HalcyonSettingsTest`
- L17 `savedValuesComeBack()`
- L35 `mobsOutOfViewAreKeptByName()`
- L47 `realFarLandIsKept()`
- L61 `lampReachIsKeptByName()`
- L73 `skyIsKeptByName()`
- L101 `lightInWaterIsKept()`
- L116 `ripplesAreKept()`
- L135 `shortWavesAreKept()`
- L149 `wavesAreKept()`
- L160 `wetGroundIsKept()`
- L171 `rainQualityIsKeptByName()`
- L188 `parallaxIsKeptByName()`
- L189 `assertEquals(2, TraceQuality.parallax)`
- L202 `packSettingsComeBack()`
- L221 `radianceCacheComesBack()`
- L233 `brokenOrWrongValuesKeepTheCurrentOnes()`
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/ui/OptionTextTest.java`
A settings option shows its value even without a translator (the crash of 2026-12-30).
<!-- auto -->
- L9 class `OptionTextTest`
- L11 `anOptionWithoutATranslatorShowsItsValue()` — "Real far land" came without a translator: the settings screen crashed as soon as its page was drawn (2026-...
<!-- /auto -->

### `src/test/java/net/vulkanmod/halcyon/ui/SettingsModelTest.java`
Unit tests of the settings model: cost levels, colour and words, presets.
<!-- auto -->
- L13 class `SettingsModelTest`
- L15 `levelsFollowTheMeasuredBands()`
- L24 `assertEquals(Cost.MEDIUM, Cost.of(-0.8)`
- L28 `colourAndWordsAgree()`
- L38 `noPresetOptionsMeansNoSelector()`
- L44 `presetMatchesOnlyWhenEveryListedOptionAgrees()`
<!-- /auto -->

## `tools/`

### `tools/bench.py`
Runs scenes, compares results, measures noise.
