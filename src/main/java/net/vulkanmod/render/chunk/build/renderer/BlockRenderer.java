package net.vulkanmod.render.chunk.build.renderer;

import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.material.ShadeMode;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.material.Materials;
import net.vulkanmod.halcyon.material.OpaqueQuads;
import net.vulkanmod.halcyon.rt.AccelFrame;
import net.vulkanmod.render.chunk.build.frapi.mesh.MutableQuadViewImpl;
import net.vulkanmod.render.chunk.build.frapi.render.AbstractBlockRenderContext;
import net.vulkanmod.render.chunk.build.light.LightPipeline;
import net.vulkanmod.render.chunk.build.light.data.QuadLightData;
import net.vulkanmod.render.chunk.build.thread.BuilderResources;
import net.vulkanmod.render.chunk.cull.QuadFacing;
import net.vulkanmod.render.model.quad.QuadUtils;
import net.vulkanmod.render.model.quad.ModelQuadView;
import net.vulkanmod.render.vertex.TerrainBufferBuilder;
import net.vulkanmod.render.vertex.TerrainBuilder;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.render.vertex.format.I32_SNorm;
import net.vulkanmod.vulkan.util.ColorUtil;
import org.joml.Vector3f;

public class BlockRenderer extends AbstractBlockRenderContext {
    private Vector3f pos;

    private BuilderResources resources;
    private TerrainBuilder terrainBuilder;

    final boolean backFaceCulling = Initializer.CONFIG.backFaceCulling;

    private TerrainRenderType renderType;
    private TerrainRenderType blockLayer;   // the block's own layer, before the remap

    public void setResources(BuilderResources resources) {
        this.resources = resources;
    }

    public BlockRenderer(LightPipeline flatLightPipeline, LightPipeline smoothLightPipeline) {
        super();
        this.setupLightPipelines(flatLightPipeline, smoothLightPipeline);

        this.random = new SingleThreadedRandomSource(42L);
    }

    public void renderBlock(BlockState blockState, BlockPos blockPos, Vector3f pos) {
        this.pos = pos;
        this.blockPos = blockPos;
        this.blockState = blockState;
        this.seed = blockState.getSeed(blockPos);

        TerrainRenderType renderType = TerrainRenderType.get(ItemBlockRenderTypes.getChunkRenderType(blockState));
        this.blockLayer = renderType;
        renderType = TerrainRenderType.getRemapped(renderType);
        this.renderType = renderType;
        this.terrainBuilder = this.resources.builderPack.builder(renderType);
        this.terrainBuilder.setBlockAttributes(blockState);

        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(blockState);

        BlockAndTintGetter renderRegion = this.renderRegion;
        Vec3 offset = blockState.getOffset(renderRegion, blockPos);
        pos.add((float) offset.x, (float) offset.y, (float) offset.z);

        this.prepareForBlock(blockState, blockPos, model.useAmbientOcclusion());

        model.emitBlockQuads(renderRegion, blockState, blockPos, this.randomSupplier, this);
    }

    /** Has any quad since the task began been glass? (GlassNear) */
    public boolean glass;

