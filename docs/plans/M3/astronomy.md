# Real sky: orbits, phases, eclipses, stars (2026-12-24, user request)

## Files
- `rt/Astronomy.java` (plain maths, `AstronomyTest`): where the sun, moon and five planets stand for a day count, an hour angle and a latitude. Formulas for the real Earth (Meeus' short ones,
  JPL's approximate elements), checked against real eclipses of 1999, 2000 and 2001.
- `rt/SkyPass.java`: feeds them to the shaders (`SkyParams`, 208 bytes; the first 64 for everyone, the rest for `celestial.glsl`) and builds the sky tables, at night a second pair for the moon.
- `rt/StarSky.java` + `celestial.glsl`: what a ray that leaves the world sees. 9,096 stars of the Bright Star Catalogue as points, sorted into 6 x 32 x 32 cells of a cube map (a ray looks at 1 to 6);
  the Milky Way (4096 x 2048, 32 MB of video memory) for everything fainter; the moon's colour and normals.
- `tools/sky/bake.py` makes the files in `assets/vulkanmod/halcyon/sky/` from NASA's; the sources are not in the repository, their addresses are below.

## Time
- **Day:** the game's clock is the sun's hour angle, so the sun's highest point stays at noon. Its height follows the latitude (`FarWorld.latitude`, Geoforge's; 40 without) and the season.
- **Month: 8 days**, like the game's moon phases. **Year: 60 days** (user, 2026-12-24; the real 12.4 months would be 98.9), as Geoforge's seasons,
  which start on the same day 0; neither mod asks the other. Day 0 is the first day of spring with a full moon (20 March 2000).
- Sun, planets and stars go by the year (`sunDays`), the moon by the month (`moonDays`); it keeps its real place **against the sun**, so phases and new moons are those of the month. With equal days
  for both it is the real sky, which the test checks against real eclipses. Spring and summer are 1 day of 30 longer than autumn and winter, as on Earth.
- New and full moons come at tick 10000 on average, some hours earlier or later, so both kinds of eclipse can be seen.
- **Not real:** the moon's path is tilted against the sun's by a quarter of the real 5.1 degrees, and its disc is drawn 1.8 times real size (the sun's 1.5 times). With real values total
  eclipses hardly ever came. Now, in 6,000 days (a hundred years) at 45 degrees north: 208 eclipses of the sun, 17 of them total, 251 of the moon (`-DeclipseDays=6000` for the test, whose limits are for 990).
- The game does not know: monsters, sleep and daylight sensors follow its clock, also where it is polar night.

## Light
- Moonlight: 1/240 of the sun at full moon (1/540 until 2026-12-25, too dark for the user; the real 1/400,000 would be black), by the real curve below that: a half moon gives a tenth. Stars and airglow stay as they were at 1/540 (`SkyPass.NIGHT`): nights without a moon are almost black, as the user wants them. The Earth's shadow and the moon's distance count, too.
- The moon now lights the air: a blue night sky that hides faint stars, as in reality.
- Stars, planets and the Milky Way have their real brightness **against the moonlight** (`misc.y`: radiance per cd/m2). By day that would show them, so it fades with the light of the air.
- **Stars are for the eye alone** (2026-12-24, user): reflected and scattered rays do not see stars, planets or the Milky Way (`celestial(.., eye)`), only the even `STARLIGHT`; single stars made
  sparkles on water and glass. Through a pane of glass (`straight()`) they still show.
- **Moonless land is nearly black** (user): `STARLIGHT`, about 2 of 255 on grass (before 16). Particles and rain follow (`SkyPass.overlaySky`, `Overlay.dimmed`): the game's own night light does not know the moon. Glowing gas is some fifty times stronger than the eye would see it, as in photographs.
- **Eyes used to the dark** (`SkyPass.nightEyes`): the night sky alone is drawn up to 5.5 EV brighter, without moon, dusk or lamps in view. Until 2026-12-24 the exposure went up by as much, which
  lit every trace of light on the land and all its noise 45 times.
- The moon's disc is real by day (0.39) and never brighter than the exposure can show at night. In mirrors it keeps its full light, for the glitter on water.
- Eclipse of the sun: `geo.y` falls with the free part of the disc, down to 0.4 %; then the corona and a sunset all around.

## Checked (RX 9070 XT, 1440p, FSR Quality)
Scenes `astro-*` (`-PhalcyonLatitude=40`). Forest 4.88 ms, 4.84 on `main` the same evening. Sky tables 0.03 ms by day, 0.05 at night. All other test scenes run with `-PhalcyonPlainSky=true`
(sun straight over the equator, full moon opposite), so their pictures stay comparable by day; at night the sky is no longer black.

## Switches (dev)
`-PhalcyonLatitude=<degrees>`, `-PhalcyonMonthDays=<days>`, `-PhalcyonYearDays=<days>`, `-PhalcyonMoonSlant=<share of 5.1 degrees>`, `-PhalcyonPlainSky=true`.
See an eclipse (45 degrees north): `/time set 22186800` total sun, `6440980` total sun, `4237440` moon. Milky Way: `498000` (worked out, not looked at).

## Sources (free to use, credit them)
- NASA/Goddard Space Flight Center Scientific Visualization Studio, "Deep Star Maps 2020" (science.nasa.gov/svs/deep-star-maps-2020): `milkyway_2020_4k.exr`, `hiptyc_2020_4k.exr`. Made from ESA's Gaia DR2,
  Hipparcos-2 and Tycho-2 (their own terms were not looked up).
- Bright Star Catalogue, 5th edition, from NASA's HEASARC: `heasarc_bsc5p.tdat.gz`.
- Hydrogen alpha map (VTSS, SHASSA), from NASA's SkyView, survey "H-alpha Comp", public domain: `Position=0,0&Coordinates=J2000&Projection=Car&Pixels=3600,1800&Size=360,180&Return=FITS`.
- The moon: photograph by DJn0cide, who also made the normal map from it (`tools/sky/moon*.webp`). Turned 45 degrees so north is up; the normal map's rim is left out (it was the picture's edge).
- Andromeda and Triangulum are drawn by formula: the star maps do not have them.
