package net.vulkanmod.mixin.util;

import net.minecraft.util.CubicSampler;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CubicSampler.class)
public class CubicSamplerM {
    @Shadow @Final private static double[] GAUSSIAN_SAMPLE_KERNEL;

    /**
     * @author Halcyon
     * @reason sky and fog colour ask for 216 samples each, three times a frame: the sum goes on in numbers instead of two new vectors a sample. Same order, same result.
     */
    @Overwrite
    public static Vec3 gaussianSampleVec3(Vec3 at, CubicSampler.Vec3Fetcher fetcher) {
        int i = Mth.floor(at.x()), j = Mth.floor(at.y()), k = Mth.floor(at.z());
        double dx = at.x() - i, dy = at.y() - j, dz = at.z() - k, total = 0, x = 0, y = 0, z = 0;
        double[] g = GAUSSIAN_SAMPLE_KERNEL;
        for (int a = 0; a < 6; a++) {
            double wx = Mth.lerp(dx, g[a + 1], g[a]);
            for (int b = 0; b < 6; b++) {
                double wy = Mth.lerp(dy, g[b + 1], g[b]);
                for (int c = 0; c < 6; c++) {
                    double w = wx * wy * Mth.lerp(dz, g[c + 1], g[c]);
                    total += w;
                    Vec3 v = fetcher.fetch(i - 2 + a, j - 2 + b, k - 2 + c);
                    x += v.x * w; y += v.y * w; z += v.z * w;
                }
            }
        }
        double s = 1 / total;
        return new Vec3(x * s, y * s, z * s);
    }
}
