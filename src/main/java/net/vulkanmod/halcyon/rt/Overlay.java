package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.shader.PipelineState;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * What the rays do not draw but belongs in the picture: particles, rain and snow, the outline of the block looked at, cracks in a block being broken, name tags
 * and the writing on signs, leads, lightning, the world border, flames before the eyes (docs/plans/M5/final-image.md). The game draws them in the middle of the
 * world, before there is a ray traced picture. So while the rays draw the world their meshes are kept with the state they were drawn with, and drawn over the
 * finished picture, against its own depth ({@link FinalImage}).
 */
final class Overlay {
    private static final int TEXTURES = 3, TEXT_LIGHT = 10;

    private static final class Draw {
        ShaderInstance shader;
        VertexFormat format;
        VertexFormat.Mode mode;
        int vertices, at, bytes, indexAt, indexBytes;
        final int[] textures = new int[TEXTURES];
        final Matrix4f modelView = new Matrix4f(), projection = new Matrix4f(), texture = new Matrix4f();
        State state;
        boolean particle;
    }

    /** The parts of the game's drawing state a mesh depends on. */
    private record State(float r, float g, float b, float a, float fogStart, float fogEnd, float fogR, float fogG, float fogB, float fogA, float line,
                         boolean depthTest, boolean depthMask, int depthFun, boolean cull, int colourMask, boolean blend, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, int blendOp,
                         boolean offset, float offsetSlope, float offsetConstant) {
        static State now() {
            float[] c = RenderSystem.getShaderColor(), f = RenderSystem.getShaderFogColor();
            var b = PipelineState.blendInfo;
            return new State(c[0], c[1], c[2], c[3], RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), f[0], f[1], f[2], f[3], RenderSystem.getShaderLineWidth(),
                    VRenderSystem.depthTest, VRenderSystem.depthMask, VRenderSystem.depthFun, VRenderSystem.cull, VRenderSystem.colorMask, b.enabled, b.srcRgbFactor, b.dstRgbFactor,
                    b.srcAlphaFactor, b.dstAlphaFactor, b.blendOp, VRenderSystem.depthBiasEnabled, VRenderSystem.depthBiasSlope, VRenderSystem.depthBiasConstant);
        }

