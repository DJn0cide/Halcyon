package net.vulkanmod.halcyon.rt;

import net.vulkanmod.halcyon.api.WeatherSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The picture we ship: assets/vulkanmod/halcyon/clouds/shape.png, painted over or not. */
class CloudShapesTest {
    private static final CloudShapes S = load();
    private static CloudShapes load() {
        try (var in = CloudShapesTest.class.getResourceAsStream("/assets/vulkanmod/halcyon/clouds/shape.png")) { return CloudShapes.load(in); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    private static double density(double s, double h, double i, double l) { return S.at(s, h, i, l)[0]; }
    /** Strength from which on it is cloud at this height, 2 where never. */
    private static double edge(double h, double i, double l) {
        for (double s = 0; s <= 1; s += 0.01) if (density(s, h, i, l) > 0.2) return s;
        return 2;
    }

    @Test void anvilOverhangsItsBase() {
        assertEquals(0, density(0.4, 0.05, 1, 0), 0.02);
        assertTrue(density(0.45, 0.88, 1, 0) > 0.2);
    }
    @Test void anvilIsWiderThanItsNeck() { assertTrue(edge(0.88, 1, 0) < edge(0.5, 1, 0) - 0.15); }
    @Test void heapsNarrowUpward() {
        double last = 0;
        for (double h = 0.1; h < 0.95; h += 0.1) { double e = edge(h, 0.4, 0); assertTrue(e >= last - 0.011, "at " + h); last = e; }
        assertTrue(edge(0.8, 0.4, 0) > edge(0.1, 0.4, 0) + 0.2);
    }
    @Test void deckIsFlat() { assertEquals(density(0.8, 0.2, 0, 1), density(0.8, 0.6, 0, 1), 0.25 * density(0.8, 0.6, 0, 1)); }
    @Test void baseIsOneEdge() { for (double i = 0; i <= 1; i += 0.1) assertEquals(0.5, edge(0.05, i, 0), 0.1, "instability " + i); }
    @Test void nothingAboveOrBelow() { for (double i = 0; i <= 1; i += 0.1) for (double s = 0; s <= 1; s += 0.1) { assertEquals(0, density(s, 0, i, 0), 0.02); assertEquals(0, density(s, 1, i, 0), 0.02); } }
    /** From tile to tile a cloud's edge moves by little, so blending two of them makes one edge and not two. */
    @Test void neighbouringTilesAreClose() {
        for (int l = 0; l < 16; l++) for (int i = 0; i < 15; i++) for (int h = 3; h < 60; h++) {
            double a = edge(h / 63.0, i / 15.0, l / 15.0), b = edge(h / 63.0, (i + 1) / 15.0, l / 15.0);
            if (a <= 1 && b <= 1) assertEquals(a, b, 0.1, "tile " + i + "," + l + " height " + h);
        }
    }
    /** Under rain the sky is closed: even its thinnest places are ten times as thick as one can see through. */
    @Test void rainIsNeverThin() {
        for (float inst : new float[]{0, 0.2f, 0.5f, 1}) for (float lid : new float[]{0, 1}) for (float storm : new float[]{0, 0.5f, 1}) for (float rain : new float[]{0.01f, 0.3f, 1}) {
            float[] v = new float[WeatherSource.VALUES], c = new float[CloudModel.VALUES];
            v[WeatherSource.TEMPERATURE] = 15; v[WeatherSource.DEW_POINT] = 11; v[WeatherSource.HUMIDITY_LOW] = 1; v[WeatherSource.RISING] = 0.2f; v[WeatherSource.INSTABILITY] = inst;
            v[WeatherSource.LID_HEIGHT] = 300; v[WeatherSource.LID_STRENGTH] = lid; v[WeatherSource.STORM] = storm; v[WeatherSource.RAIN] = rain;
            CloudModel.cloud(v, 0, c, 0);
            double s = CloudNoise.strength(-2.2, c[CloudModel.COVER]), sum = 0;          // one place in a hundred has less
            for (int h = 0; h < 200; h++) sum += density(s, (h + 0.5) / 200, c[CloudModel.INSTABLE], c[CloudModel.LID]) * c[CloudModel.THICK] / 200 * CloudShapes.THICKEST;
            assertTrue(sum >= 10, "instability " + inst + ", lid " + lid + ", storm " + storm + ", rain " + rain + ": " + sum);
        }
    }
}
