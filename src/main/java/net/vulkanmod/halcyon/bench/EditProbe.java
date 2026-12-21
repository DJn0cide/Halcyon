package net.vulkanmod.halcyon.bench;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.vulkanmod.halcyon.prof.FrameStats;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * For scenes with "edits": toggles one block at a time next to the camera and times how long its section takes to be
 * meshed again, from the moment the client knows about the change. The world is put back afterwards. docs/profiler.
 */
final class EditProbe {
    private static FrameStats latency = new FrameStats();
    private static final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
    private static BlockPos pos;
    private static boolean wantAir;
    private static Object meshBefore;
    private static long lastEdit, seenAt;
    private static int edits, missed;

    static void reset() {
        latency = new FrameStats();
        originals.clear();
        pos = null;
        wantAir = false;
        meshBefore = null;
        lastEdit = seenAt = 0;
        edits = missed = 0;
    }

    static void frame(Minecraft mc, Scene scene, long now) {
        if (scene.edits.isEmpty()) return;
        if (pos != null) {
            if (seenAt == 0) {
                if (mc.level.getBlockState(pos).isAir() == wantAir) seenAt = now;
            } else if (section(pos) != null && section(pos).getCompiledSection() != meshBefore) {
                latency.add((now - seenAt) * 1e-6);
                pos = null;
            }
        }
        if (now - lastEdit >= scene.editSeconds * 1e9) edit(mc, scene, now);
    }

    private static void edit(Minecraft mc, Scene scene, long now) {
        if (pos != null) missed++;
        int[] offset = scene.edits.get(edits % scene.edits.size());
        BlockPos target = mc.player.blockPosition().offset(offset[0], offset[1], offset[2]);
        wantAir = !mc.level.getBlockState(target).isAir();
        RenderSection section = section(target);
        meshBefore = section == null ? null : section.getCompiledSection();
        BlockState state = (wantAir ? Blocks.AIR : Blocks.STONE).defaultBlockState();
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var level = server.overworld();
            originals.putIfAbsent(target, level.getBlockState(target));
            level.setBlock(target, state, 3);
        });
        pos = target;
        lastEdit = now;
        seenAt = 0;
        edits++;
    }

    private static RenderSection section(BlockPos p) {
        return WorldRenderer.getInstance().getSectionGrid().getSectionAtBlockPos(p);
    }

    /** Puts every edited block back, so the next run sees the same world. */
    static void restore(Minecraft mc) {
        if (originals.isEmpty()) return;
        var server = mc.getSingleplayerServer();
        server.submit(() -> originals.forEach((p, state) -> server.overworld().setBlock(p, state, 3))).join();
    }

    /** The bench JSON entry; null when the scene makes no edits. The one still waiting at the end is not counted. */
    static Map<String, Object> report() {
        if (edits == 0) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", edits - (pos != null ? 1 : 0));
        out.put("missed", missed);
        if (latency.count() > 0) {
            out.put("avgMs", Math.round(latency.average() * 100) / 100.0);
            out.put("maxMs", Math.round(latency.max() * 100) / 100.0);
        }
        return out;
    }
}
