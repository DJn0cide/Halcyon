package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** water.glsl's own numbers against what the design asks of each kind of water, and WaterHere's names. */
class WaterTest {
    /** Blocks one sees, blocks until a hundredth of the light is left, and the colour that comes back from the deep. */
    private record Look(double sees, double dark, double[] back) {}

    private static double[] row(String line) {
        double[] v = new double[12];
        Matcher m = Pattern.compile("vec3\\(([\\d.]+), ([\\d.]+), ([\\d.]+)\\)").matcher(line);
        for (int k = 0; m.find(); k += 3) for (int i = 0; i < 3; i++) v[k + i] = Double.parseDouble(m.group(i + 1));
        return v;
    }

    private static Look look(double dirt, double plants, double peat) throws Exception {
        double[] takes = null, sends = null, what = {1, dirt, plants, peat}, back = new double[3];
        for (String l : Files.readAllLines(Path.of("src/main/resources/assets/vulkanmod/halcyon/water.glsl"))) {
            if (l.contains("vec3 takes =")) takes = row(l);
            if (l.contains("vec3 sends =")) sends = row(l);
        }
        double sees = 0, dark = 0;
        for (int i = 0; i < 3; i++) {
            double t = 0, s = 0;
            for (int k = 0; k < 4; k++) { t += what[k] * takes[3 * k + i]; s += what[k] * sends[3 * k + i]; }
            sees = Math.max(sees, 3.9 / (t + s));
            dark = Math.max(dark, 4.6 / (t + 0.3 * s));
            back[i] = s / (t + s + 1.1 * (t + 0.3 * s));
        }
        return new Look(sees, dark, back);
    }

    @Test void everyWaterLooksItsPart() throws Exception {
        Look ocean = look(0, 0.025, 0), warm = look(0.05, 0.06, 0), cool = look(0.08, 0.18, 0), mud = look(0.7, 0.13, 0), marsh = look(0.18, 0.63, 0.47), bog = look(0.1, 0.05, 0.5);
        assertTrue(ocean.sees > 35 && ocean.dark > 70 && ocean.dark < 130, "the ocean is clear, and black where it is deep: " + ocean);
        assertTrue(warm.sees < ocean.sees && cool.sees < warm.sees && mud.sees < 6 && marsh.sees < 6);
        assertTrue(mud.dark < 12 && marsh.dark < 10);
        assertTrue(ocean.back[2] > ocean.back[1] && ocean.back[1] > 3 * ocean.back[0], "blue with a hint of green");
        assertTrue(warm.back[1] > warm.back[0] * 2 && warm.back[2] > warm.back[0] * 1.5, "turquoise");
        assertTrue(mud.back[0] > 1.5 * mud.back[2], "brown");
        assertTrue(marsh.back[1] > marsh.back[0] && marsh.back[0] > marsh.back[2], "dark green");
        assertTrue(bog.back[0] > bog.back[1], "tea");
    }

    @Test void waterByTheNameOfABiome() {
        assertTrue(WaterHere.of("mangrove_swamp")[1] > 0.5 && WaterHere.of("mangrove_swamp")[2] > 0.4);
        assertTrue(WaterHere.of("deep_cold_ocean")[1] < 0.05);
        assertTrue(WaterHere.of("desert")[0] > WaterHere.of("river")[0]);
    }
}
