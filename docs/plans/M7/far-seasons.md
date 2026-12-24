# Plants of far land in the colours of the season
From Geoforge's seasons, step 1 (`ModCreation/docs/superpowers/plans/2026-12-24-seasons-1-calendar.md`, task 7). Branch `season-colours`. Loaded chunks need nothing here: Geoforge changes the
colour the block colour rules give. Far tiles keep plain colours, as Geoforge leaves the fake world of `FarColours.ASK` alone, and the shader turns them.

| Part | What it does |
|---|---|
| `FarWorld.plant(state)`, `seasons(...)` | Farfield's answers, from Geoforge: how a block turns (kind and autumn colour); yellow, orange, grey at a grid of places. Other worlds: 0, false |
| `FarColours` | the plant beside each colour. A colour's number goes by colour **and** plant: a pine and an oak of the same green part in autumn. Only blocks with a tint in their model |
| `FarSeasons` | the grid: 64 x 64 points over the whole view, 8 heights from the sea to the highest land; 128 KB behind colours and plants in the same buffer, so no new pointer |
| `FarLand.seasons` | asks every 2 seconds and for every new view, on the lamps' thread; uploads only if something changed (eight times a day) |
| `farlight.glsl` | `farColourAt`: reads the grid smoothly and mixes in sRGB as Geoforge's `PlantSeason.mix`. No seasons or no plant: one word read, no more |

- **The same numbers in two repositories:** `TREE_STRAW` and the others in `farlight.glsl` and in `PlantSeason`. `FarSeasonsTest` holds the shader's formula against 1,000 of Geoforge's own answers
  (`src/test/resources/plant_mix.txt`); after a change there, make that file anew.
- The grid has its corner in world blocks and stays right when the view moves, until the next one comes.
- Left out: neighbours a little earlier or later than each other (loaded chunks have it), and the bed under water.

## Measured (2026-12-24, RX 9070 XT, 1440p, FSR Quality, 12 chunks, far land 8192, forest at -304872 300 -68344, day 38, settled, three pairs in one launch)
Far pass 1.027 ms with seasons, 1.008 without: **0.02 ms**. Looked at on days 5, 20, 38 and 50: larches and oaks turn, firs stay, no edge in the trees' colours where the loaded chunks end.
- **Gotcha:** an autumn colour goes through the hue of its leaf's texture first (`FarColours.through`): Nature's Spirit's larch leaves are blueish, and without it far larches were redder than loaded ones.
- **Gotcha:** the first scene of a launch still shows rough tiles and is 0.2 ms cheaper: never compare against it.
