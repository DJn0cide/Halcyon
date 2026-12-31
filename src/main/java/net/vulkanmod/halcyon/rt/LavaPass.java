package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.vulkanmod.Initializer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.nio.ByteBuffer;

/** The eye in lava, in any world (docs/plans/V2/nether.md): everything fades into its glow (lava_fog.comp), laid over the picture last before the upscaler. Needs no far land. */
final class LavaPass {
    /** The glow's swirls repeat after so many blocks and seconds. */
    private static final double BLOCKS = 16, SECONDS = 1600;
    private static final ShaderAhead.Stage lava = new ShaderAhead.Stage("in lava", () -> new ImageStage("lava_fog.comp", "in lava", 3, 1, false, 112, 1).repeating(2));
    private static boolean failed;

    private LavaPass() {}

    static void ahead() { lava.ahead(); }

    static boolean inside() {
        var mc = Minecraft.getInstance();
        return mc.gameRenderer != null && mc.level != null && mc.gameRenderer.getMainCamera().getFluidInCamera() == FogType.LAVA;
    }

    /** Blocks one sees, as in the game: about one, five for those lava does not harm. */
    static float sees(boolean safe) { return safe ? 5 : 1; }
    static boolean safe() {
        var e = Minecraft.getInstance().getCameraEntity();
        return e != null && (e.isSpectator() || e instanceof Player p && p.isCreative() || e instanceof LivingEntity l && l.hasEffect(MobEffects.FIRE_RESISTANCE));
    }

    /** x, y, z: the eye in the world; eye: from the camera's place. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, Matrix4f invViewProj, Vector3f eye, double x, double y, double z, float jitterX, float jitterY) {
        if (failed || !inside()) return;
        try (MemoryStack stack = outer.push()) {
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "in lava");
            long noise = CloudPass.noise(cb, slot, stack);
            CloudPass.barrier(cb, stack);
            ByteBuffer push = stack.calloc(112);
            invViewProj.get(0, push);
            push.putFloat(64, eye.x).putFloat(68, eye.y).putFloat(72, eye.z).putFloat(76, 3 / sees(safe()));
            push.putFloat(80, (float) (x - Math.floor(x / BLOCKS) * BLOCKS)).putFloat(84, (float) (y - Math.floor(y / BLOCKS) * BLOCKS)).putFloat(88, (float) (z - Math.floor(z / BLOCKS) * BLOCKS))
                    .putFloat(92, (float) (System.nanoTime() * 1e-9 % SECONDS));
            push.putFloat(96, g.width).putFloat(100, g.height).putFloat(104, jitterX).putFloat(108, jitterY);
            lava.get().record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.ALBEDO], noise}, new long[]{colourView}, 0, 0, g.width, g.height, push);
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: nothing to see in lava from now on", t);
        }
    }

    static void close() { lava.close(); }
}
