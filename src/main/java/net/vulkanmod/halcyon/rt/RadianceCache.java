package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryBarrier;

import java.nio.ByteBuffer;

import static org.lwjgl.vulkan.VK10.*;

/**
 * The radiance cache's table and its bookkeeping (docs/plans/M5/radiance-cache.md; radcache.glsl, CACHE_UPDATE in shade.comp): light that arrives on
 * block faces, kept between frames for the places where bounced rays land. One buffer for all frames: their work runs in order on one queue.
 * Before the shading pass {@link #begin} starts the frame's list of cells asked for and hands over what changed in the world.
 */
final class RadianceCache {
    /** As in radcache.glsl. */
    private static final int CELLS = 1 << 18, LIST = 1 << 17, EVENTS = 16, VIEWS = 1 << 19, HEADER = 48 + EVENTS * 32;
    static final long BYTES = HEADER + CELLS * (16L + 48L + 4L) + 2L * LIST * 4 + VIEWS * 4L;
    /** Cells given new samples per frame at most; -Dhalcyon.rt.cacheBudget. */
    static final int BUDGET = Integer.getInteger("halcyon.rt.cacheBudget", 1 << 14);
    static final int GROUP = 64;

    /** -PhalcyonCacheStats: what bounce hits (one pixel in 64) got: the cache's light, own rays by rule, own rays because nothing was known; cells asked for. */
    static final boolean STATS = Boolean.getBoolean("halcyon.rt.cacheStats");
    /** -PhalcyonCacheAlarm=n (test): every n frames a lamp near the camera is said to have changed, though none did. What then shows in the picture is an error. */
    private static final int ALARM = Integer.getInteger("halcyon.rt.cacheAlarm", 0);
    private static final java.util.Random ALARMS = new java.util.Random(1);
    private static long readback, readbackAlloc, readbackPtr;
    private static final long[] sums = new long[6];

    static void resetStats() { java.util.Arrays.fill(sums, 0); }
    static String stats() {
        long hits = Math.max(1, sums[0] + sums[1] + sums[2]);
        return String.format(java.util.Locale.ROOT, "read %.1f%%, rays by rule %.1f%%, unknown %.2f%%, cells a frame %d, settled %.0f%%", 100.0 * sums[0] / hits, 100.0 * sums[1] / hits, 100.0 * sums[2] / hits, sums[3] / Math.max(1, sums[4]), 100.0 * sums[5] / Math.max(1, sums[3]));
    }

    private static long buffer, allocation;
    private static volatile boolean fresh;
    private static Object world;
    /** The lamp reach the cells were made for: it parts near lamps from far ones. */
    private static float reach;
    private static int now;
    private static final float[] events = new float[EVENTS * 4];
    private static final int[] infos = new int[EVENTS * 3];
    private static int nextEvent;
    private static final java.util.ArrayDeque<float[]> CHANGED = new java.util.ArrayDeque<>();

    private RadianceCache() {}

