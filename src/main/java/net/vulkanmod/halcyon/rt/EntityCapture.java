package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.vulkanmod.halcyon.material.EntityMaps;
import net.minecraft.client.Minecraft;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.memory.buffer.IndexBuffer;
import net.vulkanmod.vulkan.memory.buffer.index.AutoIndexBuffer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.util.List;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * Entities, block entities and the held item as ray tracing geometry (docs/plans/M2, 2.5).
 *
 * <p><b>Capture.</b> Everything these draw goes through BufferUploader.drawWithShader as batched meshes (one per render
 * type, not per entity). While the world renders (phase WORLD, set around LevelRenderer.renderLevel) or the hand renders
 * (phase HAND, around GameRenderer.renderItemInHand), draws with the NEW_ENTITY or BLOCK vertex format in QUADS mode are
 * copied: positions, moved by (camera rotation x the draw's model-view matrix) into camera-relative world space, colour, UV, the number of the
 * draw's texture in this frame's list ({@link #textures}) and the same vertex's number in last frame's capture ({@link #follow}).
 * Particles, sky, clouds, text, shadows and lines use other formats or modes and are not captured (counted).
 *
 * <p><b>Build.</b> At the end of the frame (after the main pass, outside any render pass, so same-frame exact) the
 * captured vertices are copied into the slot's buffer and one structure per kind (entity, hand) is rebuilt with the
 * fast-build flag. No compaction and no refit: the data is small, and the measured cost decides whether refit is needed.
 * Each frame slot keeps its own buffers, so the previous frame's positions stay readable in the other slot (M4 motion
 * vectors).
 *
 * <p><b>Out of view.</b> Entities the game does not draw come from {@link OffViewMobs}, through the same hook, undrawn.
 *
 * <p><b>Known limits.</b> Block entities out of view (chests, signs) are not in the scene. Outline-pass draws of glowing entities are captured twice. Block entities and entities share the entity
 * mask.
 */
public final class EntityCapture implements AccelSource {
    public static final int ENTITY = 0, HAND = 1, PARTICLE = 2, KINDS = 3;
    /** The kinds whose vertices are kept for the next frame's motion vectors. */
    private static final int FOLLOWED = 2;
    public static final int[] CUSTOM = {0xE00000, 0xE00001, 0xE00002};
    static final int[] MASK = {SceneAccel.MASK_ENTITY, SceneAccel.MASK_HAND, SceneAccel.MASK_PARTICLE};
    /** Bytes per vertex: position (3 floats), colour RGBA8, UV (2 x 16 bits), texture (8 bits) | 256 when hurt | how much it glows (4 bits from bit 9) | the pack's material map << 16 | its normal map << 24, last frame's vertex (-1 none). */
    static final int VERTEX = AccelInstance.STRIDE_ENTITY;
    /** Textures the rays can read in one frame; 0 stands for "no texture": plain grey. */
    static final int TEXTURES = 256;
    static final int START_VERTS = 16384;
    private static final float HAND_SCALE = 0.2f;
    /** Refit (update) a structure whose vertex count is unchanged; a full rebuild at least every FULL_EVERY frames. */
    static final boolean REFIT = !Boolean.getBoolean("halcyon.rt.noRefit");
    static final int FULL_EVERY = 16;
    static final int FLAGS = VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR
            | VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR;
    static final int MAX_VERTS = 1 << 18;
    public static final int PHASE_NONE = 0, PHASE_WORLD = 1, PHASE_HAND = 2;

    /** Counters for the bench report. */
    public static final class Stats {
        public long frames, framesWithEntities, framesWithHand, draws, vertices, skippedFormat, skippedMode, skippedShadowOutline, overCap,
                prevCountMatches, buildsEntity, buildsHand, regrowths, refits;
        public double gpuEntityMsSum, cpuCaptureMsSum, cpuBuildMsSum, cpuBuildMsMax, gpuMsSum, gpuMsMax;
        public long gpuSamples, maxVertices, offViewMobs;
        public double offViewMsSum;
        /** What was skipped, by phase / shader / format size / mode (first 12 distinct, with counts). */
        public final java.util.Map<String, Long> skipped = new java.util.TreeMap<>();
        public double[] handCentroid = new double[3];
        public long handCentroidSamples;
    }

    /** One kind's buffers for one frame slot. */
    private static final class Buf {
        long vertexBuf, vertexAlloc, vertexPtr, asBuf, asAlloc, as, asAddress, scratchBuf, scratchAlloc, scratchAddr;
        long asBytes, scratchBytes;
        long addrOfBuf, vertexAddr;   // device address of vertexBuf (cached per buffer)
        int capacity;      // vertices
        int count;         // vertices written this frame
        int lastCount;     // vertices of this slot's previous use
        int sinceFull;     // refits since the last full build
        long lastMembers;  // who was in it
        boolean built;     // the structure holds a valid build (so it can be refitted)
    }

    private static final EntityCapture INSTANCE = new EntityCapture();
    private final Stats stats = new Stats();
    private final ByteBuffer[] arena = new ByteBuffer[KINDS], prevArena = new ByteBuffer[KINDS];
    private final int[] arenaVerts = new int[KINDS];
    /** One captured mesh: what it was drawn with and where its vertices are in the arena. */
    private record Draw(int kind, Object texture, VertexFormat format, int start, int count) {}
    private List<Draw> draws = new java.util.ArrayList<>(), prevDraws = new java.util.ArrayList<>();
    private final boolean[] prevUsed = new boolean[4096];
    private double prevCamX, prevCamY, prevCamZ;
    private final List<net.vulkanmod.vulkan.texture.VulkanImage> textures = new java.util.ArrayList<>();
    private final java.util.BitSet mapTexture = new java.util.BitSet(TEXTURES);
    private final Buf[][] slots = new Buf[8][KINDS];
    private int phase = PHASE_NONE, curSlot;
    private boolean offView;
    /** 32-bit indices for crowds past 65,536 vertices, full size at once. Growing the game's shared index buffer here would free it under draws already recorded. */
    private AutoIndexBuffer bigIndex;
    /** Hash of the entities in this frame, in order: refitting a structure to other mobs of the same size would tangle it. */
    private long members;
    private boolean cameraSet, presentNow;
    private double camX, camY, camZ;
    private final Matrix4f scratchMat = new Matrix4f();
    private final Vector3f tmp = new Vector3f();

    private EntityCapture() {
        for (int k = 0; k < KINDS; k++) {
            arena[k] = MemoryUtil.memAlloc(START_VERTS * VERTEX);
            prevArena[k] = MemoryUtil.memAlloc(START_VERTS * VERTEX);
        }
    }

    public static EntityCapture get() { return INSTANCE; }

    public Stats stats() { return stats; }

    public static void setPhase(int phase) {
        if (AccelFrame.ENABLED) INSTANCE.phase = phase;
    }

    static int phase() { return INSTANCE.phase; }

    static boolean inWorld() { return INSTANCE.phase == PHASE_WORLD; }

    static void member(int id) { INSTANCE.members = INSTANCE.members * 31 + id; }

    /** While on, meshes are taken for the rays only: {@link #captureOnly} takes them before the draw. */
    static void offView(boolean on) { INSTANCE.offView = on; }

    /** True when the mesh was one for the rays only (taken and freed): the draw must not happen. */
    public static boolean captureOnly(MeshData mesh) {
        if (!INSTANCE.offView) return false;
        try (mesh) {
            capture(mesh);
        }
        return true;
    }

    /** Start of a frame: forget last frame's capture. */
    void beginFrame() {
        for (int k = 0; k < KINDS; k++) {
            ByteBuffer last = arena[k];
            arena[k] = prevArena[k];
            prevArena[k] = last;
            arenaVerts[k] = 0;
        }
        for (int k = 0; k < KINDS; k++) places[k].clear();
        var d = prevDraws;
        prevDraws = draws;
        draws = d;
        draws.clear();
        java.util.Arrays.fill(prevUsed, false);
        textures.clear();
        members = 0;
        OffViewMobs.beginFrame();
        Hulls.clear();
        prevCamX = camX; prevCamY = camY; prevCamZ = camZ;
        cameraSet = false;
        phase = PHASE_NONE;
    }

    /** Called by the draw hook with the mesh about to be drawn (render thread). */
    public static void capture(MeshData mesh) {
        if (!AccelFrame.ENABLED) return;
        EntityCapture c = INSTANCE;
        if (c.phase == PHASE_NONE) return;
        c.captureImpl(mesh, false);
    }

    /** Particles, which the raster draws itself up to the first water: what the rays see of them through its surface and in its mirror. */
    static void particles(MeshData mesh) {
        if (AccelFrame.ENABLED && INSTANCE.phase == PHASE_WORLD) INSTANCE.captureImpl(mesh, true);
    }

    private void captureImpl(MeshData mesh, boolean particle) {
        MeshData.DrawState state = mesh.drawState();
        VertexFormat format = state.format();
        if (particle ? format != DefaultVertexFormat.PARTICLE : format != DefaultVertexFormat.NEW_ENTITY && format != DefaultVertexFormat.BLOCK) {
            stats.skippedFormat++;
            note("format");
            return;
        }
        var shader = RenderSystem.getShader();
        String shaderName = shader == null ? "" : shader.getName();
        if (shaderName.contains("shadow") || shaderName.contains("outline")) {   // flat ground shadows, outline pass copies
            stats.skippedShadowOutline++;
            note("shadow/outline");
            return;
        }
        if (state.mode() != VertexFormat.Mode.QUADS) {
            stats.skippedMode++;
            note("mode");
            return;
        }
        int n = state.vertexCount();
        if (n <= 0) return;
        int kind = particle ? PARTICLE : phase == PHASE_HAND ? HAND : ENTITY;
        if (arenaVerts[kind] + n > MAX_VERTS) {
            stats.overCap++;
            return;
        }
        long t0 = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!cameraSet) {
            var p = camera.getPosition();
            camX = p.x;
            camY = p.y;
            camZ = p.z;
            cameraSet = true;
        }
        ByteBuffer dst = arena[kind];
        int need = (arenaVerts[kind] + n) * VERTEX;
        if (dst.capacity() < need) {
            ByteBuffer bigger = MemoryUtil.memAlloc(Math.max(need, dst.capacity() * 2));
            MemoryUtil.memCopy(MemoryUtil.memAddress(dst), MemoryUtil.memAddress(bigger), arenaVerts[kind] * (long) VERTEX);
            MemoryUtil.memFree(dst);
            arena[kind] = dst = bigger;
        }
        // camera-relative world = camera rotation (camera to world) x model-view (world/entity to view) x position
        if (kind == HAND) {
            // The game draws the hand with a field of view of its own, over everything. To show at the same place through the world's camera it is put where that place is,
            // and shrunk towards the eye: the picture stays the same, and it fits into the free space around the eye instead of reaching into walls.
            scratchMat.set(FrameCamera.proj).mul(FrameCamera.view).invert().mul(RenderSystem.getProjectionMatrix()).scale(HAND_SCALE).mul(RenderSystem.getModelViewMatrix());
        } else scratchMat.rotation(camera.rotation()).mul(RenderSystem.getModelViewMatrix());
        ByteBuffer src = mesh.vertexBuffer();
        int base = src.position();
        int stride = format.getVertexSize();
        long out = MemoryUtil.memAddress(dst) + arenaVerts[kind] * (long) VERTEX;
        int colour = format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.COLOR), uv = format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV0);
        int overlay = format.contains(com.mojang.blaze3d.vertex.VertexFormatElement.UV1) ? format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV1) : -1;
        var glTexture = net.vulkanmod.gl.VkGlTexture.getTexture(RenderSystem.getShaderTexture(0));
        var image = glTexture == null ? null : glTexture.getVulkanImage();
        int texture = textureNumber(image, false);
        if (!particle) {
            EntityMaps.Maps maps = EntityMaps.of(image, RenderSystem.getShaderTexture(0));
            texture |= textureNumber(maps.material(), true) << 16 | textureNumber(maps.normal(), true) << 24;
        }
        int light = format.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV2);
        boolean bright = shaderName.contains("eyes") || shaderName.contains("emissive") || shaderName.contains("beacon_beam");   // drawn without any shading: the eyes of spiders and endermen, a warden's heart
        double cx = 0, cy = 0, cz = 0;
        for (int i = 0; i < n; i++) {
            int o = base + i * stride;
            if (kind == HAND) scratchMat.transformProject(src.getFloat(o), src.getFloat(o + 4), src.getFloat(o + 8), tmp);
            else scratchMat.transformPosition(src.getFloat(o), src.getFloat(o + 4), src.getFloat(o + 8), tmp);
            long v = out + i * (long) VERTEX;
            MemoryUtil.memPutFloat(v, tmp.x);
            MemoryUtil.memPutFloat(v + 4, tmp.y);
            MemoryUtil.memPutFloat(v + 8, tmp.z);
            MemoryUtil.memPutInt(v + 12, src.getInt(o + colour));
            int far = o + ((i & 3) < 2 ? 2 : -2) * format.getVertexSize() + uv;   // the opposite corner of the quad
            MemoryUtil.memPutInt(v + 16, inward(src.getFloat(o + uv), src.getFloat(far)) | inward(src.getFloat(o + uv + 4), src.getFloat(far + 4)) << 16);
            // the overlay texture's rows 0-7 are the red of a hurt mob
            MemoryUtil.memPutInt(v + 20, texture | (overlay >= 0 && src.getShort(o + overlay + 2) < 8 ? 256 : 0) | (bright ? 15 : glow(src.getShort(o + light), format)) << 9);
            MemoryUtil.memPutInt(v + 24, -1);
            if (kind == HAND) {
                cx += tmp.x;
                cy += tmp.y;
                cz += tmp.z;
            }
        }
        if (n >= 4 && !particle) places[kind].part(out, n >> 2);
        if (kind == HAND) {
            // centroid in view space (x right, y up, z backwards): where the hand sits relative to the eye
            tmp.set((float) (cx / n), (float) (cy / n), (float) (cz / n));
            new Matrix4f().rotation(camera.rotation()).invert().transformPosition(tmp);
            stats.handCentroid[0] += tmp.x;
            stats.handCentroid[1] += tmp.y;
            stats.handCentroid[2] += tmp.z;
            stats.handCentroidSamples++;
        }
        Draw draw = new Draw(kind, image, format, arenaVerts[kind], n);
        if (!offView && !particle) follow(draw);   // motion vectors are for what the camera sees
        draws.add(draw);
        arenaVerts[kind] += n;
        stats.draws++;
        stats.vertices += n;
        stats.cpuCaptureMsSum += (System.nanoTime() - t0) * 1e-6;
    }

    private final CoincidentQuads[] places = java.util.stream.Stream.generate(CoincidentQuads::new).limit(KINDS).toArray(CoincidentQuads[]::new);

    /** 16 bits, rounded towards the opposite corner and one step further: rounded outwards, an edge shows texels of the next picture in the atlas. */
    private static int inward(float v, float opposite) {
        float x = Math.max(0f, Math.min(1f, v)) * 65535f;
        return v == opposite ? Math.round(x) : v < opposite ? Math.min(65535, (int) Math.ceil(x) + 1) : Math.max(0, (int) x - 1);
    }

    /** How much a vertex glows, from its block light: fully bright (15) is only ever asked for, other levels come from EntityGlowM and ItemGlowM in the low bits. Moving blocks really stand beside lamps. */
    private static int glow(int block, VertexFormat format) {
        return format != DefaultVertexFormat.BLOCK && block >= 240 ? 15 : block & 15;
    }

    /** The number of a texture in this frame's list (from 1); 0 when there is none or the list is full. {@code map}: a pack's map, read texel by texel. */
    private int textureNumber(net.vulkanmod.vulkan.texture.VulkanImage image, boolean map) {
        if (image == null) return 0;
        for (int i = 0; i < textures.size(); i++) if (textures.get(i) == image) return i + 1;
        if (textures.size() >= TEXTURES - 1) return 0;
        textures.add(image);
        mapTexture.set(textures.size(), map);
        return textures.size();
    }

    /** This frame's texture list as descriptors for binding {@code binding} of a compute pass; unused places hold plain white. */
    void writeTextures(VkWriteDescriptorSet w, long set, int binding, MemoryStack stack) {
        var white = net.vulkanmod.vulkan.texture.VTextureSelector.getWhiteTexture();
        var infos = VkDescriptorImageInfo.calloc(TEXTURES, stack);
        for (int i = 0; i < TEXTURES; i++) {
            var image = i > 0 && i <= textures.size() ? textures.get(i - 1) : white;
            infos.get(i).imageView(image.getImageView()).sampler(i > 0 && i <= textures.size() && mapTexture.get(i) ? PrimaryPass.atlasSampler(image) : image.getSampler()).imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        }
        w.sType$Default().dstSet(set).dstBinding(binding).descriptorCount(TEXTURES).descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).pImageInfo(infos);
    }

    /**
     * Finds last frame's vertices of a mesh, for motion vectors. A mesh holds every mob with one texture, so a mob that comes or goes shifts those after it:
     * quads are matched from the front and then from the back, and a match must have the same texture corner and lie within a block of where it was.
     */
    private void follow(Draw d) {
        for (int i = 0; i < prevDraws.size() && i < prevUsed.length; i++) {
            Draw p = prevDraws.get(i);
            if (prevUsed[i] || p.kind != d.kind || p.texture != d.texture || p.format != d.format) continue;
            prevUsed[i] = true;
            long now = MemoryUtil.memAddress(arena[d.kind]) + d.start * (long) VERTEX, was = MemoryUtil.memAddress(prevArena[d.kind]) + p.start * (long) VERTEX;
            int front = 0, quads = d.count >> 2, prevQuads = p.count >> 2;
            while (front < quads && front < prevQuads && link(now, was, front, front, p.start)) front++;
            for (int k = 1; k <= quads - front && k <= prevQuads - front; k++) if (!link(now, was, quads - k, prevQuads - k, p.start)) {
                if (quads == prevQuads) continue;   // one quad that jumped (or was reordered): the others still pair up
                break;
            }
            return;
        }
    }

    private boolean link(long now, long was, int quad, int prevQuad, int prevStart) {
        long a = now + quad * 4L * VERTEX, b = was + prevQuad * 4L * VERTEX;
        if (MemoryUtil.memGetInt(a + 16) != MemoryUtil.memGetInt(b + 16) || MemoryUtil.memGetInt(a + 2 * VERTEX + 16) != MemoryUtil.memGetInt(b + 2 * VERTEX + 16)) return false;
        double dx = MemoryUtil.memGetFloat(a) + camX - MemoryUtil.memGetFloat(b) - prevCamX, dy = MemoryUtil.memGetFloat(a + 4) + camY - MemoryUtil.memGetFloat(b + 4) - prevCamY,
                dz = MemoryUtil.memGetFloat(a + 8) + camZ - MemoryUtil.memGetFloat(b + 8) - prevCamZ;
        if (dx * dx + dy * dy + dz * dz > 1) return false;
        for (int v = 0; v < 4; v++) MemoryUtil.memPutInt(a + v * VERTEX + 24, prevStart + prevQuad * 4 + v);
        return true;
    }

    private void note(String why) {
        var shader = RenderSystem.getShader();
        String key = (phase == PHASE_HAND ? "hand" : "world") + " " + why + " " + (shader == null ? "?" : shader.getName());
        if (stats.skipped.size() < 12 || stats.skipped.containsKey(key)) stats.skipped.merge(key, 1L, Long::sum);
    }

    // ---- build (end of frame)

    /** Uploads the capture into the slot and records the builds. Outside any render pass. */
    void recordLate(VkCommandBuffer cb, int slot) {
        long t0 = System.nanoTime();
        curSlot = slot;
        Buf[] set = slots[slot];
        boolean any = false, anyEntity = false, anyHand = false;
        int built = 0;
        IndexBuffer index = null;
        long indexAddress = 0;
        var dev = Vulkan.getVkDevice();
        VkAccelerationStructureBuildGeometryInfoKHR.Buffer infos = null;
        VkAccelerationStructureGeometryKHR.Buffer[] geoms = new VkAccelerationStructureGeometryKHR.Buffer[KINDS];
        VkAccelerationStructureBuildRangeInfoKHR.Buffer[] ranges = new VkAccelerationStructureBuildRangeInfoKHR.Buffer[KINDS];
        int[] order = new int[KINDS];
        boolean[] refits = new boolean[KINDS];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int k = 0; k < KINDS; k++) {
                if (set[k] == null) set[k] = new Buf();
                Buf b = set[k];
                b.count = 0;
                int n = arenaVerts[k] & ~3;
                if (n < 4) continue;
                if (n > AutoIndexBuffer.U16_MAX_VERTEX_COUNT && bigIndex == null) bigIndex = new AutoIndexBuffer(MAX_VERTS, AutoIndexBuffer.DrawType.QUADS);
                index = (n > AutoIndexBuffer.U16_MAX_VERTEX_COUNT ? bigIndex : Renderer.getDrawer().getQuadsIndexBuffer()).getIndexBuffer();
                indexAddress = bufferAddress(dev, index.getId());
                ensure(b, n);
                MemoryUtil.memCopy(MemoryUtil.memAddress(arena[k]), b.vertexPtr, n * (long) VERTEX);
                Vma.vmaFlushAllocation(Vulkan.getAllocator(), b.vertexAlloc, 0, n * (long) VERTEX);
                boolean same = n == b.lastCount;
                if (same) stats.prevCountMatches++;
                boolean refit = REFIT && k < FOLLOWED && same && b.lastMembers == members && b.built && b.sinceFull < FULL_EVERY;
                b.sinceFull = refit ? b.sinceFull + 1 : 0;
                b.built = true;
                b.lastCount = n;
                b.lastMembers = members;
                b.count = n;
                var g = VkAccelerationStructureGeometryKHR.calloc(1).sType$Default()
                        .geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR).flags(0)   /* see-through texels are cut out by the shaders */;
                var tri = g.get(0).geometry().triangles().sType$Default().vertexFormat(VK_FORMAT_R32G32B32_SFLOAT)
                        .vertexStride(VERTEX).maxVertex(n - 1).indexType(index.indexType.value);
                tri.vertexData().deviceAddress(bufferAddress(dev, b.vertexBuf));
                tri.indexData().deviceAddress(indexAddress);
                geoms[built] = g;
                refits[built] = refit;
                ranges[built] = VkAccelerationStructureBuildRangeInfoKHR.calloc(1).primitiveCount(n / 2);
                order[built++] = k;
                any = true;
                if (k == ENTITY) { anyEntity = true; stats.buildsEntity++; } else if (k == HAND) { anyHand = true; stats.buildsHand++; }
            }
            if (built > 0) {
                infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(built);
                var rp = MemoryUtil.memAllocPointer(built);
                for (int i = 0; i < built; i++) {
                    Buf b = set[order[i]];
                    infos.get(i).sType$Default().type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                            .flags(FLAGS)
                            .mode(refits[i] ? VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR
                                    : VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1)
                            .pGeometries(geoms[i]).srcAccelerationStructure(refits[i] ? b.as : VK_NULL_HANDLE)
                            .dstAccelerationStructure(b.as);
                    if (refits[i]) stats.refits++;
                    infos.get(i).scratchData().deviceAddress(b.scratchAddr);
                    rp.put(i, ranges[i].address());
                }
                vkCmdBuildAccelerationStructuresKHR(cb, infos, rp);
                buildBarrier(cb);
                MemoryUtil.memFree(rp);
                infos.free();
                for (int i = 0; i < built; i++) {
                    geoms[i].free();
                    ranges[i].free();
                }
            }
        }
        var white = net.vulkanmod.vulkan.texture.VTextureSelector.getWhiteTexture();   // fills the unused places of the list
        if (white.getCurrentLayout() != VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) try (MemoryStack stack = MemoryStack.stackPush()) { white.readOnlyLayout(stack, cb); }
        for (var image : textures) if (image.getCurrentLayout() != VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) try (MemoryStack stack = MemoryStack.stackPush()) { image.readOnlyLayout(stack, cb); }
        presentNow = any;
        stats.frames++;
        if (anyEntity) stats.framesWithEntities++;
        if (anyHand) stats.framesWithHand++;
        long total = 0;
        for (int k = 0; k < KINDS; k++) total += set[k] == null ? 0 : set[k].count;
        stats.maxVertices = Math.max(stats.maxVertices, total);
        double ms = (System.nanoTime() - t0) * 1e-6;
        stats.cpuBuildMsSum += ms;
        stats.cpuBuildMsMax = Math.max(stats.cpuBuildMsMax, ms);
    }

    /** (Re)allocates a kind's buffers for n vertices; a regrowth frees the old ones (this slot's last use has finished). */
    private void ensure(Buf b, int n) {
        if (b.as != 0 && b.capacity >= n) return;
        var dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        if (b.as != 0) {
            free(b);
            stats.regrowths++;
        }
        int cap = START_VERTS;
        while (cap < n) cap <<= 1;
        b.capacity = cap;
        long[] vb = createBuffer(allocator, cap * (long) VERTEX, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
                | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT, true);
        b.vertexBuf = vb[0];
        b.vertexAlloc = vb[1];
        b.vertexPtr = vb[2];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default()
                    .geometryType(VK_GEOMETRY_TYPE_TRIANGLES_KHR).flags(0)   /* see-through texels are cut out by the shaders */;
            geometry.get(0).geometry().triangles().sType$Default().vertexFormat(VK_FORMAT_R32G32B32_SFLOAT)
                    .vertexStride(VERTEX).maxVertex(cap - 1).indexType(VK_INDEX_TYPE_UINT32);
            var info = VkAccelerationStructureBuildGeometryInfoKHR.calloc(stack).sType$Default()
                    .type(VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                    .flags(FLAGS)
                    .mode(VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR).geometryCount(1).pGeometries(geometry);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(dev, VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info,
                    stack.ints(cap / 2), sizes);
            b.asBytes = align(sizes.accelerationStructureSize(), 256);
            b.scratchBytes = align(Math.max(sizes.buildScratchSize(), sizes.updateScratchSize()), 256) + 4096;
        }
        long[] ab = createBuffer(allocator, b.asBytes, VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR
                | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
        b.asBuf = ab[0];
        b.asAlloc = ab[1];
        b.as = createStructure(dev, b.asBuf, b.asBytes, VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR);
        b.asAddress = structureAddress(dev, b.as);
        long[] sb = createBuffer(allocator, b.scratchBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, false);
        b.scratchBuf = sb[0];
        b.scratchAlloc = sb[1];
        b.scratchAddr = align(bufferAddress(dev, b.scratchBuf), 256);
    }

    private static void free(Buf b) {
        long allocator = Vulkan.getAllocator();
        vkDestroyAccelerationStructureKHR(Vulkan.getVkDevice(), b.as, null);
        Vma.vmaDestroyBuffer(allocator, b.asBuf, b.asAlloc);
        Vma.vmaDestroyBuffer(allocator, b.vertexBuf, b.vertexAlloc);
        Vma.vmaDestroyBuffer(allocator, b.scratchBuf, b.scratchAlloc);
        b.as = 0;
        b.built = false;
    }

    /** Video memory held by the entity buffers, structures and scratch (all slots, bytes). */
    public long bytes() {
        long total = 0;
        for (Buf[] set : slots)
            for (Buf b : set)
                if (b != null && b.as != 0) total += b.capacity * (long) VERTEX + b.asBytes + b.scratchBytes;
        return total;
    }

    public void resetStats() {
        Stats s = stats;
        s.frames = s.framesWithEntities = s.framesWithHand = s.draws = s.vertices = s.skippedFormat = s.skippedMode = s.skippedShadowOutline =
                s.overCap = s.prevCountMatches = s.buildsEntity = s.buildsHand = s.regrowths = s.refits = s.gpuSamples =
                        s.maxVertices = s.handCentroidSamples = s.offViewMobs = 0;
        s.offViewMsSum = s.gpuEntityMsSum = s.cpuCaptureMsSum = s.cpuBuildMsSum = s.cpuBuildMsMax = s.gpuMsSum = s.gpuMsMax = 0;
        s.handCentroid = new double[3];
    }

    public void close() {
        if (bigIndex != null) bigIndex.freeBuffer();
        bigIndex = null;
        for (Buf[] set : slots)
            for (int k = 0; k < KINDS; k++)
                if (set[k] != null && set[k].as != 0) free(set[k]);
        for (int k = 0; k < KINDS; k++) {
            if (histBuf[k] != 0) org.lwjgl.util.vma.Vma.vmaDestroyBuffer(Vulkan.getAllocator(), histBuf[k], histAlloc[k]);
            histBuf[k] = 0;
            if (arena[k] != null) MemoryUtil.memFree(arena[k]);
            arena[k] = null;
            if (prevArena[k] != null) MemoryUtil.memFree(prevArena[k]);
            prevArena[k] = null;
        }
    }

    // ---- AccelSource
    // ---- history for motion vectors (M4 4.3b, docs/plans/M4/motion.md)

    private final long[] histBuf = new long[KINDS], histAlloc = new long[KINDS], histAddr = new long[KINDS];
    private final int[] histCount = new int[KINDS];

    /** Device address of last frame's vertices of a kind (allocated on first use; positions relative to last frame's camera). */
    public long historyAddress(int kind) {
        if (histBuf[kind] == 0) {
            long[] hb = createBuffer(Vulkan.getAllocator(), MAX_VERTS * (long) VERTEX, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT, false);
            histBuf[kind] = hb[0];
            histAlloc[kind] = hb[1];
            histAddr[kind] = bufferAddress(Vulkan.getVkDevice(), hb[0]);
        }
        return histAddr[kind];
    }

    /** Bit k set when last frame's vertices of kind k are there (each vertex names its own, {@link #follow}). Call before recordHistory. */
    public int historyMatches() {
        int mask = 0;
        Buf[] set = slots[curSlot];
        for (int k = 0; k < FOLLOWED; k++) {
            Buf b = set[k];
            if (b != null && b.as != 0 && b.count >= 4 && histCount[k] > 0 && histCount[k] == (prevCount(k) & ~3)) mask |= 1 << k;
        }
        return mask;
    }

    private int prevCount(int kind) {
        int n = 0;
        for (Draw d : prevDraws) if (d.kind == kind) n += d.count;
        return n;
    }

    /** After the pass that reads the history: keeps this frame's vertices for the next one. Outside any render pass. */
    public void recordHistory(VkCommandBuffer cb, MemoryStack stack) {
        Buf[] set = slots[curSlot];
        var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_READ_BIT).dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT);
        vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
        for (int k = 0; k < FOLLOWED; k++) {
            Buf b = set[k];
            int n = b == null || b.as == 0 ? 0 : b.count;
            if (n >= 4 && n <= MAX_VERTS) {
                historyAddress(k);
                var region = VkBufferCopy.calloc(1, stack).srcOffset(0).dstOffset(0).size(n * (long) VERTEX);
                vkCmdCopyBuffer(cb, b.vertexBuf, histBuf[k], region);
                histCount[k] = n;
            } else {
                histCount[k] = 0;
            }
        }
        // the next frame's primary pass starts with a barrier whose source includes TRANSFER_WRITE
    }

    @Override
    public String name() { return "entities"; }

    @Override
    public boolean dynamic() { return true; }

    @Override
    public void collect(List<AccelInstance> out, long rx, long ry, long rz) {
        Buf[] set = slots[curSlot];
        for (int k = 0; k < KINDS; k++) {
            Buf b = set[k];
            if (b == null || b.count < 4 || b.as == 0) continue;
            if (b.addrOfBuf != b.vertexBuf) {
                b.addrOfBuf = b.vertexBuf;
                b.vertexAddr = bufferAddress(Vulkan.getVkDevice(), b.vertexBuf);
            }
            out.add(new AccelInstance(b.asAddress, new float[]{1, 0, 0, (float) (camX - rx), 0, 1, 0, (float) (camY - ry),
                    0, 0, 1, (float) (camZ - rz)}, MASK[k], CUSTOM[k], new long[]{b.vertexAddr},
                    AccelInstance.STRIDE_ENTITY));
        }
    }
}
