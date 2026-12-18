package net.vulkanmod.halcyon.rt;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.vulkanmod.halcyon.material.Material;
import net.vulkanmod.halcyon.material.Materials;
import net.vulkanmod.render.chunk.build.thread.ThreadBuilderPack;
import net.vulkanmod.render.vertex.TerrainBufferBuilder;
import net.vulkanmod.render.vertex.TerrainRenderType;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Debug test for 2.3 (-Dhalcyon.rt.waterCheck=true): is water a closed volume? For every column of a freshly meshed
 * section a ray goes straight down through the section's own quads. Water quads (by the material row in the vertex)
 * switch "inside water" on and off; any other quad ends the ray. The length inside water is compared with what the
 * blocks say. A missing face, or a face counted twice, shows up as a different length (done when within 0.01).
 * Columns whose cells are all air, water sources or full cubes are "plain"; stairs, slabs, waterlogged blocks and
 * flowing water are counted apart. Results are read by the bench report. docs/files/world-on-gpu.md.
 */
public final class WaterVolumeCheck {
    public static final boolean ENABLED = Boolean.getBoolean("halcyon.rt.waterCheck");
    public static final double TOLERANCE = 0.01;

    private record Row(double measured, double expected, boolean plain, String note) {}

    private static final ConcurrentHashMap<Long, Row> ROWS = new ConcurrentHashMap<>();

    /** Sections checked, and how many had water quads, by section height: shows where the check ran. */
    private static final ConcurrentHashMap<Integer, int[]> BY_HEIGHT = new ConcurrentHashMap<>();

    private WaterVolumeCheck() {}

