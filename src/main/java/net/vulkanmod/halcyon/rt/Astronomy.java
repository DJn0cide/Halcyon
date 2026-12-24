package net.vulkanmod.halcyon.rt;

/**
 * Where the sun, the moon and the planets stand (docs/plans/M3/astronomy.md): the real Earth's sky, run through faster. A day is the game's; a month (new moon to new moon)
 * takes {@link #MONTH} days, as the game's own moon does, and a year {@link #YEAR} days (user), so 7.5 months instead of the real 12.4: sun and moon have a clock each. The formulas are the usual short ones (Meeus, "Astronomical
 * Algorithms"; planets: JPL's approximate elements), good to about 0.1 degrees, so eclipses come as they do on Earth: at some new and full moons, not at all of them.
 *
 * <p>The afternoon of day 0 (tick 10000) is the full moon of 20 March 2000, 04:44 UT, three hours before the equinox: day 0 has a full moon, as in the game, and is the
 * first day of spring. New and full moons then fall between noon and dusk, a few hours apart from month to month: both kinds of eclipse can be seen.
 * World axes: x east, y up, z south.
 */
public final class Astronomy {
    /** Days of the game from new moon to new moon. The game's moon phase (slimes, cats) follows 8. */
    static final double MONTH = Double.parseDouble(System.getProperty("halcyon.rt.monthDays", "8"));
    /** Days of the game from one spring to the next. Geoforge's seasons have the same 60, from the same day 0; neither mod asks the other. */
    static final double YEAR = Double.parseDouble(System.getProperty("halcyon.rt.yearDays", "60"));
    /** How steeply the moon's path crosses the sun's, against the real 5.1 degrees. With all of it, a hundred of these years (3,300 hours of play) have 77 eclipses of the sun and
     *  not one that is total; so it is a quarter, which nobody sees in the moon's path. */
    private static final double SLANT = Double.parseDouble(System.getProperty("halcyon.rt.moonSlant", "0.25"));
    /** Discs are drawn, and cover each other, this much larger than real, so they read against the stars. */
    static final double DISC = 1.5, MOON_DISC = 1.8;      // the moon a fifth more than the sun, or it would hardly ever cover it whole
    private static final double EPOCH = 78.697, SYNODIC = 29.530588, TROPICAL = 365.2422;      // days since J2000; days from new moon to new moon; days of a year
    private static final double TILT = Math.toRadians(23.4393), SUN_RADIUS = Math.toRadians(0.2666), MOON_RADIUS = Math.toRadians(0.2590), MOON_MEAN = 385000.6;
    /** Radius of the Earth's shadow and half shadow at the moon's distance, as large as the discs are drawn. */
    static final double UMBRA = Math.toRadians(0.70) * DISC, PENUMBRA = Math.toRadians(1.24) * DISC;
    /** Light left in a total eclipse of the sun: the corona and the bright sky around the shadow. */
    static final double DARKEST = 0.004;

    /** Directions in the world, unit length. */
    public final double[] sun = new double[3], moon = new double[3], moonNorth = new double[3];
    /** Rows: a direction in the world times these is one of the star catalogue's (x to right ascension 0, z to the north pole). */
    public final double[][] stars = new double[3][3];
    /** Mercury, Venus, Mars, Jupiter, Saturn: direction as the star catalogue has it, magnitude. */
    public final double[][] planets = new double[5][4];
    public double sunRadius, moonRadius;
    /** Part of the sun's disc the moon leaves free. */
    public double sunSeen;
    /** Moonlight against that of a full moon at its mean distance: by the moon's phase, its distance and the Earth's shadow. */
    public double moonLight;
    /** Angle between the sun and the moon in the sky (radians). */
    public double apart;

    /** a, e, I, L, longitude of perihelion, of the node, and L's change in a century; the Earth last. */
    private static final double[][] ORBITS = {
            {0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628, 48.33076593, 149472.67411175},
            {0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718, 76.67984255, 58517.81538729},
            {1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891, 19140.30268499},
            {5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909, 3034.74612775},
            {9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448, 1222.49362201},
            {1.00000261, 0.01671123, 0, 100.46457166, 102.93768193, 0, 35999.37244981}};

    /** Days since J2000 on Earth for a moment of the game (its day count with the fraction since sunrise): for the sun, the planets and the stars. */
    static double sunDays(double gameDays) { return EPOCH + (gameDays - 10000 / 24000.0) * TROPICAL / YEAR; }
    /** The same for the moon. */
    static double moonDays(double gameDays) { return EPOCH + (gameDays - 10000 / 24000.0) * SYNODIC / MONTH; }

