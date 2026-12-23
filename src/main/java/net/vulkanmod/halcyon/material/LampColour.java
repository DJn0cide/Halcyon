package net.vulkanmod.halcyon.material;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The light a glowing block casts, packed 0xRRGGBB (linear): with a resource pack the colour of the glowing texels of its textures, as strong as they
 * glow; how bright a lamp is on top of that is the block's own light level. How large the glowing part is does not count, or a torch would light nothing.
 * Without an emission map the list of names in {@link Materials#emissionColour}. Render thread (LightList, once per block state).
 */
public final class LampColour {
    private LampColour() {}

    public static int of(BlockState state) {
        if (PbrAtlas.active()) {
            float[] sum = new float[5];
            try {
                collect(state, sum);
            } catch (RuntimeException e) {   // a mod's model that cannot be asked without a world
                sum[3] = 0f;
            }
            if (sum[3] > 0f) return pack(sum);
        }
        return Materials.emissionColour(state);
    }

    private static void collect(BlockState state, float[] sum) {
        var mc = Minecraft.getInstance();
        if (state.getBlock() instanceof LiquidBlock) {
            var handler = FluidRenderHandlerRegistry.INSTANCE.get(state.getFluidState().getType());
            if (handler != null) add(sum, handler.getFluidSprites(null, null, state.getFluidState())[0], -1);
            return;
        }
        var model = mc.getBlockRenderer().getBlockModel(state);
        var random = RandomSource.create(42L);
        for (int d = -1; d < 6; d++)
            for (var quad : model.getQuads(state, d < 0 ? null : Direction.from3DDataValue(d), random))
                add(sum, quad.getSprite(), quad.isTinted() ? mc.getBlockColors().getColor(state, null, null, quad.getTintIndex()) : -1);
        if (sum[3] == 0f) add(sum, model.getParticleIcon(), -1);   // models that only draw themselves in a world
    }

    private static void add(float[] sum, TextureAtlasSprite sprite, int tint) {
        PbrAtlas.Glow g = sprite == null ? null : PbrAtlas.glow(sprite.contents().name());
        if (g == null) return;
        sum[0] += g.r() * PbrAtlas.linear(tint >> 16 & 255);
        sum[1] += g.g() * PbrAtlas.linear(tint >> 8 & 255);
        sum[2] += g.b() * PbrAtlas.linear(tint & 255);
        sum[3] += g.sum();
        sum[4] += g.squares();
    }

    /** red, green, blue, emission, its square: the colour at full brightness times how strongly the glowing texels glow (the mean over their light, so a few faint ones around a flame do not dim it). */
    static int pack(float[] sum) {
        float most = Math.max(sum[0], Math.max(sum[1], sum[2])), k = most <= 0f ? 0f : Math.min(1f, sum[4] / sum[3]) / most;
        return Math.round(255f * sum[0] * k) << 16 | Math.round(255f * sum[1] * k) << 8 | Math.round(255f * sum[2] * k);
    }
}
