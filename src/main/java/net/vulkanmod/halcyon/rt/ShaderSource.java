package net.vulkanmod.halcyon.rt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Reads a compute shader from the Halcyon asset folder and expands its {@code #include "file"} lines (one level, same folder):
 * the runtime compiler has no include callback. Used by PrimaryPass and ShadePass; tools/shadercheck.py does the same offline.
 */
final class ShaderSource {
    private static final String DIR = "/assets/vulkanmod/halcyon/";

    private ShaderSource() {}

    static String load(String name) { return load(name, new String[0]); }

    /** As load(name), with `#define X 1` lines for each define placed after the #version line (compile-time feature switches). */
    static String load(String name, String... defines) {
        String src = read(name);
        StringBuilder out = new StringBuilder();
        for (String line : src.split("\n", -1)) {
            String s = line.strip();
            if (s.startsWith("#include \"") && s.endsWith("\"")) out.append(read(s.substring(10, s.length() - 1))).append('\n');
            else out.append(line).append('\n');
            if (s.startsWith("#version")) for (String d : defines) out.append("#define ").append(d).append(" 1\n");
        }
        return out.toString();
    }

    private static String read(String name) {
        try (InputStream in = ShaderSource.class.getResourceAsStream((name.equals("sway.glsl") ? "/assets/vulkanmod/shaders/include/" : DIR) + name)) {
            if (in == null) throw new IllegalStateException(name + " missing");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new IllegalStateException(name + " unreadable", e);
        }
    }
}
