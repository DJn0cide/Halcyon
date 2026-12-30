package net.vulkanmod.halcyon.rt;

import com.farfield.api.FarWorld;
import com.farfield.core.FarView;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Plants of far land in the colours of the season: numbers of colours, the grid, and the shader's formula against Geoforge's own. */
class FarSeasonsTest {
    @Test void plantsOfOneGreenThatTurnDifferentlyHaveTwoNumbers() {
        FarColours c = new FarColours();
        int oak = c.number(0x04507030, 1 | 0xB5561E << 8, 0), pine = c.number(0x04507030, 2, 0), wool = c.number(0x04507030, 0, 0);
        assertNotEquals(oak, pine); assertNotEquals(oak, wool); assertNotEquals(pine, wool);
        assertEquals(oak, c.number(0x04507030, 1 | 0xB5561E << 8, 0));
        assertEquals(1 | 0xB5561E << 8, c.plants(oak, oak + 1)[0]);
        assertEquals(0x04507030, c.range(oak, oak + 1)[0]);
    }

    /** A leaf's texture need not be grey: a loaded larch is its blueish texture times gold. */
    @Test void theTexturesOwnHueStaysInAutumn() {
        float[] larch = {FarColours.linear(121), FarColours.linear(140), FarColours.linear(164)}, grey = {0.2f, 0.2f, 0.2f};
        int plant = 1 | 0xD8A03A << 8, seen = FarColours.through(plant, larch);
        assertEquals(1, seen & 255);
        double[] want = {121 * 0xD8, 140 * 0xA0, 164 * 0x3A};
        double most = Math.max(want[0], want[1]);
        for (int i = 0; i < 3; i++) assertEquals(want[i] / most * 255, seen >>> 24 - 8 * i & 255, 6, "" + i);
        int plain = FarColours.through(plant, grey);
        assertEquals(160.0 / 216 * 255, plain >>> 16 & 255, 3);
        assertEquals(2, FarColours.through(2, larch));
        assertEquals(plant, FarColours.through(plant, new float[3]));
    }

    private static final class Fake implements FarWorld {
        boolean on = true;
        @Override public double planetRadius() { return 1e9; }
        @Override public int floor() { return -512; }
        @Override public void request(List<FarView.Place> q, List<FarView.Place> f, List<FarView.Place> b, Ready r) {}
        @Override public void threads(int count) {}
        @Override public boolean seasons(double x0, double z0, double step, int across, double y0, double yStep, int high, byte[] out) {
            for (int i = 0; i < out.length; i++) out[i] = (byte) i;
            return on;
        }
    }

    @Test void theGridAndItsPlace() {
        Fake w = new Fake();
        int[] g = FarSeasons.grid(w, -5000, 7000, 1500, 63, 100);
        assertEquals(FarSeasons.WORDS, g.length);
        assertEquals(1, g[0]); assertEquals(-5000, g[1]); assertEquals(7000, g[2]);
        assertEquals(1500f, Float.intBitsToFloat(g[3])); assertEquals(63f, Float.intBitsToFloat(g[4])); assertEquals(100f, Float.intBitsToFloat(g[5]));
        assertEquals(0x03020100, g[FarSeasons.HEAD]);
        w.on = false;
        assertEquals(0, FarSeasons.grid(w, 0, 0, 1, 63, 100)[0]);
    }

    private static String shader;
    private static double number(String name) {
        var m = Pattern.compile("\\b" + name + " = ([0-9.]+)").matcher(shader);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }

    /** farTurned in farlight.glsl, line by line, with the numbers that stand there. */
    private static double[] turned(double[] c, int kind, int autumn, double yellow, double orange, double grey) {
        double light = light(c);
        double[] straw = {194 / 255.0, 176 / 255.0, 74 / 255.0}, own = {(autumn >> 16 & 255) / 255.0, (autumn >> 8 & 255) / 255.0, (autumn & 255) / 255.0};
        double a = kind == 1 ? yellow * number("TREE_STRAW") : kind == 3 ? Math.max(yellow, 0.8 * orange) * number("GRASS_STRAW") : 0;
        double b = kind == 1 ? orange * number("AUTUMN_MOST") : 0, g = grey * (kind == 2 ? number("EVERGREEN_GREY") : number("GREY_MOST"));
        double[] out = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = c[i] + (straw[i] * light / light(straw) - c[i]) * a;
            v += (own[i] * light / Math.max(1 / 255.0, light(own)) - v) * b;
            out[i] = Math.clamp(v + (light - v) * g, 0, 1);
        }
        return out;
    }
    private static double light(double[] c) { return 0.30 * c[0] + 0.59 * c[1] + 0.11 * c[2]; }

    @Test void theShaderMixesAsGeoforge() throws Exception {
        shader = Files.readString(Path.of("src/main/resources/assets/vulkanmod/halcyon/farlight.glsl")) + Files.readString(Path.of("src/main/resources/assets/vulkanmod/halcyon/farwalk.glsl"));
        assertTrue(shader.contains("FAR_STRAW = vec3(194.0, 176.0, 74.0) / 255.0"));
        assertEquals(FarColours.MOST, number("FAR_PLANTS")); assertEquals(2 * FarColours.MOST, number("FAR_SEASONS")); assertEquals(FarSeasons.FACES, number("FAR_FACES"));
        int n = 0;
        for (String l : Files.readAllLines(Path.of("src/test/resources/plant_mix.txt"))) {
            if (l.startsWith("#")) continue;
            String[] w = l.split(" ");
            int c = Integer.parseInt(w[0], 16), want = Integer.parseInt(w[6], 16);
            double[] got = turned(new double[]{(c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0}, Integer.parseInt(w[1]), Integer.parseInt(w[2], 16),
                Integer.parseInt(w[3]) / 255.0, Integer.parseInt(w[4]) / 255.0, Integer.parseInt(w[5]) / 255.0);
            for (int i = 0; i < 3; i++) assertEquals(want >> 16 - 8 * i & 255, got[i] * 255, 2, l);
            n++;
        }
        assertEquals(1000, n);
    }
}