    static long buffer() {
        if (buffer == 0) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT, false);
            buffer = b[0];
            allocation = b[1];
            fresh = true;
        }
        return buffer;
    }
    static long bytes() { return buffer == 0 ? 0 : BYTES; }

    /** Everything it knows is out of date. */
    static void restart() { fresh = true; }

    /** A lamp came or went: a cell forgets the more, the more of its light can have been that lamp's. */
    static void lampChanged(int x, int y, int z, int level) { changed(x, y, z, 0, 0, level); }
    /** A block changed: cells within radius blocks forget all but {@code keep} samples. */
    static void changed(int x, int y, int z, float radius, int keep) { changed(x, y, z, radius, keep, 0); }

    private static void changed(int x, int y, int z, float radius, int keep, int level) {
        if (!TraceQuality.radianceCache) { fresh = true; return; }   // off: what it knows is out of date once it is on again
        if (STATS) com.mojang.logging.LogUtils.getLogger().info("[cache] change at {} {} {}, lamp {}", x, y, z, level);
        synchronized (CHANGED) { if (CHANGED.size() < 4 * EVENTS) CHANGED.add(new float[]{x + 0.5f, y + 0.5f, z + 0.5f, radius, keep, level}); }
    }

    /** The time of day jumped: this frame's update makes every cell forget all but the light of far lamps, and the shading pass must wait for it. */
    static boolean forgets() { return SkyPass.jumped(); }

    /** Records the frame's start: clears the list to fill, passes on what changed. Ends with its own barrier; the caller dispatches the update. */
    static void begin(VkCommandBuffer cb, MemoryStack stack, Object level) {
        buffer();
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT | VK_ACCESS_TRANSFER_READ_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT | VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        if (fresh || level != world || reach != TraceQuality.lightReach) {
            vkCmdFillBuffer(cb, buffer, 0, BYTES, 0);
            mem.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
            fresh = false;
            world = level;
            reach = TraceQuality.lightReach;
            java.util.Arrays.fill(events, 0f);
            java.util.Arrays.fill(infos, 0);
        }
        if (STATS) {   // figures of a few frames back
            if (readback == 0) {
                long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), 32, VK_BUFFER_USAGE_TRANSFER_DST_BIT, true);
                readback = b[0]; readbackAlloc = b[1]; readbackPtr = b[2];
            }
            for (int i = 0; i < 3; i++) sums[i] += org.lwjgl.system.MemoryUtil.memGetInt(readbackPtr + 4L * i);
            sums[3] += org.lwjgl.system.MemoryUtil.memGetInt(readbackPtr + 16) + org.lwjgl.system.MemoryUtil.memGetInt(readbackPtr + 20);
            sums[5] += org.lwjgl.system.MemoryUtil.memGetInt(readbackPtr + 20);
            sums[4]++;
            var copy = org.lwjgl.vulkan.VkBufferCopy.calloc(3, stack);
            copy.get(0).srcOffset(HEADER - 16).dstOffset(0).size(16);
            copy.get(1).srcOffset(4L * (now & 1)).dstOffset(16).size(4);
            copy.get(2).srcOffset(16 + 4L * (now & 1)).dstOffset(20).size(4);
            vkCmdCopyBuffer(cb, buffer, readback, copy);
            mem.srcAccessMask(VK_ACCESS_TRANSFER_READ_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
        }
        now++;
        if (ALARM > 0 && now % ALARM == 0) {
            var c = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
            lampChanged(c.getX() + ALARMS.nextInt(33) - 16, c.getY() + ALARMS.nextInt(33) - 16, c.getZ() + ALARMS.nextInt(33) - 16, 14);
        }
        synchronized (CHANGED) {
            float[] e;
            while ((e = CHANGED.poll()) != null) {
                for (int a = 0; a < 3; a++) events[4 * nextEvent + a] = (float) (e[a] - Math.floor(e[a] / LightTree.WRAP) * LightTree.WRAP);
                events[4 * nextEvent + 3] = e[3];
                infos[3 * nextEvent] = now;
                infos[3 * nextEvent + 1] = (int) e[4];
                infos[3 * nextEvent + 2] = (int) e[5];
                nextEvent = (nextEvent + 1) % EVENTS;
            }
        }
        ByteBuffer head = stack.calloc(HEADER);
        head.putInt(8, now).putInt(12, BUDGET).putInt(24, forgets() ? 1 : 0);
        for (int i = 0; i < EVENTS; i++) {
            if ((now - infos[3 * i] & 0x7FFFFFFF) > 0x4000) events[4 * i + 3] = infos[3 * i + 2] = 0;   // older than the 16 bit frame number can tell
            for (int a = 0; a < 4; a++) head.putFloat(32 + 16 * i + 4 * a, events[4 * i + a]);
            for (int a = 0; a < 3; a++) head.putInt(32 + 16 * (EVENTS + i) + 4 * a, infos[3 * i + a]);
        }
        vkCmdUpdateBuffer(cb, buffer, 4L * (now & 1), head.slice(0, 4));   // only the list this frame fills
        vkCmdUpdateBuffer(cb, buffer, 16 + 4L * (now & 1), head.slice(0, 4));
        vkCmdUpdateBuffer(cb, buffer, 8, head.slice(8, 8));
        vkCmdUpdateBuffer(cb, buffer, 24, head.slice(24, 4));
        vkCmdUpdateBuffer(cb, buffer, 32, head.slice(32, HEADER - 32));
        mem.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
    }

    static void close() {
        if (buffer == 0) return;
        Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer, allocation);
        if (readback != 0) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), readback, readbackAlloc);
        readback = 0;
        buffer = 0;
        world = null;
    }
}
