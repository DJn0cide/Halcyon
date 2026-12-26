# W4 Fog and light shafts (2026-12-25, branch `fog`)
Design and plan: `docs/superpowers/` of Geoforge, `2026-12-25-weather-*`. Numbers: `debug/fog/profile.md`. Builds on the haze (`air.md`). Runs only with far land (Farfield), whose columns tell the land's shape.

## Who does what
| Part | Job |
|---|---|
| Geoforge `Weather` | two values a place: `CHILL` (how much colder the air at the ground is than above, clear calm nights) and `WATER_TEMPERATURE` |
| `FogModel` | those to two amounts: `valley` (cold air below its dew point, needs plants or water) and `steam` (water 3-11 degrees warmer than calm air). Geoforge's `WeatherTest` (`foggyMornings`, `foggyForests`) has the same rules: **change both** |
| `HazeModel`, `CloudModel` | carry them to the card in values that were free (`FOG`, `STEAM`) |
| `FogMap`: `fog_ground.comp`, `fog_map.comp` | 256 x 256 places of 32 blocks, fixed to the world: how deep a place lies below the land around, is it water; from that density, top and softness. An eighth a frame |
| `fog.glsl` | fog at a place and a height, between two heights (exact), what sunlight gets through and what is scattered; `fogOnLand` dims the sun on what lies in or under fog |
| `NearAir`, `AIR_RAYS` in `shade.comp` | near grid 80 x 45 x 64 to 256 blocks: does the sun or moon reach the cell (one ray), light from all sides (open cells: worked out; under a roof: one random ray), lamps through the light tree. A quarter of the cells a frame, kept 12 to 24 looks |
| `near_air.comp` | adds up fog and haze from the eye on, 160 x 90 x 64; lamps in hands without history |
| `air_lay.comp` | lays it over the picture: the haze of the first 256 blocks taken out and the near grid's put in. Distant fog: on the clouds' rays (`softUpTo`); only under a sky without clouds walked here, pixel by pixel (14 steps) |

| `CaveFog` | damp air deep in caves, from the biomes around the camera |

## Forests
What plants breathe out (`BREATH`, Geoforge) lifts the dew point under the trees: `FogModel.forest`, value 15 of the clouds' (`CloudModel.FOREST`). Warm damp lands breathe most, at dusk and dawn, not in wind.
`fog_ground.comp` also measures the share under crowns; `fog_map.comp` lays fog up to 9 blocks over the ground there, thin where no trees stand.

## Caves
From halfway between the land's height and the lava (`WeatherSource.lava`; without it 10 blocks over the world's floor) the air thickens with the square of the way down (`caveFog` in `fog.glsl`, `THICKEST` at the lava).
Damp by biome, 27 samples around the camera, eased: lush 1.8, dripstone 1.2, common 1, cold 0.3, ice, desert and badlands 0.2. A cave without a biome of its own has the land's above it. Lit by the near grid's rays, so it needs High or Ultra.

## How it looks right
- **Shafts** are the haze and the fog in the near grid with the sun's ray in them; the same grid keeps caves clear: fog needs `open` (share of the sky seen) above 0.08.
- **Order:** laid after the clouds from below them, before them from above.
- **Lamps** get weaker by the fog between (`gLampFar`) and are looked at both ways at once, or their glow shows blots.

## Settings
Page Sky, "Fog and light shafts"; saved; `-Dhalcyon.fog=`, scene key `fog`: `off`, `low` (no near grid: no shafts, no lamp glow), `high`, `ultra` (all cells every frame, 24 steps).

## Gotchas
- `FarParamsTest` checks `farparams.glsl` against the Java that writes it. Fog was 16 bytes off at first (`CloudPass.PARAM_BYTES` said 256, was 240): no error, no fog, just nothing there.
- `fogWaves.zw` and `held` are written when the fog is recorded, not in `FarPass.prepare`: the lamps in hands are only known after shading was recorded.
- The near grid's rays use shade.comp's second push constant for their own flags; `ShadePass` pushes its own again after.
- At a tile's edge far land's columns keep their caves (`FarLayout`: the neighbour is unknown). "The last run under air" was then a cavern 500 blocks down, and one such column drew the fog of 600 blocks around into the depths,
  but only once the real chunks of a place had been stored: the first photographs had fog, those of an hour later none. `fog_ground.comp` now stops at ground 8 blocks thick.
- **Places that are whole blocks lie on the edge between two columns**, where rounding chooses one, anew with every step of the eye. `fog_ground.comp` sampled there: trunk or ground by turns, and the fog jumped every
  eighth frame as one walked. Sample half a block off (`far_sun.comp` a quarter).
- A cell inside rock sees back faces: rays from covered cells must not cull them, or rock lets the sun through.
- Test weather keys: `chill:`, `lake:` (water temperature) and `breath:` besides those of `air.md`; without them no fog in fixed weather.

## Left
Water and glass mirror the scene without fog. Rain and snow thickening the air come with W5.
