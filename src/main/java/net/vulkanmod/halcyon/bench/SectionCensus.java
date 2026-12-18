package net.vulkanmod.halcyon.bench;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;

import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One-off measurement (-Dhalcyon.bench.census=true): which meshed sections could a ray from the sky or the surface ever
 * reach, and how much geometry do the others hold. Takes a few seconds and a lot of heap. docs/profiler.
 *
 * <p>surface: touches air under open sky. cave: touches air connected to it. sealed: neither. Connections that leave the
 * render distance are not seen, so it floods a second time with the sides open: the truth lies between the two.
 */
final class SectionCensus {
    /** Group of every meshed section (surface, cave, sealed) from the last run's sky-only pass; read by AccelSpike. */
    static final java.util.IdentityHashMap<RenderSection, String> GROUPS = new java.util.IdentityHashMap<>();

    static Map<String, Object> run() {
        if (!Boolean.getBoolean("halcyon.bench.census") && !Boolean.getBoolean("halcyon.rt.accelSpike")) return null;
        GROUPS.clear();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        int radius = mc.options.getEffectiveRenderDistance();
        BlockPos camera = mc.gameRenderer.getMainCamera().getBlockPosition();
        int minChunkX = (camera.getX() >> 4) - radius, minChunkZ = (camera.getZ() >> 4) - radius;
        int width = (2 * radius + 1) * 16, height = level.getHeight(), minY = level.getMinBuildHeight();

        BitSet open = new BitSet(width * width * height);
        for (int cx = 0; cx < width / 16; cx++)
            for (int cz = 0; cz < width / 16; cz++) {
                LevelChunkSection[] sections = level.getChunk(minChunkX + cx, minChunkZ + cz).getSections();
                for (int s = 0; s < sections.length; s++) {
                    boolean air = sections[s].hasOnlyAir();
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++) {
                            int row = ((s * 16 + y) * width + cz * 16 + z) * width + cx * 16;
                            if (air) open.set(row, row + 16);
                            else for (int x = 0; x < 16; x++)
                                if (!sections[s].getBlockState(x, y, z)
                                        .isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) open.set(row + x);
                        }
                }
            }
        // Lowest cell of each column from which the sky is straight up.
        int[] sky = new int[width * width];
        for (int column = 0; column < sky.length; column++) {
            int y = height;
            while (y > 0 && open.get((y - 1) * width * width + column)) y--;
            sky[column] = y;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        for (boolean sides : new boolean[]{false, true}) {
            BitSet reached = flood(open, width, width, height, sides);
            Map<String, long[]> groups = new LinkedHashMap<>();
            for (String g : new String[]{"surface", "cave", "sealed"})
                for (String ring : new String[]{" 0-8", " 9+"}) groups.put(g + ring, new long[2]);
            for (RenderSection section : WorldRenderer.getInstance().getSectionGrid().sections) {
                if (!section.isCompiled() || section.isCompletelyEmpty()) continue;
                int x0 = section.xOffset() - minChunkX * 16, y0 = section.yOffset() - minY,
                        z0 = section.zOffset() - minChunkZ * 16;
                if (x0 < 0 || z0 < 0 || x0 >= width || z0 >= width) continue;
                String group = "sealed";
                search:
                for (int y = Math.max(y0 - 1, 0); y <= Math.min(y0 + 16, height - 1); y++)
                    for (int z = Math.max(z0 - 1, 0); z <= Math.min(z0 + 16, width - 1); z++)
                        for (int x = Math.max(x0 - 1, 0); x <= Math.min(x0 + 16, width - 1); x++) {
                            if (!reached.get((y * width + z) * width + x)) continue;
                            if (y >= sky[z * width + x]) {
                                group = "surface";
                                break search;
                            }
                            group = "cave";
                        }
                int chunks = Math.max(Math.abs((section.xOffset() >> 4) - (camera.getX() >> 4)),
                        Math.abs((section.zOffset() >> 4) - (camera.getZ() >> 4)));
                if (!sides) GROUPS.put(section, group);
                long[] total = groups.get(group + (chunks <= 8 ? " 0-8" : " 9+"));
                total[0]++;
                total[1] += section.getChunkArea().getDrawBuffers().vertexBytes(section);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            groups.forEach((name, t) -> result.put(name,
                    Map.of("sections", t[0], "MB", Math.round(t[1] / 104857.6) / 10.0)));
            out.put(sides ? "sidesOpen" : "skyOnly", result);
        }
        return out;
    }

    /** Cells of {@code open} connected to the top layer (and, with {@code sides}, to the four side walls). */
    static BitSet flood(BitSet open, int width, int depth, int height, boolean sides) {
        BitSet reached = new BitSet(width * depth * height);
        int layer = width * depth;
        int[] stack = new int[1 << 16];
        int size = 0;
        for (int i = open.nextSetBit(0); i >= 0; i = open.nextSetBit(i + 1)) {
            int x = i % width, z = i / width % depth;
            if (i / layer == height - 1 || sides && (x == 0 || z == 0 || x == width - 1 || z == depth - 1)) {
                reached.set(i);
                if (size == stack.length) stack = java.util.Arrays.copyOf(stack, size * 2);
                stack[size++] = i;
            }
        }
        while (size > 0) {
            int i = stack[--size];
            int x = i % width, z = i / width % depth, y = i / layer;
            int[] next = {x > 0 ? i - 1 : -1, x < width - 1 ? i + 1 : -1, z > 0 ? i - width : -1,
                    z < depth - 1 ? i + width : -1, y > 0 ? i - layer : -1, y < height - 1 ? i + layer : -1};
            for (int n : next) {
                if (n < 0 || !open.get(n) || reached.get(n)) continue;
                reached.set(n);
                if (size == stack.length) stack = java.util.Arrays.copyOf(stack, size * 2);
                stack[size++] = n;
            }
        }
        return reached;
    }
}
