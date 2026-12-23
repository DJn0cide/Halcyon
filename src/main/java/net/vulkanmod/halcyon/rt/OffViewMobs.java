package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.vulkanmod.halcyon.prof.Prof;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mobs (all entities) the camera does not see, for the ray tracing scene: they cast shadows and show in mirrors, water and
 * bounced light. The game only draws what is in view, so after it has drawn those, the others are rendered into buffers of our
 * own and handed to {@link EntityCapture}, never to the screen (docs/plans/M5/offview-mobs.md).
 */
public final class OffViewMobs {
    /** FULL: every mob the game would draw if you turned round. HALF: of those, the ones within half the simulation distance. */
    public enum Range {
        OFF, HALF, FULL;

        /** The name in any case; anything else gives the default. */
        public static Range parse(String s) {
            for (Range r : values()) if (r.name().equalsIgnoreCase(s)) return r;
            return FULL;
        }
    }

    public static volatile Range range = Range.parse(System.getProperty("halcyon.rt.offViewMobs"));

    private static final IntOpenHashSet drawn = new IntOpenHashSet();
    private static final Buffers buffers = new Buffers();

    private OffViewMobs() {}

    static void beginFrame() { drawn.clear(); }

    /** The game draws this one itself. */
    public static void drawn(Entity entity) {
        if (!EntityCapture.inWorld()) return;
        drawn.add(entity.getId());
        EntityCapture.member(entity.getId());
    }

    /** Blocks from the camera up to which mobs out of view are taken, squared; infinite: only the game's own rule counts. */
    static double limitSqr(Range range, int renderChunks, int simulationChunks) {
        if (range == Range.FULL) return Double.POSITIVE_INFINITY;
        double blocks = Math.min(renderChunks, simulationChunks) * 16 / 2.0;
        return blocks * blocks;
    }

    /** After the game has issued its own entities, with its model-view matrix still set. */
    public static void capture(DeltaTracker delta, Camera camera) {
        Range r = range;
        if (r == Range.OFF || !EntityCapture.inWorld()) return;
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null) return;
        long t0 = System.nanoTime();
        var dispatcher = mc.getEntityRenderDispatcher();
        var ticks = level.tickRateManager();
        var cam = camera.getPosition();
        double limit = limitSqr(r, mc.options.getEffectiveRenderDistance(), level.getServerSimulationDistance());
        PoseStack pose = new PoseStack();
        int mobs = 0;
        dispatcher.setRenderShadow(false);
        try {
            for (Entity e : level.entitiesForRendering()) {
                if (drawn.contains(e.getId()) || e == camera.getEntity() || e instanceof LocalPlayer) continue;   // your own body has no place in first person
                if (e.distanceToSqr(cam) > limit || !e.shouldRender(cam.x, cam.y, cam.z)) continue;
                float partial = delta.getGameTimeDeltaPartialTick(!ticks.isEntityFrozen(e));
                double x = Mth.lerp(partial, e.xOld, e.getX()) - cam.x, y = Mth.lerp(partial, e.yOld, e.getY()) - cam.y, z = Mth.lerp(partial, e.zOld, e.getZ()) - cam.z;
                dispatcher.render(e, x, y, z, Mth.lerp(partial, e.yRotO, e.getYRot()), partial, pose, buffers, 0xF000F0);   // light is ours: full bright saves the look-up
                EntityCapture.member(e.getId());
                mobs++;
            }
        } finally {
            dispatcher.setRenderShadow(true);
            buffers.flush();
        }
        double ms = (System.nanoTime() - t0) * 1e-6;
        EntityCapture.get().stats().offViewMobs += mobs;
        EntityCapture.get().stats().offViewMsSum += ms;
        Prof.add("cpu.offViewMobs", ms);
    }

    /** One growing buffer per render type, so all mobs with one texture make one mesh; what rays cannot use is dropped on arrival. */
    private static final class Buffers implements MultiBufferSource {
        private final Map<RenderType, BufferBuilder> open = new LinkedHashMap<>();
        private final List<ByteBufferBuilder> pool = new ArrayList<>();

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            BufferBuilder b = open.get(type);
            if (b != null) return b;
            if (type.mode() != VertexFormat.Mode.QUADS || type.format() != DefaultVertexFormat.NEW_ENTITY && type.format() != DefaultVertexFormat.BLOCK) return new Nothing();
            if (open.size() == pool.size()) pool.add(new ByteBufferBuilder(1 << 16));
            b = new BufferBuilder(pool.get(open.size()), type.mode(), type.format());
            open.put(type, b);
            return b;
        }

        void flush() {
            EntityCapture.offView(true);
            try {
                open.forEach((type, builder) -> {
                    var mesh = builder.build();
                    if (mesh != null) type.draw(mesh);   // sets texture and shader; BufferUploaderAccelM takes the mesh there and draws nothing
                });
            } finally {
                EntityCapture.offView(false);
                open.clear();
            }
        }
    }

    /** Text, lines, glint. A new one each time: the game refuses to pair a consumer with itself. */
    private static final class Nothing implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
