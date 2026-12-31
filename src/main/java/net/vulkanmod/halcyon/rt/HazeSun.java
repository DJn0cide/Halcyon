package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.util.Arrays;

import static org.lwjgl.vulkan.VK12.*;

/**
 * From which height on the sun (or the moon) is clear of all land, for the haze: two squares around the camera side by side in one image, a near one with 16 blocks
 * a spot and a wide one out to a quarter of far land's reach (far_sun.comp, HAZE). One image is read while the other is filled, some rows a frame, so neither a
 * moving corner nor a moving sun ever shows a half-made table. All land counts, the loaded chunks' too: haze has no rays of its own.
 */
final class HazeSun {
    static final int SPOTS = 256;
    private static final int NEAR = 16, ROWS = 32, PUSH = 64;
    /** The sun has moved this much (cosine) since the table: the clock was set, make it anew at once. */
    private static final double JUMP = Math.cos(Math.toRadians(2));

    private final ImageStage stage = new ImageStage("far_sun.comp", "haze sun", 2, 1, true, PUSH, 2, "HAZE").linear(0, 1);
    private final long[][] images = {FarPass.table(2 * SPOTS, SPOTS, VK_FORMAT_R16G16_SFLOAT), FarPass.table(2 * SPOTS, SPOTS, VK_FORMAT_R16G16_SFLOAT)};
    /** Of each image: corner x, z and blocks a spot of the near square, the same of the wide one, height it counts from, direction of the sun. */
    private final double[][] lies = new double[2][];
    private int shown, row;
    private boolean fresh = true;

    static int wideSpot(float reachBlocks) {
        int spot = NEAR;
        while (spot * SPOTS / 2 < reachBlocks / 4) spot *= 2;
        return spot;
    }

    /** Where a square of these spots begins: the eye is in its middle 16 spots. */
    static double corner(double eye, int spot) { return (Math.floor(eye / (spot * 16.0)) - SPOTS / 32) * spot * 16; }

    long view() { return images[shown][2]; }

    /** For the shader, both squares of the image that is read: eye minus corner x and z, 1 / width, height it counts from. */
    void put(ByteBuffer b, double x, double z) { put(b, lies[shown], x, z); }

    private static void put(ByteBuffer b, double[] l, double x, double z) {
        for (int i = 0; i < 6; i += 3) b.putFloat((float) (x - l[i])).putFloat((float) (z - l[i + 1])).putFloat((float) (1 / (l[i + 2] * SPOTS))).putFloat((float) l[6]);
    }

    /** Before the haze is made, and before {@link #put}: shows the image that was finished, begins the next. The caller has put a barrier before this. */
    void prepare(VkCommandBuffer cb, int slot, MemoryStack outer, long params, double x, double y, double z, float reachBlocks, org.joml.Vector3f sun) {
        if (fresh) {
            try (MemoryStack stack = outer.push()) {
                var i = VkImageMemoryBarrier.calloc(2, stack);
                for (int t = 0; t < 2; t++) {
                    i.get(t).sType$Default().dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT).oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL)
                            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(images[t][0]);
                    i.get(t).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
                }
                vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, i);
            }
            fresh = false;
        }
        if (SkyPass.airless() && lies[shown] != null) return;      // no haze to throw shadows into
        int wide = wideSpot(reachBlocks), back = 1 - shown;
        double[] now = {corner(x, NEAR), corner(z, NEAR), NEAR, corner(x, wide), corner(z, wide), wide, Math.floor(y / 128) * 128, sun.x, sun.y, sun.z}, old = lies[shown];
        if (row == SPOTS) {                 // finished in the last frame
            shown = back;
            back = 1 - shown;
            row = 0;
            old = lies[shown];
        }
        boolean jumped = old == null || old[5] != wide || far(old, x, z) || old[7] * sun.x + old[8] * sun.y + old[9] * sun.z < JUMP;
        if (jumped || row > 0 && (lies[back][5] != wide || lies[back][7] * sun.x + lies[back][8] * sun.y + lies[back][9] * sun.z < JUMP)) row = 0;
        if (row == 0) lies[back] = now;
        if (!jumped) return;
        rows(cb, slot, 0, outer, params, x, z, SPOTS);
        try (MemoryStack stack = outer.push()) {
            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
        }
        shown = back;
        row = 0;
        lies[1 - shown] = now;
    }

    /** The camera was moved a long way: what is shown lies elsewhere. */
    private static boolean far(double[] l, double x, double z) { return Math.max(Math.abs(corner(x, NEAR) - l[0]), Math.abs(corner(z, NEAR) - l[1])) > NEAR * SPOTS / 4; }

    /** The next rows of the image nobody reads. */
    void besideShading(VkCommandBuffer cb, int slot, MemoryStack outer, long params, double x, double z) { if (!SkyPass.airless()) rows(cb, slot, 1, outer, params, x, z, ROWS); }

    private void rows(VkCommandBuffer cb, int slot, int run, MemoryStack outer, long params, double x, double z, int count) {
        try (MemoryStack stack = outer.push()) {
            ByteBuffer push = stack.calloc(PUSH);
            push.putLong(params).putInt(1).putInt(0);
            put(push, lies[1 - shown], x, z);
            push.putInt(row).rewind();
            stage.record(cb, slot, run, stack, new long[]{SkyPass.skyViewView(), SkyPass.transView()}, new long[]{images[1 - shown][2]}, SkyPass.ubo(slot), 64, 2 * SPOTS, count, push);
        }
        row += count;
    }

    void close() {
        stage.close();
        for (long[] t : images) {
            vkDestroyImageView(Vulkan.getVkDevice(), t[2], null);
            Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
        }
        Arrays.fill(lies, null);
    }
}
