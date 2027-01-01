package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

import java.nio.LongBuffer;

import static net.vulkanmod.halcyon.rt.AccelUtil.*;
import static org.lwjgl.vulkan.VK10.*;

/**
 * Makes the ray traced picture the game's own (docs/plans/M5/final-image.md): traced as soon as the world and the hand are captured, put in place of the raster
 * picture, then what only the raster knows is drawn over it ({@link Overlay}); after that the game draws hotbar, chat and menus as always.
 */
public final class FinalImage {
    private static boolean covers, sky, done;

    // what the depth pass needs of the frame just traced (PrimaryPass)
    static final Matrix4f viewProj = new Matrix4f(), invViewProj = new Matrix4f();
    static final Vector3f eye = new Vector3f();
    static float jitterX, jitterY;

    private static final int UBO = 176;
    private static long layout, pipelineLayout, pipeline, pool, sampler, buffer, bufferAlloc, bufferBytes;
    private static long[] sets, ubo, uboAlloc, uboPtr;
    private static boolean failed;

    private FinalImage() {}

    /** A world render starts. */
    public static void worldBegins() {
        covers = PrimaryPass.coversTerrain();
        sky = false;
        Overlay.clear();
    }

    /** The game draws its sky or its clouds: ours are in the picture already. */
    public static void sky(boolean on) { sky = on; }

    /** True when the raster must not draw this mesh: the rays have it, or it waits for the picture to be drawn over. */
    public static boolean taken(MeshData mesh) {
        int phase = EntityCapture.phase();
        if (!covers || phase == EntityCapture.PHASE_NONE || mesh.drawState().vertexCount() <= 0) return false;
        var shader = RenderSystem.getShader();
        var target = Renderer.getInstance().getBoundFramebuffer();
        if (shader == null || target != null && target != Renderer.getInstance().getSwapChain()) return false;
        var d = mesh.drawState();
        Overlay.Fate fate = Overlay.fate(shader.getName(), d.format(), d.mode(), phase == EntityCapture.PHASE_HAND, sky);
        // the wide, faint part of a beacon's beam: light over the rest, not a pillar
        if (fate == Overlay.Fate.RAYS && shader.getName().contains("beacon_beam") && (mesh.vertexBuffer().get(mesh.vertexBuffer().position() + d.format().getOffset(VertexFormatElement.COLOR) + 3) & 255) < 128) fate = Overlay.Fate.KEEP;
        if (fate == Overlay.Fate.DRAW) return false;
        try (mesh) {
            if (fate == Overlay.Fate.RAYS) EntityCapture.capture(mesh);
            else if (fate == Overlay.Fate.DROP && phase == EntityCapture.PHASE_WORLD && shader.getName().contains("water_mask")) Hulls.add(mesh);
            else if (fate == Overlay.Fate.KEEP) {
                if (Overlay.particles(d.format(), d.mode())) EntityCapture.particles(mesh);
                Overlay.keep(mesh, shader);
            }
        }
        return true;
    }

    /** The world and the hand are drawn, the interface is not yet. */
    public static void afterWorld() {
        covers = false;
        if (!PrimaryPass.enabled() || PrimaryPass.failed() || Renderer.skipRendering || !Renderer.isRecording()) {
            Overlay.clear();
            return;
        }
        Renderer r = Renderer.getInstance();
        VkCommandBuffer cb = Renderer.getCommandBuffer();
        r.endRenderPass(cb);
        AccelFrame.recordLate(cb, Renderer.getCurrentFrame());
        done = true;
        SwapChain swap = r.getSwapChain();
        VRenderSystem.disablePolygonOffset();
        boolean drawn = false;
        for (int particles = 0; particles < 2; particles++) {          // outlines and writing are seen through water; particles end at its surface, the rays see those beyond
            if (particles == 0 ? !Overlay.any(false) && Overlay.any(true) : !Overlay.any(true)) continue;
            if (drawn) r.endRenderPass(cb);
            drawn = true;
            over(cb, r, swap, particles != 0);
        }
        Overlay.clear();
        if (net.minecraft.client.Minecraft.getInstance().options.hideGui) beforeInterface();   // otherwise after the darkened edges: FrameGenGuiM
    }

