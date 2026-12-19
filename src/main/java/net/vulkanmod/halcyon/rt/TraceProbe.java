package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * TraceProbe (docs/plans/M2, 2.4): a minimal ray query compute pass against the scene's TLAS, used to prove the
 * geometry is where the world says it is and to time primary rays. Debug tool, run from the G0 spike.
 *
 * <p>Grid check: vertical rays over a square around the camera, once per instance mask (solid, water, far, any). The
 * GPU result is compared with the game's own ray cast (outline shapes; water by a fluid-aware cast). Disagreements are
 * reported by kind, never folded into misses: the GPU hit where the game sees nothing, the GPU missing where the game
 * hits, a hit at the wrong distance, and rays that miss in both. Water also reports how many water surfaces each ray
 * crosses (a doubled face would show as 2), and the any-mask hit must equal the nearest of the three masks.
 *
 * <p>Primary check: one 2560x1440 frame of rays from the camera, timed with GPU timestamps (a baseline for 2.4's
 * go/no-go; rays only, no shading).
 */
public final class TraceProbe {
    private static final int GRID = 96;
    private static final float SPACING = 2f;
    private static final float START_Y = 320f;
    private static final int PRIMARY_W = 2560, PRIMARY_H = 1440, PRIMARY_REPEATS = 20;
    private static final double TOLERANCE = 1.0;

    private TraceProbe() {}

    /** An entity or block entity the game says is there: world-space box and a label (set by the caller before run). */
    public record Box(String label, double x0, double y0, double z0, double x1, double y1, double z1) {}

    /** Boxes for the entity check; empty skips it. */
    public static List<Box> entityBoxes = List.of();

    /** Per mask counters: how the GPU agrees with the game. */
    private static final class Agree {
        long bothMiss, match, matchExact, gpuOnly, cpuOnly, wrongDistance;
        double maxAbsMatch;
        final Map<String, Integer> blocks = new TreeMap<>();

        void add(double gpu, double cpu, String block) {
            boolean g = gpu >= 0, c = cpu >= 0;
            if (!g && !c) bothMiss++;
            else if (g && !c) { gpuOnly++; blocks.merge("gpuOnly " + block, 1, Integer::sum); }
            else if (!g) { cpuOnly++; blocks.merge("cpuOnly " + block, 1, Integer::sum); }
            else {
                double d = Math.abs(gpu - cpu);
                if (d <= TOLERANCE) {
                    match++;
                    if (d <= 0.02) matchExact++;
                    maxAbsMatch = Math.max(maxAbsMatch, d);
                } else {
                    wrongDistance++;
                    blocks.merge("wrongDistance " + block, 1, Integer::sum);
                }
            }
        }

