package net.vulkanmod.halcyon.rt;

import net.vulkanmod.Initializer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import static org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SFLOAT;

/**
 * The light water itself sends to the eye (docs/plans/V2/water.md, water_glow.comp): over the denoised picture, before far land lays its haze on it. For an eye in water a grid of the
 * first 64 blocks comes first, with the shafts of the sun's light and lamps in it (water_fog.comp).
 */
public final class WaterPass {
    private static final int WIDE = 160, HIGH = 90, DEEP = 48;
    /** Cells of the lattice of specks a block, and after how many it repeats (water_specks.comp). */
    private static final double CELLS = 2, LATTICE = 64;
    private static ImageStage glow;
    private static final ShaderAhead.Stage shafts = new ShaderAhead.Stage("water shafts", () -> new ImageStage("water_fog.comp", "water shafts", 8, 1, true, 8, 1).linear(0, 1, 3, 6, 7).repeating(2)),
            specks = new ShaderAhead.Stage("water specks", () -> new ImageStage("water_specks.comp", "water specks", 9, 1, true, 32, 1).linear(0, 1, 3, 6, 7).repeating(2));
    private static long[] fog;
    private static boolean failed, inWater;

    private WaterPass() {}

    static void ahead() { shafts.ahead(); specks.ahead(); }

    /** The eye is in water and has its own specks adrift around it: the game's do not show. */
    public static boolean ownSpecks() { return inWater && !failed; }

    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView, SignalTargets signals) {
        inWater = ShadePass.cameraInWater();
        if (failed || signals == null || !FarPass.ready()) { inWater = false; return; }
        try (MemoryStack stack = outer.push()) {
            if (glow == null) glow = new ImageStage("water_glow.comp", "water glow", 15, 1, true, 64, 1).linear(4, 5, 6, 7, 8, 9, 14).repeating(10);
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "water");
            CloudPass.barrier(cb, stack);
            long rays = NearAir.raysView(), plain = FarPass.airView(), sun = ShadePass.sunView(), pattern = WavePass.shineView();
            boolean sliced = inWater && WaterQuality.shafts && rays != 0;
            if (sliced) {
                if (fog == null) CloudPass.toGeneral(cb, stack, fog = FarPass.table(WIDE, HIGH, DEEP, VK_FORMAT_R16G16B16A16_SFLOAT));
                shafts.get().record(cb, slot, 0, stack, new long[]{rays, NearAir.openView(), FarPass.cloudLight(), pattern != 0 ? pattern : plain, plain, SkyPass.transView(), FarPass.weatherView(0), FarPass.weatherView(1)}, new long[]{fog[2]},
                        SkyPass.ubo(slot), 64, WIDE, HIGH, stack.malloc(8).putLong(0, FarPass.paramsAddress(slot)));
                CloudPass.barrier(cb, stack);
            }
            var from = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            int ex = net.minecraft.util.Mth.floor(from.x), ez = net.minecraft.util.Mth.floor(from.z);
            var push = stack.calloc(64).putLong(0, FarPass.paramsAddress(slot)).putInt(8, inWater ? 1 : 0).putInt(12, rays != 0 ? 1 : 0).putInt(16, sun != 0 ? 1 : 0).putInt(20, WavePass.on() ? 1 : 0).putInt(24, sliced ? 1 : 0)
                    .putInt(28, ex & GroundMap.SIZE - 1 | (ez & GroundMap.SIZE - 1) << 16).putLong(32, GroundMap.waterAddress()).putFloat(48, (float) (from.x - ex)).putFloat(52, (float) from.y).putFloat(56, (float) (from.z - ez));
            glow.record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.IDS], g.view[GBuffer.NORMAL], signals.view[SignalTargets.DIRECT], SkyPass.transView(), plain,
                            rays != 0 ? rays : plain, rays != 0 ? NearAir.openView() : plain, FarPass.weatherView(0), FarPass.weatherView(1), FarPass.cloudLight(), g.view[GBuffer.SHADE_NORMAL],
                            sun != 0 ? sun : signals.view[SignalTargets.DIRECT], WavePass.on() ? WavePass.hitsView() : signals.view[SignalTargets.DIRECT], sliced ? fog[2] : plain},
                    new long[]{colourView}, SkyPass.ubo(slot), 64, g.width, g.height, push);
            CloudPass.barrier(cb, stack);
            if (inWater) {
                double t = WavePass.seconds();         // a slow current carries them
                specks.get().record(cb, slot, 0, stack, new long[]{rays != 0 ? rays : plain, rays != 0 ? NearAir.openView() : plain, FarPass.cloudLight(), pattern != 0 ? pattern : plain, plain, SkyPass.transView(),
                                FarPass.weatherView(0), FarPass.weatherView(1), g.view[GBuffer.HIT_T]}, new long[]{colourView}, SkyPass.ubo(slot), 64, 256, 128,
                        stack.calloc(32).putLong(0, FarPass.paramsAddress(slot)).putInt(8, rays != 0 ? 1 : 0).putFloat(12, (float) (t % 1000))
                                .putFloat(16, within(from.x - 0.05 * t)).putFloat(20, within(from.y - 0.012 * t)).putFloat(24, within(from.z - 0.03 * t)));
                CloudPass.barrier(cb, stack);
            }
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: water sends no light from now on", t);
        }
    }

    private static float within(double blocks) { double v = blocks * CELLS; return (float) (v - Math.floor(v / LATTICE) * LATTICE); }

    static void close() {
        if (glow != null) glow.close();
        glow = null;
        shafts.close();
        specks.close();
        CloudPass.destroy(fog);
        fog = null;
    }
}
