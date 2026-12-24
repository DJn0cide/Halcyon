package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AstronomyTest {
    private static Astronomy sky(double earthDays) { return new Astronomy().at(earthDays, 0, 45); }
    private static Astronomy day(double gameDays) { return new Astronomy().at(Astronomy.sunDays(gameDays), Astronomy.moonDays(gameDays), 0, 45); }
    private static double degrees(double[] v) { return Math.toDegrees(Math.asin(v[1])); }

    @Test void realEclipses() {
        assertTrue(Math.toDegrees(sky(-143.04).apart) < 0.6, "sun, 11 August 1999");
        assertTrue(Math.toDegrees(sky(537.0).apart) < 0.7, "sun, 21 June 2001");
        assertTrue(Math.toDegrees(Math.PI - sky(19.7).apart) < 0.5, "moon, 21 January 2000");
        assertTrue(sky(19.7).moonLight < 0.01);
    }

    @Test void theFirstDayHasAFullMoonAndIsSpring() {
        Astronomy a = day(10000 / 24000.0);
        assertTrue(Math.toDegrees(a.apart) > 174);
        assertEquals(45, degrees(a.sun), 0.3);      // noon height at the equinox: 90 - latitude
        assertTrue(day(4.42).moonLight < 0.01, "new moon four days later");
        assertEquals(0.09, day(2.42).moonLight, 0.04, "half moon: a tenth of the full moon's light");
    }

    @Test void theYearHasSixtyDays() {
        assertEquals(45, degrees(day(0.42).sun), 1);
        assertEquals(68.4, degrees(day(15.42).sun), 1);
        assertEquals(45, degrees(day(30.42).sun), 2);      // spring and summer are three days of 186 longer than half a year, as on Earth
        assertEquals(21.6, degrees(day(45.42).sun), 1);
    }

    /** The moon's distance from the sun in the sky, so its phases and the days of new and full moons, do not depend on how long a year is. */
    @Test void theMoonKeepsItsMonth() {
        for (int i = 0; i < 200; i++) {
            double t = i * 0.6;
            assertEquals(sky(Astronomy.moonDays(t)).apart, day(t).apart, 0.02, "day " + t);
        }
    }

    @Test void theSunsPath() {
        double year = 365.2422, june = 172.0 - 1 + 0.5;      // 21 June 2000
        Astronomy a = new Astronomy();
        assertEquals(90 - 45 + 23.4, degrees(a.at(june, 0, 45).sun), 0.3);
        assertTrue(a.sun[2] > 0, "at noon in the south");
        assertEquals(90 - 45 - 23.4, degrees(a.at(june + year / 2, 0, 45).sun), 0.3);
        assertTrue(degrees(a.at(june, Math.PI, 80).sun) > 0, "midnight sun");
        assertTrue(a.at(june, 0, -45).sun[2] < 0, "south of the equator at noon in the north");
        assertTrue(a.at(78.7, -Math.PI / 2, 45).sun[0] > 0.99, "rises in the east");
        assertTrue(a.at(78.7, Math.PI / 2, 45).sun[0] < -0.99, "sets in the west");
    }

    @Test void theStarsTurnAroundThePole() {
        for (double h = 0; h < 6; h++) {
            Astronomy a = new Astronomy().at(100, h, 50);
            assertEquals(Math.sin(Math.toRadians(50)), a.stars[2][1], 1e-9);      // the pole stands as high as the latitude
            double[] back = new double[3];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) back[i] += a.stars[i][j] * a.sun[j];
            assertEquals(Math.sin(Math.toRadians(23.4393)) * Math.sin(Math.toRadians(280.46646 + 98.564736 + 1.9146 * Math.sin(Math.toRadians(357.529 + 98.56)))), back[2], 1e-3);
        }
    }

    @Test void discs() {
        assertEquals(1, Astronomy.covered(1, 1.01, 0));
        assertEquals(0, Astronomy.covered(1, 1, 2));
        assertEquals(0.391, Astronomy.covered(1, 1, 1), 0.001);
    }

    /** What the docs quote: the first eclipses of the sun and the moon seen at 45 degrees north. */
    @Test void eclipsesComeButNotEveryMonth() {
        int sun = 0, total = 0, moon = 0;
        Astronomy a = new Astronomy();
        for (long day = 0; day < Integer.getInteger("eclipseDays", 990); day++) {
            double best = 1, most = 1; int when = 0, night = 0;
            for (int t = 0; t < 24000; t += 20) {
                double f = t / 24000.0 - 0.25; f -= Math.floor(f);
                double hour = (f * 2 + 0.5 - Math.cos(f * Math.PI) / 2) / 3 * 2 * Math.PI;
                a.at(Astronomy.sunDays(day + t / 24000.0), Astronomy.moonDays(day + t / 24000.0), hour, 45);
                if (a.sun[1] > 0.05 && a.sunSeen < best) { best = a.sunSeen; when = t; }
                double shadow = Astronomy.outOfShadow(Math.PI - a.apart, a.moonRadius);
                if (a.moon[1] > 0.05 && shadow < most) { most = shadow; night = t; }
            }
            if (best < 0.9) { sun++; if (best < 1e-6) total++; if (sun < 8 || best < 1e-6) System.out.printf("sun: day %d tick %d, %.3f left: /time set %d%n", day, when, best, day * 24000 + when); }
            if (most < 0.5) { moon++; if (moon < 8) System.out.printf("moon: day %d tick %d, %.3f left: /time set %d%n", day, night, most, day * 24000 + night); }
        }
        System.out.printf("in %d days: %d eclipses of the sun, %d total, %d of the moon%n", Integer.getInteger("eclipseDays", 990), sun, total, moon);
        assertTrue(sun > 3 && sun < 60 && moon > 3 && moon < 60);
    }
}