    /** Frame generation wants the picture without hotbar and chat, which a generated frame must not bend. */
    public static void beforeInterface() {
        if (!FrameGen.on()) return;
        Renderer r = Renderer.getInstance();
        VkCommandBuffer cb = Renderer.getCommandBuffer();
        r.endRenderPass(cb);
        try (MemoryStack stack = MemoryStack.stackPush()) { FrameGen.withoutInterface(cb, stack); }
        target(cb, r, r.getSwapChain());
    }

    private static void over(VkCommandBuffer cb, Renderer r, SwapChain swap, boolean particles) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (Overlay.any(particles) && PrimaryPass.shownLastRecord() && !failed) depth(cb, Renderer.getCurrentFrame(), swap, stack, particles);
        }
        target(cb, r, swap);
        r.forgetPipeline();   // an upscaler's runtime may have bound its own
        net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "particles, text and the interface");
        Overlay.draw(particles);
    }

    /** The game draws into its picture again. */
    private static void target(VkCommandBuffer cb, Renderer r, SwapChain swap) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            swap.getColorAttachment().transitionImageLayout(stack, cb, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            r.getMainPass().rebindMainTarget();
            vkCmdSetViewport(cb, 0, swap.viewport(stack));
            vkCmdSetScissor(cb, 0, swap.scissor(stack));
        }
    }

    /** At the end of the frame: whether the rays have run already. Without a world they have not. */
    public static boolean ranThisFrame() {
        boolean ran = done;
        done = false;
        return ran;
    }

    // ---- the picture's depth into the game's depth buffer

    private static void init() {
        VkDevice dev = Vulkan.getVkDevice();
        int frames = Math.max(1, Renderer.getFramesNum());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            var b = VkDescriptorSetLayoutBinding.calloc(6, stack);
            for (int i = 0; i < 6; i++) b.get(i).binding(i).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT)
                    .descriptorType(i < 4 ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : i == 4 ? VK_DESCRIPTOR_TYPE_STORAGE_BUFFER : VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER);
            check(vkCreateDescriptorSetLayout(dev, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(b), null, p), "final depth set layout");
            layout = p.get(0);
            check(vkCreatePipelineLayout(dev, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(layout)), null, p), "final depth pipeline layout");
            pipelineLayout = p.get(0);
            SPIRVUtils.SPIRV spv = SPIRVUtils.compileShader("final_depth.comp", ShaderSource.load("final_depth.comp"), SPIRVUtils.ShaderKind.COMPUTE_SHADER);
            check(vkCreateShaderModule(dev, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spv.bytecode()), null, p), "final depth module");
            long module = p.get(0);
            var ci = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(pipelineLayout);
            ci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(dev, VK_NULL_HANDLE, ci, null, p), "final depth pipeline");
            pipeline = p.get(0);
            vkDestroyShaderModule(dev, module, null);
            var sizes = VkDescriptorPoolSize.calloc(3, stack);
            sizes.get(0).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(8 * frames);
            sizes.get(1).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(2 * frames);
            sizes.get(2).type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(2 * frames);
            check(vkCreateDescriptorPool(dev, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(2 * frames).pPoolSizes(sizes), null, p), "final depth pool");
            pool = p.get(0);
            check(vkCreateSampler(dev, VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_NEAREST).minFilter(VK_FILTER_NEAREST)
                    .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                    .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE), null, p), "final depth sampler");
            sampler = p.get(0);
            int n = 2 * frames;          // each frame's two depths
            long[] made = new long[n];
            ubo = new long[n]; uboAlloc = new long[n]; uboPtr = new long[n];
            for (int s = 0; s < n; s++) {
                check(vkAllocateDescriptorSets(dev, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool).pSetLayouts(stack.longs(layout)), p), "final depth set");
                made[s] = p.get(0);
                long[] u = createBuffer(Vulkan.getAllocator(), UBO, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, true);
                ubo[s] = u[0]; uboAlloc[s] = u[1]; uboPtr[s] = u[2];
            }
            sets = made;
        }
    }

    /** front: water and the like count where their surface is, not what is behind them. */
    private static void depth(VkCommandBuffer cb, int frame, SwapChain swap, MemoryStack stack, boolean front) {
        try {
            int slot = 2 * frame + (front ? 1 : 0);
            if (sets == null) init();
            GBuffer g = PrimaryPass.gbuffer();
            VulkanImage depth = swap.getDepthAttachment();
            int w = swap.getWidth(), h = swap.getHeight();
            VkDevice dev = Vulkan.getVkDevice();
            long bytes = 4L * w * h;
            if (bufferBytes != bytes) {
                if (buffer != 0) {
                    Vulkan.waitIdle();
                    Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer, bufferAlloc);
                }
                long[] b = createBuffer(Vulkan.getAllocator(), bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT, false);
                buffer = b[0];
                bufferAlloc = b[1];
                bufferBytes = bytes;
            }
            boolean bits24 = depth.format == VK_FORMAT_D24_UNORM_S8_UINT || depth.format == VK_FORMAT_X8_D24_UNORM_PACK32;
            var u = MemoryUtil.memByteBuffer(uboPtr[slot], UBO);
            viewProj.get(0, u);
            invViewProj.get(64, u);
            u.putFloat(128, eye.x).putFloat(132, eye.y).putFloat(136, eye.z).putFloat(140, 0f).putFloat(144, jitterX).putFloat(148, jitterY).putFloat(152, 0f).putFloat(156, 0f)
                    .putInt(160, w).putInt(164, h).putInt(168, bits24 ? 1 : 0).putInt(172, front ? 1 : 0);
            Vma.vmaFlushAllocation(Vulkan.getAllocator(), uboAlloc[slot], 0, UBO);
            var writes = VkWriteDescriptorSet.calloc(6, stack);
            int[] from = {GBuffer.HIT_T, GBuffer.BEHIND_T, GBuffer.NORMAL, GBuffer.IDS};
            for (int i = 0; i < 4; i++) PrimaryPass.sampledGeneral(writes.get(i), sets[slot], i, g.view[from[i]], sampler, stack);
            PrimaryPass.buffer(writes.get(4), sets[slot], 4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, buffer, bytes, stack);
            PrimaryPass.buffer(writes.get(5), sets[slot], 5, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, ubo[slot], UBO, stack);
            vkUpdateDescriptorSets(dev, writes, null);

            var mem = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_READ_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, mem, null, null);
            vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(sets[slot]), null);
            vkCmdDispatch(cb, (w + 7) / 8, (h + 7) / 8, 1);
            mem.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_TRANSFER_READ_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, mem, null, null);
            PrimaryPass.depthBarrier(cb, depth, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT, VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, stack);
            var copy = VkBufferImageCopy.calloc(1, stack);
            copy.imageSubresource().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT).layerCount(1);
            copy.imageExtent().set(w, h, 1);
            vkCmdCopyBufferToImage(cb, buffer, depth.getId(), VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copy);
            PrimaryPass.depthBarrier(cb, depth, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT,
                    VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT, stack);
        } catch (Throwable t) {
            failed = true;   // particles and text are then drawn over everything the raster's depth lets through
            t.printStackTrace();
        }
    }

    static void shutdown() {
        VkDevice dev = Vulkan.getVkDevice();
        if (buffer != 0) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer, bufferAlloc);
        buffer = bufferBytes = 0;
        if (sets == null) return;
        for (int s = 0; s < ubo.length; s++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), ubo[s], uboAlloc[s]);
        vkDestroySampler(dev, sampler, null);
        vkDestroyDescriptorPool(dev, pool, null);
        vkDestroyPipeline(dev, pipeline, null);
        vkDestroyPipelineLayout(dev, pipelineLayout, null);
        vkDestroyDescriptorSetLayout(dev, layout, null);
        sets = null;
    }
}