    /** Called by the chunk builder once a section's quads are written, before upload. */
    public static void check(ThreadBuilderPack builders, BlockAndTintGetter region, int ox, int oy, int oz) {
        List<float[]> water = new ArrayList<>(), solid = new ArrayList<>();
        for (TerrainRenderType type : TerrainRenderType.VALUES) {
            var terrain = builders.builder(type);
            for (int f = 0; f < net.vulkanmod.render.chunk.cull.QuadFacing.COUNT; f++) {
                collect(terrain.getBufferBuilder(f), water, solid);
            }
        }
        BY_HEIGHT.computeIfAbsent(oy, k -> new int[2])[0]++;
        if (water.isEmpty()) return;
        BY_HEIGHT.get(oy)[1]++;

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                double cx = x + 0.5137, cz = z + 0.5291;
                double expected = 0;
                boolean plain = true, anyWater = false, stopped = false;
                String note = "";
                for (int y = 15; y >= 0 && !stopped; y--) {
                    BlockState s = region.getBlockState(p.set(ox + x, oy + y, oz + z));
                    var fluid = s.getFluidState();
                    boolean isWater = !fluid.isEmpty() && fluid.getType().isSame(net.minecraft.world.level.material.Fluids.WATER);
                    double waterTop = 0;
                    if (isWater) {
                        anyWater = true;
                        if (s.getBlock() != Blocks.WATER || !fluid.isSource()) {
                            if (plain) note = s.getBlock() == Blocks.WATER ? "flowing water" : "waterlogged " + name(s);
                            plain = false;
                        }
                        boolean above = region.getBlockState(p.set(ox + x, oy + y + 1, oz + z)).getFluidState()
                                .getType().isSame(net.minecraft.world.level.material.Fluids.WATER);
                        waterTop = above ? 1.0 : fluid.getOwnHeight();
                        p.set(ox + x, oy + y, oz + z);
                    }
                    if (s.isAir() || s.getBlock() == Blocks.WATER) {
                        expected += waterTop;
                        continue;
                    }
                    // Another block (stairs, slab, waterlogged block, a full cube...): the ray stops at its top.
                    boolean full = s.isSolidRender(region, p) && !isWater;
                    if (plain && !full) note = name(s);
                    plain &= full;
                    var hit = s.getCollisionShape(region, p).clip(new net.minecraft.world.phys.Vec3(ox + cx, oy + y + 1.01, oz + cz),
                            new net.minecraft.world.phys.Vec3(ox + cx, oy + y - 0.01, oz + cz), p);
                    double top = hit == null ? 0 : hit.getLocation().y - (oy + y);
                    expected += Math.max(0, waterTop - top);
                    stopped = hit != null;
                }
                if (!anyWater) continue;

                boolean inside = region.getBlockState(p.set(ox + x, oy + 16, oz + z)).getFluidState().getType()
                        .isSame(net.minecraft.world.level.material.Fluids.WATER)
                        && region.getBlockState(p.set(ox + x, oy + 15, oz + z)).getFluidState().getType()
                        .isSame(net.minecraft.world.level.material.Fluids.WATER);
                ROWS.put(BlockPos.asLong(ox + x, oy, oz + z),
                        new Row(measure(water, solid, cx, cz, inside), expected, plain, note));
            }
        }
    }

    private static String name(BlockState s) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    private static void collect(TerrainBufferBuilder b, List<float[]> water, List<float[]> solid) {
        int vertices = b.getVertices();
        long ptr = b.getPtr();
        for (int q = 0; q + 3 < vertices; q += 4) {
            float[] quad = new float[12];
            long base = ptr + (long) q * 20;
            for (int v = 0; v < 4; v++) {
                long a = base + v * 20L;
                quad[v * 3] = MemoryUtil.memGetShort(a) / 2048f + 4f;
                quad[v * 3 + 1] = MemoryUtil.memGetShort(a + 2) / 2048f + 4f;
                quad[v * 3 + 2] = MemoryUtil.memGetShort(a + 4) / 2048f + 4f;
            }
            int row = MemoryUtil.memGetShort(base + 16) & 0xFFFF;
            (Materials.material(row).medium() == Material.Medium.WATER ? water : solid).add(quad);
        }
    }

    /** Length of the ray's path inside water, from the section top (16) down to its bottom (0). */
    private static double measure(List<float[]> water, List<float[]> solid, double cx, double cz, boolean inside) {
        List<double[]> hits = new ArrayList<>(); // {height, 1 = water}
        for (float[] q : water) hit(q, cx, cz, 1, hits);
        for (float[] q : solid) hit(q, cx, cz, 0, hits);
        hits.sort((a, b) -> Double.compare(b[0], a[0]));
        double length = 0, enter = 16;
        for (double[] h : hits) {
            if (h[1] == 1) {
                if (!inside) { inside = true; enter = h[0]; }
                else { length += enter - h[0]; inside = false; }
            } else {
                if (inside) length += enter - h[0];
                return length;
            }
        }
        return inside ? length + enter : length;
    }

    /** Both triangles of a quad (0,1,2 and 2,3,0), seen from above: the height at the point if it lies inside. */
    private static void hit(float[] q, double x, double z, int water, List<double[]> out) {
        for (int t = 0; t < 2; t++) {
            int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
            if (t == 1) { a = 2; b = 3; c = 0; }
            double x0 = q[a * 3], y0 = q[a * 3 + 1], z0 = q[a * 3 + 2];
            double x1 = q[b * 3], y1 = q[b * 3 + 1], z1 = q[b * 3 + 2];
            double x2 = q[c * 3], y2 = q[c * 3 + 1], z2 = q[c * 3 + 2];
            double det = (z1 - z2) * (x0 - x2) + (x2 - x1) * (z0 - z2);
            if (Math.abs(det) < 1e-9) continue;
            double l0 = ((z1 - z2) * (x - x2) + (x2 - x1) * (z - z2)) / det;
            double l1 = ((z2 - z0) * (x - x2) + (x0 - x2) * (z - z2)) / det;
            double l2 = 1 - l0 - l1;
            if (l0 < 0 || l1 < 0 || l2 < 0) continue;
            out.add(new double[]{l0 * y0 + l1 * y1 + l2 * y2, water});
            return; // a point on both triangles' shared edge counts once
        }
    }

    /** For the bench JSON; null when the check is off. */
    public static Map<String, Object> report(double[] near) {
        if (!ENABLED) return null;
        int plain = 0, plainBad = 0, other = 0, otherBad = 0;
        double worst = 0;
        Map<String, Integer> depths = new java.util.TreeMap<>(), badByNote = new java.util.TreeMap<>();
        List<String> samples = new ArrayList<>();
        for (var e : ROWS.entrySet()) {
            Row r = e.getValue();
            boolean bad = Math.abs(r.measured - r.expected) > TOLERANCE;
            if (r.plain) {
                plain++;
                if (bad) plainBad++;
                worst = Math.max(worst, Math.abs(r.measured - r.expected));
                depths.merge(String.format("%.2f", r.expected), 1, Integer::sum);
            } else {
                other++;
                if (bad) {
                    otherBad++;
                    badByNote.merge(r.note, 1, Integer::sum);
                }
            }
            if (bad && samples.size() < 25) {
                BlockPos at = BlockPos.of(e.getKey());
                samples.add(String.format("%s%s measured %.3f expected %.3f", r.plain ? "plain " : "other ",
                        at.toShortString(), r.measured, r.expected));
            }
        }
        // Columns within 16 blocks of the scene (a built test rig): one line each, the case being tested.
        List<String> rig = new ArrayList<>();
        if (near != null) {
            ROWS.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(e -> {
                BlockPos at = BlockPos.of(e.getKey());
                if (Math.abs(at.getX() - near[0]) <= 16 && Math.abs(at.getZ() - near[2]) <= 16 && rig.size() < 400) {
                    Row r = e.getValue();
                    rig.add(String.format("%s %s measured %.3f expected %.3f", r.plain ? "plain" : "other",
                            at.toShortString(), r.measured, r.expected));
                }
            });
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("nearScene", rig);
        Map<Integer, String> heights = new java.util.TreeMap<>();
        BY_HEIGHT.forEach((y, c) -> heights.put(y, c[0] + " checked, " + c[1] + " with water"));
        out.put("byHeight", heights);
        out.put("plainColumns", plain);
        out.put("plainMismatches", plainBad);
        out.put("plainWorstError", Math.round(worst * 10000) / 10000.0);
        out.put("otherColumns", other);
        out.put("otherMismatches", otherBad);
        out.put("otherMismatchesByBlock", badByNote);
        out.put("plainByExpectedLength", depths);
        out.put("samples", samples);
        return out;
    }
}