        Map<String, Object> report() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bothMiss", bothMiss);
            m.put("match", match);
            m.put("matchWithin0.02", matchExact);
            m.put("maxAbsErrorOfMatches", Math.round(maxAbsMatch * 1000) / 1000.0);
            m.put("gpuHitGameNone", gpuOnly);
            m.put("gameHitGpuMiss", cpuOnly);
            m.put("wrongDistance", wrongDistance);
            List<Map.Entry<String, Integer>> top = new ArrayList<>(blocks.entrySet());
            top.sort((a, b) -> b.getValue() - a.getValue());
            Map<String, Integer> t = new LinkedHashMap<>();
            for (int i = 0; i < Math.min(6, top.size()); i++) t.put(top.get(i).getKey(), top.get(i).getValue());
            m.put("topMismatchBlocks", t);
            return m;
        }
    }

    public static Map<String, Object> run(SceneAccel scene, FakeFarSource far) {
        Map<String, Object> out = new LinkedHashMap<>();
        VkDevice dev = Vulkan.getVkDevice();
        long allocator = Vulkan.getAllocator();
        Minecraft mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();

        String source;
        try (InputStream in = TraceProbe.class.getResourceAsStream("/assets/vulkanmod/halcyon/trace_probe.comp")) {
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("trace_probe.comp missing", e);
        }
        SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("trace_probe.comp", source, SPIRVUtils.ShaderKind.COMPUTE_SHADER);

        long layout, pipelineLayout, module, pipeline, pool, set, queryPool;
        long[] outBuf, cntBuf;
        int gridRays = GRID * GRID;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var bindings = VkDescriptorSetLayoutBinding.calloc(3, stack);
            bindings.get(0).binding(0).descriptorType(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            bindings.get(1).binding(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            bindings.get(2).binding(2).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .pBindings(bindings), null, p), "descriptor set layout");
            layout = p.get(0);
            var range = VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(96);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pSetLayouts(stack.longs(layout)).pPushConstantRanges(range), null, p), "pipeline layout");
            pipelineLayout = p.get(0);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default()
                    .pCode(spv.bytecode()), null, p), "shader module");
            module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module)
                    .pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "compute pipeline");
            pipeline = p.get(0);

            var sizes = VkDescriptorPoolSize.calloc(2, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).descriptorCount(1);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(2);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(1)
                    .pPoolSizes(sizes), null, p), "descriptor pool");
            pool = p.get(0);
            check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                    .descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "descriptor set");
            set = p.get(0);

            outBuf = createReadback(allocator, gridRays * 32L, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
            cntBuf = createReadback(allocator, 16, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);

            var asWrite = VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).sType$Default()
                    .pAccelerationStructures(stack.longs(scene.traceHandle()));
            var writes = VkWriteDescriptorSet.calloc(3, stack);
            writes.get(0).sType$Default().dstSet(set).dstBinding(0).descriptorCount(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR).pNext(asWrite.address());
            writes.get(1).sType$Default().dstSet(set).dstBinding(1).descriptorCount(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(outBuf[0]).offset(0).range(VK_WHOLE_SIZE));
            writes.get(2).sType$Default().dstSet(set).dstBinding(2).descriptorCount(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(cntBuf[0]).offset(0).range(VK_WHOLE_SIZE));
            vkUpdateDescriptorSets(dev, writes, null);

            check(vkCreateQueryPool(dev, VkQueryPoolCreateInfo.calloc(stack).sType$Default()
                    .queryType(VK_QUERY_TYPE_TIMESTAMP).queryCount(2), null, p), "query pool");
            queryPool = p.get(0);
        }

        long rx = scene.rebaseX(), ry = scene.rebaseY(), rz = scene.rebaseZ();
        long gx0 = (long) Math.floor(cam.x) - GRID, gz0 = (long) Math.floor(cam.z) - GRID;
        // 1. grid
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer pc = stack.malloc(96).order(ByteOrder.nativeOrder());
            pc.putFloat((float) (cam.x - rx)).putFloat((float) (cam.y - ry)).putFloat((float) (cam.z - rz)).putFloat(0f);
            for (int i = 0; i < 12; i++) pc.putFloat(0f);
            pc.putInt(GRID).putInt(GRID).putInt(PRIMARY_W).putInt(PRIMARY_H);
            pc.putFloat((float) (gx0 - rx)).putFloat((float) (gz0 - rz)).putFloat(SPACING).putFloat((float) (START_Y - ry));
            pc.flip();
            dispatch(dev, pipeline, pipelineLayout, set, pc, (gridRays + 63) / 64, 1, null, 0);
        }
        Vma.vmaInvalidateAllocation(allocator, outBuf[1], 0, VK_WHOLE_SIZE);
        var data = MemoryUtil.memFloatBuffer(outBuf[2], gridRays * 8);

        var level = mc.level;
        Agree solid = new Agree(), water = new Agree(), farA = new Agree();
        long maskInconsistent = 0;
        long[] crossingHist = new long[4];
        long waterExpectedRays = 0, crossingsAgree = 0, crossingsMore = 0, crossingsFewer = 0, cubeRays = 0,
                cubeExact = 0, cubeWithin = 0, invisibleHits = 0;
        List<String> crossingSamples = new ArrayList<>(), cubeOutliers = new ArrayList<>();
        for (int i = 0; i < gridRays; i++) {
            double wx = gx0 + (i % GRID) * (double) SPACING + 0.37, wz = gz0 + (i / GRID) * (double) SPACING + 0.61;
            double tSolid = data.get(i * 8), tWater = data.get(i * 8 + 1), tFar = data.get(i * 8 + 3),
                    tAny = data.get(i * 8 + 4);
            int crossings = (int) data.get(i * 8 + 2);
            Vec3 from = new Vec3(wx, START_Y, wz), to = new Vec3(wx, -70, wz);
            BlockHitResult r1 = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                    mc.player));
            boolean hit1 = r1.getType() == HitResult.Type.BLOCK;
            double cSolid = hit1 ? START_Y - r1.getLocation().y : -1;
            String b1 = hit1 ? name(level.getBlockState(r1.getBlockPos()).getBlock()) : "none";
            boolean invisible = hit1 && level.getBlockState(r1.getBlockPos()).getRenderShape() == RenderShape.INVISIBLE;
            if (invisible) invisibleHits++;
            if (hit1 && !invisible) {
                var st = level.getBlockState(r1.getBlockPos());
                if (st.isCollisionShapeFullBlock(level, r1.getBlockPos()) && tSolid >= 0) {
                    cubeRays++;
                    double d = Math.abs(tSolid - cSolid);
                    if (d <= 0.02) cubeExact++;
                    if (d <= TOLERANCE) cubeWithin++;
                    else if (cubeOutliers.size() < 8) {
                        var above = level.getBlockState(BlockPos.containing(wx, START_Y - tSolid + 0.01, wz));
                        var at = level.getBlockState(BlockPos.containing(wx, START_Y - tSolid - 0.01, wz));
                        cubeOutliers.add(String.format("x=%.1f z=%.1f gpuT=%.3f (y=%.2f) gameT=%.3f (y=%.2f) gameBlock=%s "
                                + "blockAtGpuHitAbove=%s blockAtGpuHitBelow=%s", wx, wz, tSolid, START_Y - tSolid, cSolid,
                                START_Y - cSolid, b1, name(above.getBlock()), name(at.getBlock())));
                    }
                }
            }
            // water: scan the column for entries into water or a translucent block; each is one expected surface
            double cWater = -1;
            int expected = 0;
            boolean prev = false;
            int lowY = Integer.MIN_VALUE;
            StringBuilder chain = new StringBuilder();
            var pos = new BlockPos.MutableBlockPos();
            for (int y = (int) START_Y - 1; y >= level.getMinBuildHeight(); y--) {
                pos.set(Mth.floor(wx), y, Mth.floor(wz));
                var st = level.getBlockState(pos);
                var fluid = st.getFluidState();
                boolean isWater = fluid.is(FluidTags.WATER);
                boolean w = isWater || ItemBlockRenderTypes.getChunkRenderType(st) == RenderType.translucent();
                if (w) lowY = y;
                if (w) chain.append(y).append(':').append(name(st.getBlock())).append(isWater ? "(w)" : "").append(' ');
                if (w && !prev) {
                    expected++;
                    if (cWater < 0) cWater = START_Y - (y + (isWater ? fluid.getHeight(level, pos) : 1.0));
                }
                prev = w;
            }
            if (expected > 0) waterExpectedRays++;
            if (crossings == expected) crossingsAgree++;
            else {
                if (crossings > expected) crossingsMore++;
                else crossingsFewer++;
                if (crossingSamples.size() < 6)
                    crossingSamples.add(String.format("x=%.1f z=%.1f gpu=%d expected=%d column: %s below the lowest: %s", wx, wz, crossings, expected, chain,
                            lowY == Integer.MIN_VALUE ? "-" : name(level.getBlockState(pos.set(Mth.floor(wx), lowY - 1, Mth.floor(wz))).getBlock())));
            }
            if (!invisible) solid.add(tSolid, cSolid, tSolid >= 0 && !hit1 ? name(level.getBlockState(BlockPos.containing(wx,
                    START_Y - tSolid - 0.01, wz)).getBlock()) : b1);
            water.add(tWater, cWater, tWater >= 0 && cWater < 0 ? name(level.getBlockState(BlockPos.containing(wx,
                    START_Y - tWater - 0.01, wz)).getBlock()) : (cWater >= 0 ? "water" : b1));
            double cFar = far.covers(wx, wz) ? START_Y - far.height() : -1;
            farA.add(tFar, cFar, "far");
            crossingHist[Math.min(crossings, 3)]++;
            double nearest = Double.MAX_VALUE;
            for (double t : new double[]{tSolid, tWater, tFar}) if (t >= 0) nearest = Math.min(nearest, t);
            boolean anyOk = nearest == Double.MAX_VALUE ? tAny < 0 : Math.abs(tAny - nearest) < 0.02;
            if (!anyOk) maskInconsistent++;
        }
        Map<String, Object> grid = new LinkedHashMap<>();
        grid.put("rays", gridRays);
        grid.put("spacingBlocks", SPACING);
        grid.put("tolerance", TOLERANCE);
        grid.put("solid", solid.report());
        grid.put("solidRaysExcludedInvisibleBlocks", invisibleHits);
        grid.put("water", water.report());
        grid.put("waterRaysExpectedByGame", waterExpectedRays);
        Map<String, Object> cross = new LinkedHashMap<>();
        cross.put("equalToExpected", crossingsAgree);
        cross.put("gpuMoreThanExpected", crossingsMore);
        cross.put("gpuFewerThanExpected", crossingsFewer);
        cross.put("samples", crossingSamples);
        grid.put("waterSurfaceCountVsGame", cross);
        Map<String, Object> cube = new LinkedHashMap<>();
        cube.put("raysHittingFullCubes", cubeRays);
        cube.put("within0.02", cubeExact);
        cube.put("within1.0", cubeWithin);
        cube.put("outliersOver1.0", cubeOutliers);
        grid.put("solidFullCubesOnly", cube);
        Map<String, Long> ch = new LinkedHashMap<>();
        ch.put("0", crossingHist[0]);
        ch.put("1", crossingHist[1]);
        ch.put("2", crossingHist[2]);
        ch.put("3+", crossingHist[3]);
        grid.put("waterSurfacesCrossed", ch);
        grid.put("far", farA.report());
        grid.put("anyMaskNotNearestOfMasks", maskInconsistent);
        out.put("grid", grid);

        // 1b. entities: a dense grid of vertical rays over the boxes, entity mask only
        if (!entityBoxes.isEmpty()) out.put("entities", entityGrid(dev, allocator, pipeline, pipelineLayout, set, outBuf,
                rx, ry, rz));

        // 2. primary rays, timed, from three views (the scene's, straight down, level) to get dense and sparse hit rates
        Map<String, Object> primary = new LinkedHashMap<>();
        primary.put("resolution", PRIMARY_W + "x" + PRIMARY_H);
        primary.put("repeats", PRIMARY_REPEATS);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            double fov = Math.toRadians(mc.options.fov().get());
            float tanHalf = (float) Math.tan(fov / 2);
            float aspect = PRIMARY_W / (float) PRIMARY_H;
            var look = camera.getLookVector();
            var left = camera.getLeftVector();
            float hl = (float) Math.sqrt(look.x() * look.x() + look.z() * look.z());
            float[][] fwds = {{look.x(), look.y(), look.z()}, {0, -1, 0}, {look.x() / hl, 0, look.z() / hl}};
            String[] names = {"sceneView", "straightDown", "level"};
            int groups = (PRIMARY_W * PRIMARY_H + 63) / 64;
            for (int v = 0; v < 3; v++) {
                float[] f = fwds[v];
                float rxv = -f[2], rzv = f[0], rl = (float) Math.sqrt(rxv * rxv + rzv * rzv);
                float[] r = rl < 1e-3f ? new float[]{-left.x(), -left.y(), -left.z()} : new float[]{rxv / rl, 0, rzv / rl};
                float[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
                ByteBuffer pc = stack.malloc(96).order(ByteOrder.nativeOrder());
                pc.putFloat((float) (cam.x - rx)).putFloat((float) (cam.y - ry)).putFloat((float) (cam.z - rz)).putFloat(1f);
                pc.putFloat(f[0]).putFloat(f[1]).putFloat(f[2]).putFloat(0f);
                pc.putFloat(r[0] * tanHalf * aspect).putFloat(r[1] * tanHalf * aspect).putFloat(r[2] * tanHalf * aspect)
                        .putFloat(0f);
                pc.putFloat(u[0] * tanHalf).putFloat(u[1] * tanHalf).putFloat(u[2] * tanHalf).putFloat(0f);
                pc.putInt(GRID).putInt(GRID).putInt(PRIMARY_W).putInt(PRIMARY_H);
                pc.putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f);
                pc.flip();
                for (int i = 0; i < 4; i++) MemoryUtil.memPutInt(cntBuf[2] + i * 4L, 0);
                dispatch(dev, pipeline, pipelineLayout, set, pc, groups, 1, null, 0); // warm-up, also gives the counts
                Vma.vmaInvalidateAllocation(allocator, cntBuf[1], 0, VK_WHOLE_SIZE);
                long hits = MemoryUtil.memGetInt(cntBuf[2]) & 0xFFFFFFFFL;
                long rays = MemoryUtil.memGetInt(cntBuf[2] + 4) & 0xFFFFFFFFL;
                long ent = MemoryUtil.memGetInt(cntBuf[2] + 8) & 0xFFFFFFFFL;
                long hand = MemoryUtil.memGetInt(cntBuf[2] + 12) & 0xFFFFFFFFL;
                double ms = dispatch(dev, pipeline, pipelineLayout, set, pc, groups, PRIMARY_REPEATS, queryPool, 0);
                Map<String, Object> view = new LinkedHashMap<>();
                view.put("rays", rays);
                view.put("hitFraction", rays == 0 ? 0 : Math.round(1000.0 * hits / rays) / 1000.0);
                view.put("entityRays", ent);
                view.put("handRays", hand);
                view.put("gpuMsPerFrame", Math.round(ms * 1000) / 1000.0);
                primary.put(names[v], view);
            }
        }
        out.put("primary", primary);

        vkDeviceWaitIdle(dev);
        vkDestroyQueryPool(dev, queryPool, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyShaderModule(dev, module, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        Vma.vmaDestroyBuffer(allocator, outBuf[0], outBuf[1]);
        Vma.vmaDestroyBuffer(allocator, cntBuf[0], cntBuf[1]);
        spv.free();
        return out;
    }

    /**
     * Rays straight down over the union of the boxes (spacing 0.15, wider boxes get a wider spacing), entity mask only.
     * Reports per label how many columns inside the box footprint are hit at a plausible height, and any hit that is
     * outside every box (footprint grown by 0.3, height range grown by 0.3 below and 0.5 above) as stray.
     */
    private static Map<String, Object> entityGrid(VkDevice dev, long allocator, long pipeline, long pipelineLayout, long set,
                                                  long[] outBuf, long rx, long ry, long rz) {
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Box b : entityBoxes) {
            minX = Math.min(minX, b.x0());
            maxX = Math.max(maxX, b.x1());
            minZ = Math.min(minZ, b.z0());
            maxZ = Math.max(maxZ, b.z1());
        }
        double span = Math.max(maxX - minX, maxZ - minZ) + 1.0;
        double spacing = Math.max(0.15, span / (GRID - 2));
        double gx0 = (minX + maxX) / 2 - GRID * spacing / 2 - 0.37, gz0 = (minZ + maxZ) / 2 - GRID * spacing / 2 - 0.61;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer pc = stack.malloc(96).order(ByteOrder.nativeOrder());
            for (int i = 0; i < 16; i++) pc.putFloat(0f);
            pc.putInt(GRID).putInt(GRID).putInt(PRIMARY_W).putInt(PRIMARY_H);
            pc.putFloat((float) (gx0 - rx)).putFloat((float) (gz0 - rz)).putFloat((float) spacing)
                    .putFloat((float) (START_Y - ry));
            pc.flip();
            dispatch(dev, pipeline, pipelineLayout, set, pc, (GRID * GRID + 63) / 64, 1, null, 0);
        }
        Vma.vmaInvalidateAllocation(allocator, outBuf[1], 0, VK_WHOLE_SIZE);
        var data = MemoryUtil.memFloatBuffer(outBuf[2], GRID * GRID * 8);
        int n = entityBoxes.size();
        long[] foot = new long[n], hit = new long[n];
        long stray = 0, anyHit = 0, outOfRange = 0;
        List<String> samples = new ArrayList<>();
        for (int i = 0; i < GRID * GRID; i++) {
            double wx = gx0 + (i % GRID) * spacing + 0.37, wz = gz0 + (i / GRID) * spacing + 0.61;
            double t = data.get(i * 8 + 7), y = START_Y - t;
            boolean got = t >= 0;
            if (got) anyHit++;
            boolean inside = false, plausible = false;
            for (int k = 0; k < n; k++) {
                Box b = entityBoxes.get(k);
                if (wx >= b.x0() && wx <= b.x1() && wz >= b.z0() && wz <= b.z1()) {
                    foot[k]++;
                    if (got && y >= b.y0() - 0.3 && y <= b.y1() + 0.5) hit[k]++;
                }
                if (wx >= b.x0() - 0.3 && wx <= b.x1() + 0.3 && wz >= b.z0() - 0.3 && wz <= b.z1() + 0.3) {
                    inside = true;
                    if (y >= b.y0() - 0.3 && y <= b.y1() + 0.5) plausible = true;
                }
            }
            if (got && !inside) {
                stray++;
                if (samples.size() < 6) samples.add(String.format("outside every box at x=%.2f z=%.2f y=%.2f", wx, wz, y));
            } else if (got && !plausible) {
                outOfRange++;
                if (samples.size() < 6) samples.add(String.format("wrong height at x=%.2f z=%.2f y=%.2f", wx, wz, y));
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("boxes", n);
        res.put("spacingBlocks", Math.round(spacing * 1000) / 1000.0);
        res.put("columnsHit", anyHit);
        res.put("hitOutsideEveryBox", stray);
        res.put("hitAtWrongHeight", outOfRange);
        List<String> per = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            Box b = entityBoxes.get(k);
            per.add(String.format("%s box %.1f,%.1f,%.1f: %d of %d footprint columns hit (%.0f%%)", b.label(), b.x0(), b.y0(),
                    b.z0(), hit[k], foot[k], foot[k] == 0 ? 0.0 : 100.0 * hit[k] / foot[k]));
        }
        res.put("perBox", per);
        res.put("samples", samples);
        return res;
    }

    private static String name(net.minecraft.world.level.block.Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    /**
     * Records and runs the dispatch {@code repeats} times (compute barrier between), waits, and returns the GPU time per
     * repeat in milliseconds when a timestamp pool is given (else 0).
     */
    private static double dispatch(VkDevice dev, long pipeline, long pipelineLayout, long set, ByteBuffer pc, int groups,
                                   int repeats, Long queryPool, int unused) {
        return dispatch(dev, pipeline, pipelineLayout, set, pc, groups, repeats, queryPool == null ? 0 : queryPool);
    }

    private static double dispatch(VkDevice dev, long pipeline, long pipelineLayout, long set, ByteBuffer pc, int groups,
                                   int repeats, long queryPool) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var cb = DeviceManager.getGraphicsQueue().beginCommands();
            if (queryPool != 0) {
                vkCmdResetQueryPool(cb.handle, queryPool, 0, 2);
                vkCmdWriteTimestamp(cb.handle, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, queryPool, 0);
            }
            vkCmdBindPipeline(cb.handle, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(cb.handle, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null);
            vkCmdPushConstants(cb.handle, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, pc);
            for (int i = 0; i < repeats; i++) {
                vkCmdDispatch(cb.handle, groups, 1, 1);
                var barrier = VkMemoryBarrier.calloc(1, stack).sType$Default()
                        .srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT
                                | VK_ACCESS_SHADER_WRITE_BIT);
                vkCmdPipelineBarrier(cb.handle, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                        VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, barrier, null, null);
            }
            if (queryPool != 0) vkCmdWriteTimestamp(cb.handle, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, queryPool, 1);
            var host = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT)
                    .dstAccessMask(VK_ACCESS_HOST_READ_BIT);
            vkCmdPipelineBarrier(cb.handle, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, host,
                    null, null);
            DeviceManager.getGraphicsQueue().submitCommands(cb);
            DeviceManager.getGraphicsQueue().waitIdle();
            if (queryPool == 0) return 0;
            LongBuffer r = stack.mallocLong(2);
            check(vkGetQueryPoolResults(dev, queryPool, 0, 2, r, 8, VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT),
                    "timestamps");
            var props = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(DeviceManager.physicalDevice, props);
            double period = props.limits().timestampPeriod();
            return (r.get(1) - r.get(0)) * period * 1e-6 / repeats;
        }
    }
}