    protected void endRenderQuad(MutableQuadViewImpl quad) {
        final RenderMaterial mat = quad.material();
        final int colorIndex = mat.disableColorIndex() ? -1 : quad.colorIndex();
        final TriState aoMode = mat.ambientOcclusion();
        final boolean ao = Materials.bakedShading() && this.useAO && (aoMode == TriState.TRUE || (aoMode == TriState.DEFAULT && this.defaultAO));
        final boolean emissive = mat.emissive();
        final boolean vanillaShade = mat.shadeMode() == ShadeMode.VANILLA;

        TerrainBuilder terrainBuilder = getBufferBuilder(mat.blendMode());
        if (AccelFrame.ENABLED) {
            TerrainRenderType own = mat.blendMode() == BlendMode.DEFAULT ? this.blockLayer : TerrainRenderType.get(mat.blendMode().blockRenderLayer);
            if (own != TerrainRenderType.TRANSLUCENT && own != TerrainRenderType.TRIPWIRE
                    && (own == TerrainRenderType.SOLID && !Materials.packedIce(this.blockState)   // its faces are asked about one by one, as leaves are
                    // side faces of cutout blocks can lie under an overlay (grass): two surfaces at one distance must stay in one layer
                    || (quad.lightFace().getAxis() == net.minecraft.core.Direction.Axis.Y && OpaqueQuads.opaque(quad)))) {
                terrainBuilder = this.resources.builderPack.builder(TerrainRenderType.SOLID);
                terrainBuilder.setBlockAttributes(this.blockState);
            } else if (own == TerrainRenderType.TRANSLUCENT && quad.cullFace() == null) {
                int core = Materials.wordForCore(this.blockState);   // slime: the inner cube is solid to the rays, only the shell is clear
                if (core >= 0) {
                    terrainBuilder = this.resources.builderPack.builder(TerrainRenderType.SOLID);
                    terrainBuilder.setCoreAttributes(core);
                }
            }
        }

        LightPipeline lightPipeline = ao ? this.smoothLightPipeline : this.flatLightPipeline;

        colorizeQuad(quad, colorIndex);
        shadeQuad(quad, lightPipeline, emissive, vanillaShade);
        bufferQuad(terrainBuilder, this.pos, quad, this.quadLightData);
    }

    private TerrainBuilder getBufferBuilder(BlendMode blendMode) {
        if (blendMode == BlendMode.DEFAULT) {
            return this.terrainBuilder;
        } else {
            TerrainRenderType renderType = TerrainRenderType.get(blendMode.blockRenderLayer);
            renderType = TerrainRenderType.getRemapped(renderType);
            TerrainBuilder bufferBuilder = this.resources.builderPack.builder(renderType);
            bufferBuilder.setBlockAttributes(this.blockState);

            return bufferBuilder;
        }
    }

    public void bufferQuad(TerrainBuilder terrainBuilder, Vector3f pos, ModelQuadView quad, QuadLightData quadLightData) {
        QuadFacing quadFacing = quad.getQuadFacing();

        if (renderType == TerrainRenderType.TRANSLUCENT || !this.backFaceCulling) {
            quadFacing = QuadFacing.UNDEFINED;
        }
        final int word = terrainBuilder.materialWord();
        if (renderType == TerrainRenderType.TRANSLUCENT || !this.glass) this.glass |= Materials.isGlass(word);
        final boolean sways = (word & Materials.SWAY) != 0 && renderType != TerrainRenderType.TRANSLUCENT;
        if (sways) quadFacing = QuadFacing.FOLIAGE;

        TerrainBufferBuilder bufferBuilder = terrainBuilder.getBufferBuilder(quadFacing.ordinal());

        Vec3i normal = quad.getFacingDirection().getNormal();
        int packedNormal = I32_SNorm.packNormal(normal.getX(), normal.getY(), normal.getZ());

        float[] brightnessArr = quadLightData.br;
        int[] lights = quadLightData.lm;

        // Rotate triangles if needed to fix AO anisotropy
        int idx = QuadUtils.getIterationStartIdx(brightnessArr, lights);

        bufferBuilder.ensureCapacity();

        for (byte i = 0; i < 4; ++i) {
            if (sways) bufferBuilder.setMaterial((word & Materials.FOOT) != 0 && quad.getY(idx) <= 0.1f ? word & ~Materials.SWAY : word);
            final float x = pos.x() + quad.getX(idx);
            final float y = pos.y() + quad.getY(idx);
            final float z = pos.z() + quad.getZ(idx);

            final int quadColor = quad.getColor(idx);

            int color = ColorUtil.ARGB.toRGBA(quadColor);

            final int light = lights[idx];
            final float u = quad.getU(idx);
            final float v = quad.getV(idx);

            bufferBuilder.vertex(x, y, z, color, u, v, light, packedNormal);

            idx = (idx + 1) & 0b11;
        }

    }

}