    /** The real sky of a day since 1 January 2000, 12:00. */
    public Astronomy at(double earthDays, double hour, double latitude) { return at(earthDays, earthDays, hour, latitude); }

    /**
     * @param sunDays   {@link #sunDays}
     * @param moonDays  {@link #moonDays}
     * @param hour      the sun's hour angle: 0 at noon, growing towards the west (radians)
     * @param latitude  degrees, north positive
     */
    public Astronomy at(double sunDays, double moonDays, double hour, double latitude) {
        double d = moonDays, D = rad(297.8501921 + 12.19074912 * d), M = rad(357.5291092 + 0.98560028 * d), A = rad(134.9633964 + 13.06499295 * d), F = rad(93.2720950 + 13.22935024 * d);
        double S = rad(357.5291092 + 0.98560028 * sunDays), sunLon = sunLongitude(sunDays), sunDist = 1.00014 - 0.01671 * Math.cos(S) - 0.00014 * Math.cos(2 * S);
        // The moon keeps its place against the sun, so its phases and eclipses come by the month, whatever the year's length.
        double shift = sunLon - sunLongitude(moonDays);
        double lon = shift + rad(218.3164477 + 13.17639648 * d + 6.289 * Math.sin(A) + 1.274 * Math.sin(2 * D - A) + 0.658 * Math.sin(2 * D) + 0.214 * Math.sin(2 * A) - 0.186 * Math.sin(M)
                - 0.114 * Math.sin(2 * F) + 0.059 * Math.sin(2 * D - 2 * A) + 0.057 * Math.sin(2 * D - M - A) + 0.053 * Math.sin(2 * D + A) + 0.046 * Math.sin(2 * D - M)
                - 0.041 * Math.sin(M - A) - 0.035 * Math.sin(D) - 0.030 * Math.sin(M + A));
        double lat = SLANT * rad(5.128 * Math.sin(F) + 0.281 * Math.sin(A + F) + 0.278 * Math.sin(A - F) + 0.173 * Math.sin(2 * D - F) + 0.055 * Math.sin(2 * D - A + F)
                + 0.046 * Math.sin(2 * D - A - F) + 0.033 * Math.sin(2 * D + F));
        double dist = 385000.6 - 20905 * Math.cos(A) - 3699 * Math.cos(2 * D - A) - 2956 * Math.cos(2 * D) - 570 * Math.cos(2 * A) + 246 * Math.cos(2 * D - 2 * A);

        double[] sunEq = equatorial(Math.cos(sunLon), Math.sin(sunLon), 0), moonEq = equatorial(Math.cos(lat) * Math.cos(lon), Math.cos(lat) * Math.sin(lon), Math.sin(lat));
        // The game's clock sets the true sun's hour; everything else hangs on it.
        double turn = hour + Math.atan2(sunEq[1], sunEq[0]), c = Math.cos(turn), s = Math.sin(turn), p = rad(Math.clamp(latitude, -89.9, 89.9)), cp = Math.cos(p), sp = Math.sin(p);
        double[] south = {c, s, 0}, west = {s, -c, 0};      // towards the equator's highest point, towards the west point
        for (int i = 0; i < 3; i++) {
            double pole = i == 2 ? 1 : 0;
            stars[i][0] = -west[i];                          // east
            stars[i][1] = sp * pole + cp * south[i];         // up
            stars[i][2] = -(cp * pole - sp * south[i]);      // south
        }
        toWorld(sunEq, sun);
        toWorld(moonEq, moon);
        toWorld(equatorial(0, 0, 1), moonNorth);             // the moon stands upright on the Earth's orbit, but for 1.5 degrees
        double along = dot(moonNorth, moon), len = Math.sqrt(1 - along * along);
        for (int i = 0; i < 3; i++) moonNorth[i] = (moonNorth[i] - along * moon[i]) / len;

        sunRadius = SUN_RADIUS * DISC / sunDist;
        moonRadius = MOON_RADIUS * MOON_DISC * MOON_MEAN / dist;
        double cos = Math.clamp(dot(sun, moon), -1, 1);
        apart = Math.acos(cos);
        sunSeen = 1 - covered(sunRadius, moonRadius, apart);
        double far = 149597870.7 * sunDist, phase = Math.toDegrees(Math.atan2(far * Math.sin(apart), dist - far * cos));      // the angle between sun and Earth, seen from the moon
        moonLight = Math.pow(10, -0.4 * (0.026 * phase + 4e-9 * Math.pow(phase, 4))) * Math.pow(MOON_MEAN / dist, 2) * outOfShadow(Math.PI - apart, moonRadius);

        planets(sunDays / 36525);
        return this;
    }

