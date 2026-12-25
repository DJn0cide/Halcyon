package net.vulkanmod.halcyon.rt;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.opengl.GL46C.*;

/**
 * The middle and the high clouds without the game: runs cloud_veil.comp, veil.glsl and the layers of cloudmarch.glsl as they are, under a made-up sky.
 * ./gradlew veilPreview -Pscenes="high:0.4 high:0.8,sun:8 mid:0.4,rest:1"   keys: high, mid, rest (0 to 1), pitch, yaw, sun (degrees), eye (y), away (degrees from the sun), fov, seed. Two pictures a row.
 */
final class VeilPreview {
    static final int W = 960, H = 540;
    static final Path AT = Path.of("src/main/resources/assets/vulkanmod/halcyon");

    public static void main(String[] a) throws Exception {
        if (!GLFW.glfwInit()) throw new IllegalStateException("no window system");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 6);
        GLFW.glfwMakeContextCurrent(GLFW.glfwCreateWindow(64, 64, "", 0, 0));
        GL.createCapabilities();
        int fibres = pattern(VeilNoise.FIBRES, "#define FIBRES\n", 1), cells = pattern(VeilNoise.CELLS, "", 2);
        int rows = a.length / 2, out = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(out, 1, GL_RGBA8, W, H);
        glBindTextureUnit(1, fibres);
        glBindTextureUnit(2, cells);
        String veil = without(Files.readString(AT.resolve("veil.glsl")), "vec4 veilAt("), march = Files.readString(AT.resolve("cloudmarch.glsl"));
        march = without(march.substring(0, march.indexOf("// The clouds along a ray from the height")), "vec3 lightAt(");
        String body = Files.readString(Path.of("tools/clouds/veil_preview.comp"));
        int p = program(body.replace("//VEIL", veil).replace("//MARCH", march));
        glUseProgram(p);
        BufferedImage all = new BufferedImage(2 * W, rows * H, BufferedImage.TYPE_INT_RGB);
        ByteBuffer b = MemoryUtil.memAlloc(W * H * 4);
        for (int n = 1; n < a.length; n++) {
            float[] v = {0, 0, 0, 35, 0, 40, 80, 40, 75, 0};
            String keys = "high mid rest pitch yaw sun eye away fov seed";
            for (String kv : a[n].split(",")) v[java.util.List.of(keys.split(" ")).indexOf(kv.split(":")[0])] = Float.parseFloat(kv.split(":")[1]);
            glUniform1fv(glGetUniformLocation(p, "v"), v);
            glBindImageTexture(0, out, 0, false, 0, GL_WRITE_ONLY, GL_RGBA8);
            glDispatchCompute((W + 7) / 8, (H + 7) / 8, 1);
            glMemoryBarrier(GL_ALL_BARRIER_BITS);
            glGetTextureImage(out, 0, GL_RGBA, GL_UNSIGNED_BYTE, b);
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int i = 4 * (y * W + x);
                all.setRGB((n - 1) % 2 * W + x, (n - 1) / 2 * H + y, (b.get(i) & 255) << 16 | (b.get(i + 1) & 255) << 8 | b.get(i + 2) & 255);
            }
        }
        File to = new File(a[0]);
        to.getParentFile().mkdirs();
        ImageIO.write(all, "png", to);
    }

    /** One of the two patterns with all its directions and sizes. */
    private static int pattern(int size, String define, int unit) throws Exception {
        String s = Files.readString(AT.resolve("cloud_veil.comp")).replace("#version 460", "#version 460\n" + define).replace("set = 0, ", "").replace("layout(push_constant) uniform VeilPush { int turn; };", "uniform int turn;");
        int p = program(s), t = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(t, 8, GL_RG8, size, size, VeilNoise.TURNS);
        glTextureParameteri(t, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glUseProgram(p);
        glBindImageTexture(0, t, 0, true, 0, GL_WRITE_ONLY, GL_RG8);
        for (int n = 0; n < VeilNoise.TURNS; n++) {
            glUniform1i(glGetUniformLocation(p, "turn"), n);
            glDispatchCompute(size / 8, size / 8, 1);
            glFinish();
        }
        glMemoryBarrier(GL_ALL_BARRIER_BITS);
        glGenerateTextureMipmap(t);
        ByteBuffer b = MemoryUtil.memAlloc(size * size * 2 * VeilNoise.TURNS);
        glGetTextureImage(t, 0, GL_RG, GL_UNSIGNED_BYTE, b);
        for (int c = 0; c < 2; c++) {               // both must have the mean 0.5 and the spread 1/8 veil.glsl counts on
            double sum = 0, square = 0;
            for (int i = c; i < size * size * 2; i += 2) { double x = ((b.get(i) & 255) / 255.0 - 0.5) * 8; sum += x; square += x * x; }
            double mean = sum / (size * size);
            System.out.printf("%s %s mean %.3f spread %.3f%n", unit == 1 ? "fibres" : "cells", c == 0 ? "r" : "g", mean, Math.sqrt(square / (size * size) - mean * mean));
        }
        return t;
    }

    private static int program(String source) {
        int s = glCreateShader(GL_COMPUTE_SHADER), p = glCreateProgram();
        glShaderSource(s, source);
        glCompileShader(s);
        if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(glGetShaderInfoLog(s));
        glAttachShader(p, s);
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(p));
        return p;
    }

    /** The source without one function. */
    private static String without(String s, String begins) {
        int i = s.indexOf(begins), j = s.indexOf("\n}\n", i);
        if (i < 0) throw new IllegalStateException(begins + " is gone");
        return s.substring(0, i) + s.substring(j + 3);
    }
}
