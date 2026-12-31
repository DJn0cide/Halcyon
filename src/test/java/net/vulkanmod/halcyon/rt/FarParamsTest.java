package net.vulkanmod.halcyon.rt;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** farparams.glsl and the Java that writes it agree on where things are (fog was 16 bytes off, and nothing said so). */
class FarParamsTest {
    @Test
    void placesAgree() throws Exception {
        String s = Files.readString(Path.of("src/main/resources/assets/vulkanmod/halcyon/farparams.glsl"));
        s = s.substring(s.indexOf("buffer FarParams {") + 18);
        Map<String, Integer> at = new HashMap<>();
        int o = 0;
        for (String line : s.split("\n")) {
            line = line.replaceAll("//.*", "").trim();
            if (line.startsWith("}")) break;
            var m = Pattern.compile("(mat4|vec4|ivec4|FarWords) ([^;]+);").matcher(line);
            while (m.find()) for (String name : m.group(2).split(",")) {
                var n = Pattern.compile("(\\w+)(\\[(\\d+)])?").matcher(name.trim());
                n.matches();
                int size = switch (m.group(1)) { case "mat4" -> 64; case "FarWords" -> 8; default -> 16; };
                if (size == 16) o = (o + 15) & ~15;
                at.put(n.group(1), o);
                o += size * (n.group(3) == null ? 1 : Integer.parseInt(n.group(3)));
            }
        }
        assertEquals(640, at.get("hazeSun"));
        assertEquals(672, at.get("weather"));
        assertEquals(672 + HazeAir.PARAM_BYTES, at.get("cloudAt"));
        assertEquals(FarPass.FOG_AT, at.get("fogAt"));
        assertEquals(FarPass.FOG_AT + 32, at.get("caveFog"));
        assertEquals(FarPass.FOG_AT + FogMap.PARAM_BYTES, at.get("held"));
        assertEquals(FarPass.SMOKE_AT, at.get("smoke"));
        assertEquals(FarPass.PARAM_BYTES, o);
    }
}
