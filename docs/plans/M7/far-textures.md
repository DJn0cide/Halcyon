# Far land like the loaded land: colours, textures, plants (2026-12-30)
Goal (user, 2026-12-29 and 30): far land has the colours of the real chunks; close behind them it shows the blocks' real textures (settings: how far, how sharp); flowers and other plants of real
far land show, too, drawn where there are textures, as a tint of their block beyond. Guessed land gets no plants of its own.

## Colours
- A block has a colour for its top and one for its sides (`FarColours`: the side facing north, with its tinted overlay). One colour from the top made trunks orange and slopes green.
- **Shade** (`FarLayout.shade`, worked out on the tile threads, 4 bits a run): how much of the sky the columns two and five to each side hide. In the shader (`farOpen`) it takes light from the
  sky, and beyond the sun's rays from the sun: the ground of a wood is dark. Looked up per pixel it cost 0.4 ms.

## Textures
- `FAR_FACES` in the colour table: 8 words a colour: side colour, the top's picture (place in the atlas, size, mean and how much of it is no hole), the same for the sides, the bare top below a plant.
- The picture is a factor around its mean (`farSkin`), so it fades out over the last fifth of its distance without a change of colour. Holes in leaves are dark, not open.
- `fp.lens.w`: blocks to where the textures end; its fraction times 4: by how many halvings the picture is at least smaller.

## Plants
- Farfield's `ChunkReader` gives a plant as a run of its own (`docs/real-chunks.md` there). `FarLayout`: in the finest tiles a run with 15 in the place of the shade, else only the tint of the block
  below (`Look.under`). `heights` keeps the land's own height and, above its 12 bits, how much higher plants reach: only rays that look for plants pay for them.
- Drawn (`farCross`): two crossed pictures, a little beside the middle of the block. The walk stops at the block, the test is done outside its loop, and through a hole it goes on from there. Only rays from the
  eye; the sun's and the mirror's go through. With far textures off a walk without all that is used (`NO_PLANTS`).
- Light (`farStands`): they stand upright and let no light through, as loaded plants more than 48 blocks off. Lit like ground they were a bright yellow belt wherever the sun is ahead.
- From afar (`farMeadow`): the flatter one looks, the more of the ground they hide (`farCover`), and they shade it. Guessed grass is taken to have a quarter of it (`GRASS_FILL`; it was a fixed darkening).
- Land counts as real when its tile holds a plant: only then is bare grass drawn bare.

## Settings (user, 2026-12-29)
Category Far land: **Far textures** Off, 2x, 4x render distance (default 2x); **Far texture resolution** Full, 1/2, 1/4 (default 1/2). `farTextures`, `farTextureHalved`; scenes: `@farTextures=0|2|4`, `@farHalved=0|1|2`.

## Checked
`@far=2` draws far land over the loaded chunks: same place, same light, exposure fixed with `-Dhalcyon.exposure=0.5`. Red and green within about 15 % of the real chunks, blue too low; textures and plants cost 0.3 ms. Numbers and scenes: `debug/far-textures/profile.md`.

## Gotchas
- Compare colours only with the exposure fixed: darker land makes the whole picture brighter.
- `FarLayout.PLANT` runs must be skipped by everything that reads runs (`far_sun.comp`, `fog_ground.comp`, `farSteps`), and `runs >> 12` has the shade above the colour: mask 16 bits.
- **Registers:** what a loop's body needs is held for every step and every pixel. Far land is two shaders for that (`far_walk.comp` finds, `far.comp` lights), and `farSee` calls the walk in one place.
- Farfield's `READER` goes up when what is kept of a chunk changes: every store is read anew once.
