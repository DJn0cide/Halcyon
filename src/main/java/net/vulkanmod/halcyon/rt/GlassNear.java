package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Which of the loaded sections hold plain or stained glass: without any, the first rays need not know how to go through it, and its mirrors have no pass ({@link GlassPass}). */
public final class GlassNear {
    private static final Set<Long> SECTIONS = ConcurrentHashMap.newKeySet();
    private static Object of;
    private static long looked;

    private GlassNear() {}

    /** A section was built; of the threads that build them. */
    public static void built(BlockPos at, boolean glass) {
        Long key = SectionPos.asLong(at);
        if (glass) SECTIONS.add(key); else SECTIONS.remove(key);
    }

    /** Once a frame. Sections that are thrown away say nothing: once a second those out of reach are forgotten. */
    static boolean any() {
        if (SECTIONS.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (mc.level != of) { if (of != null) SECTIONS.removeIf(k -> far(mc, k)); of = mc.level; }
        if (now - looked > 1_000_000_000L) { looked = now; SECTIONS.removeIf(k -> far(mc, k)); }
        return !SECTIONS.isEmpty();
    }

    private static boolean far(Minecraft mc, long key) {
        var eye = mc.gameRenderer.getMainCamera().getBlockPosition();
        int reach = mc.options.getEffectiveRenderDistance() + 3;
        return Math.abs(SectionPos.x(key) - (eye.getX() >> 4)) > reach || Math.abs(SectionPos.z(key) - (eye.getZ() >> 4)) > reach;
    }
}