        void set() {
            RenderSystem.setShaderColor(r, g, b, a);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogR, fogG, fogB, fogA);
            RenderSystem.lineWidth(line);
            VRenderSystem.depthTest = depthTest;
            VRenderSystem.depthMask = depthMask;
            VRenderSystem.depthFun = depthFun;
            VRenderSystem.cull = cull;
            VRenderSystem.colorMask = colourMask;
            var i = PipelineState.blendInfo;
            i.enabled = blend;
            i.srcRgbFactor = srcRgb;
            i.dstRgbFactor = dstRgb;
            i.srcAlphaFactor = srcAlpha;
            i.dstAlphaFactor = dstAlpha;
            i.blendOp = blendOp;
            VRenderSystem.polygonOffset(offsetSlope, offsetConstant);
            if (offset) VRenderSystem.enablePolygonOffset();
            else VRenderSystem.disablePolygonOffset();
        }
    }

    private static final List<Draw> draws = new ArrayList<>();
    private static int used;
    private static long arena;
    private static int arenaBytes, filled;

    private Overlay() {}

    /** What becomes of a mesh the game wants to draw into the world. */
    enum Fate { RAYS, KEEP, DROP, DRAW }

    /**
     * By the shader's name. RAYS: {@link EntityCapture} has it, the raster need not draw it. DROP: the rays draw their own (sky, clouds, shadows, the water before the eyes),
     * or it only makes sense on the raster's exact depth (the glint of enchanted things). DRAW: not into the picture (the glow outlines have their own target).
     */
    static Fate fate(String shader, VertexFormat format, VertexFormat.Mode mode, boolean hand, boolean sky) {
        if (shader.contains("outline")) return Fate.DRAW;
        if (sky || shader.contains("shadow") || shader.contains("glint") || shader.contains("water_mask") || shader.contains("clouds")) return Fate.DROP;
        if (hand && format == DefaultVertexFormat.POSITION_TEX) return Fate.DROP;   // the blue before the eyes under water
        if (shader.contains("energy_swirl")) return Fate.KEEP;   // light around a charged creeper: added to what is behind it
        if ((format == DefaultVertexFormat.NEW_ENTITY || format == DefaultVertexFormat.BLOCK && !shader.contains("crumbling")) && mode == VertexFormat.Mode.QUADS) return Fate.RAYS;
        return Fate.KEEP;
    }

    static void clear() {
        used = 0;
        filled = 0;
    }

    /** Is there anything to draw: particles, or all the rest? */
    static boolean any(boolean particles) {
        for (int i = 0; i < used; i++) if (draws.get(i).particle == particles) return true;
        return false;
    }

    static boolean particles(VertexFormat format, VertexFormat.Mode mode) { return format == DefaultVertexFormat.PARTICLE && mode == VertexFormat.Mode.QUADS; }

    static void keep(MeshData mesh, ShaderInstance shader) {
        var d = mesh.drawState();
        if (used == draws.size()) draws.add(new Draw());
        Draw k = draws.get(used++);
        k.shader = shader;
        k.format = d.format();
        k.mode = d.mode();
        k.particle = particles(d.format(), d.mode());
        k.vertices = d.vertexCount();
        k.bytes = d.vertexCount() * d.format().getVertexSize();
        k.at = copy(mesh.vertexBuffer(), k.bytes);
        if (shader.getName().startsWith("rendertype_text")) readable(k);
        else if (SkyPass.overlaySky < 1f) dimmed(k, SkyPass.overlaySky);
        var index = mesh.indexBuffer();
        k.indexBytes = index == null ? 0 : index.remaining();
        if (index != null) k.indexAt = copy(index, k.indexBytes);
        for (int i = 0; i < TEXTURES; i++) k.textures[i] = RenderSystem.getShaderTexture(i);
        k.modelView.set(RenderSystem.getModelViewMatrix());
        k.projection.set(RenderSystem.getProjectionMatrix());
        k.texture.set(RenderSystem.getTextureMatrix());
        k.state = State.now();
    }

    /** Name tags and signs in the dark: the game's light would leave them black on a picture whose exposure has adapted to that darkness. */
    private static void readable(Draw k) {
        int light = k.format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV2);
        if (light < 0) return;
        for (int v = 0, size = k.format.getVertexSize(); v < k.vertices; v++) {
            long at = arena + k.at + (long) v * size + light;
            if (MemoryUtil.memGetShort(at) < TEXT_LIGHT << 4) MemoryUtil.memPutShort(at, (short) (TEXT_LIGHT << 4));
        }
    }

    /** The game's night is as bright without a moon: particles and rain glowed in the dark. */
    private static void dimmed(Draw k, float sky) {
        int light = k.format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV2);
        if (light < 0) return;
        for (int v = 0, size = k.format.getVertexSize(); v < k.vertices; v++) {
            long at = arena + k.at + (long) v * size + light + 2;
            MemoryUtil.memPutShort(at, (short) (MemoryUtil.memGetShort(at) * sky));
        }
    }

    private static int copy(java.nio.ByteBuffer from, int bytes) {
        int at = filled;
        if (at + bytes > arenaBytes) {
            arenaBytes = Math.max(at + bytes, Math.max(1 << 20, arenaBytes * 2));
            arena = MemoryUtil.nmemReallocChecked(arena, arenaBytes);
        }
        MemoryUtil.memCopy(MemoryUtil.memAddress(from), arena + at, bytes);
        filled = at + (bytes + 15 & ~15);
        return at;
    }

    /** Draws the particles, or all the rest, into the bound target, in the order the game drew it, and puts the state back. */
    static void draw(boolean particles) {
        if (!any(particles)) return;
        State before = State.now();
        ShaderInstance shader = RenderSystem.getShader();
        int[] textures = new int[TEXTURES];
        for (int i = 0; i < TEXTURES; i++) textures[i] = RenderSystem.getShaderTexture(i);
        Matrix4f texture = new Matrix4f(RenderSystem.getTextureMatrix()), projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        for (int n = 0; n < used; n++) {
            Draw k = draws.get(n);
            if (k.particle != particles || k.shader == null || k.shader.getVertexFormat() != k.format) continue;
            k.state.set();
            RenderSystem.setShader(() -> k.shader);
            for (int i = 0; i < TEXTURES; i++) RenderSystem.setShaderTexture(i, k.textures[i]);
            RenderSystem.setTextureMatrix(k.texture);
            RenderSystem.setProjectionMatrix(k.projection, sorting);
            stack.set(k.modelView);
            RenderSystem.applyModelViewMatrix();
            VRenderSystem.setPrimitiveTopologyGL(k.mode.asGLMode);
            k.shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            k.shader.apply();
            Renderer.getDrawer().draw(MemoryUtil.memByteBuffer(arena + k.at, k.bytes), k.indexBytes == 0 ? null : MemoryUtil.memByteBuffer(arena + k.indexAt, k.indexBytes), k.mode, k.format, k.vertices);
        }
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, sorting);
        RenderSystem.setTextureMatrix(texture);
        for (int i = 0; i < TEXTURES; i++) RenderSystem.setShaderTexture(i, textures[i]);
        if (shader != null) RenderSystem.setShader(() -> shader);
        before.set();
    }
}