    private static double sunLongitude(double d) {
        double m = rad(357.5291092 + 0.98560028 * d);
        return rad(280.46646 + 0.98564736 * d + 1.9146 * Math.sin(m) + 0.019993 * Math.sin(2 * m));
    }

    /** Light on the moon's disc, on average, when its middle is {@code off} away from that of the Earth's shadow. */
    static double outOfShadow(double off, double radius) {
        if (off > PENUMBRA + radius) return 1;
        double sum = 0, all = 0;
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            double x = i / 4.5, y = j / 4.5;
            if (x * x + y * y > 1) continue;
            double t = Math.clamp((Math.hypot(off + x * radius, y * radius) - UMBRA) / (PENUMBRA - UMBRA), 0, 1);
            sum += t * t * (3 - 2 * t);
            all++;
        }
        return Math.max(sum / all, 0.002);
    }

    /** Part of a disc of radius a that one of radius b covers, their middles {@code off} apart. */
    static double covered(double a, double b, double off) {
        if (off >= a + b) return 0;
        if (off <= Math.abs(a - b)) return b >= a ? 1 : b * b / (a * a);
        double x = Math.acos(Math.clamp((off * off + a * a - b * b) / (2 * off * a), -1, 1)), y = Math.acos(Math.clamp((off * off + b * b - a * a) / (2 * off * b), -1, 1));
        return (a * a * (x - Math.sin(2 * x) / 2) + b * b * (y - Math.sin(2 * y) / 2)) / (Math.PI * a * a);
    }

    private void planets(double century) {
        double[] earth = orbit(ORBITS[5], century);
        for (int i = 0; i < 5; i++) {
            double[] h = orbit(ORBITS[i], century), g = {h[0] - earth[0], h[1] - earth[1], h[2] - earth[2]};
            double r = Math.sqrt(dot(h, h)), away = Math.sqrt(dot(g, g)), a = Math.toDegrees(Math.acos(Math.clamp(dot(h, g) / (r * away), -1, 1)));
            double[] q = equatorial(g[0] / away, g[1] / away, g[2] / away);
            System.arraycopy(q, 0, planets[i], 0, 3);
            planets[i][3] = 5 * Math.log10(r * away) + switch (i) {
                case 0 -> -0.42 + 0.038 * a - 0.000273 * a * a + 2e-6 * a * a * a;
                case 1 -> -4.40 + 0.0009 * a + 0.000239 * a * a - 6.5e-7 * a * a * a;
                case 2 -> -1.52 + 0.016 * a;
                case 3 -> -9.40 + 0.005 * a;
                default -> -9.3 + 0.044 * a;      // with rings half open
            };
        }
    }

    /** Position on an orbit around the sun, in the plane of the Earth's (astronomical units). */
    private static double[] orbit(double[] o, double century) {
        double e = o[1], node = rad(o[5]), arg = rad(o[4] - o[5]), incl = rad(o[2]), m = rad(o[3] + o[6] * century - o[4]), E = m + e * Math.sin(m);
        for (int i = 0; i < 6; i++) E -= (E - e * Math.sin(E) - m) / (1 - e * Math.cos(E));
        double x = o[0] * (Math.cos(E) - e), y = o[0] * Math.sqrt(1 - e * e) * Math.sin(E);
        double u = x * Math.cos(arg) - y * Math.sin(arg), v = x * Math.sin(arg) + y * Math.cos(arg);
        return new double[]{u * Math.cos(node) - v * Math.cos(incl) * Math.sin(node), u * Math.sin(node) + v * Math.cos(incl) * Math.cos(node), v * Math.sin(incl)};
    }

    /** From the plane of the Earth's orbit to that of its equator. */
    private static double[] equatorial(double x, double y, double z) {
        return new double[]{x, y * Math.cos(TILT) - z * Math.sin(TILT), y * Math.sin(TILT) + z * Math.cos(TILT)};
    }

    private void toWorld(double[] eq, double[] out) {
        for (int j = 0; j < 3; j++) out[j] = stars[0][j] * eq[0] + stars[1][j] * eq[1] + stars[2][j] * eq[2];
    }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static double rad(double degrees) { return Math.toRadians(degrees); }
}
