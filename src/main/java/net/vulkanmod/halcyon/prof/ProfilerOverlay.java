package net.vulkanmod.halcyon.prof;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.vulkanmod.halcyon.rt.*;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.pass.DefaultMainPass;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaBudget;
import org.lwjgl.vulkan.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The on-screen profiler (docs/profiler/overlay.md): a half-transparent panel at the top right, one page per category, switched with
 * two rebindable keys (Page Up / Page Down). It is drawn after the ray traced picture has been copied over the frame, so it shows in
 * every view. Timings are means of the last 120 frames, measured against a budget where one exists.
 */
public final class ProfilerOverlay {
    /** Milliseconds. Frame: the project's working target and hard limit. The per-part values split the working target. */
    private static final double FRAME = 8.3, FRAME_HARD = 16.6, NONE = 0;

    private static final String[] PAGES = {"Frame", "GPU raster and builds", "GPU ray tracing", "CPU", "Scene", "Memory"};

    private static final KeyMapping PREVIOUS = key("previous", GLFW.GLFW_KEY_PAGE_UP), NEXT = key("next", GLFW.GLFW_KEY_PAGE_DOWN);
    private static int page = Math.floorMod(Integer.getInteger("halcyon.profilerPage", 0), PAGES.length);

    private record Line(String name, String value, String budget, int colour) {}

    private static List<Line> lines = List.of();
    private static long lastFrame, lastText;
    private static int textPage = -1;

    private ProfilerOverlay() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.halcyon.profiler." + name, InputConstants.Type.KEYSYM, code, "key.categories.halcyon");
    }

    public static void init() {
        KeyBindingHelper.registerKeyBinding(PREVIOUS);
        KeyBindingHelper.registerKeyBinding(NEXT);
    }

    /** Once per frame, after the main render pass and the ray tracing: the keys, the frame time, and the panel. */
    public static void draw(DefaultMainPass pass) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (Prof.on && lastFrame != 0) Prof.add("frame", (now - lastFrame) * 1e-6);
        lastFrame = now;
        while (PREVIOUS.consumeClick()) page = Math.floorMod(page - 1, PAGES.length);
        while (NEXT.consumeClick()) page = Math.floorMod(page + 1, PAGES.length);
        if (!Prof.on || mc.level == null || mc.options.hideGui) return;
        if (now - lastText > 250_000_000L || textPage != page) {   // four times a second: readable, and cheap
            lastText = now;
            textPage = page;
            lines = page(page);
        }
        render(mc, pass);
    }

    private static void render(Minecraft mc, DefaultMainPass pass) {
        VkCommandBuffer cb = Renderer.getCommandBuffer();
        SwapChain swap = Renderer.getInstance().getSwapChain();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            swap.getColorAttachment().transitionImageLayout(stack, cb, VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            pass.rebindMainTarget();
            VK10.vkCmdSetViewport(cb, 0, swap.viewport(stack));
            VK10.vkCmdSetScissor(cb, 0, swap.scissor(stack));
        }
        Window w = mc.getWindow();
        float guiScale = (float) w.getGuiScale();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w.getWidth() / guiScale, w.getHeight() / guiScale, 0, 1000f, 21000f),
                VertexSorting.ORTHOGRAPHIC_Z);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        modelView.translate(0f, 0f, -11000f);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);   // depth: the world's would hide the text
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        panel(g, mc.font, w);
        g.flush();
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        Renderer.getInstance().endRenderPass(cb);
    }

    private static void panel(GuiGraphics g, Font font, Window w) {
        // whole pixels per font pixel by window height (2 at 1440p), whatever the interface scale is
        int scale = Math.max(1, Math.round(w.getHeight() / 720f));
        float s = scale / (float) w.getGuiScale();
        String title = "Halcyon: " + PAGES[page] + " (" + (page + 1) + "/" + PAGES.length + ")";
        String hint = PREVIOUS.getTranslatedKeyMessage().getString() + " / " + NEXT.getTranslatedKeyMessage().getString();
        int names = 0, values = 0, budgets = 0;
        for (Line l : lines) {
            names = Math.max(names, font.width(l.name));
            values = Math.max(values, font.width(l.value));
            budgets = Math.max(budgets, font.width(l.budget));
        }
        int width = Math.max(Math.max(font.width(title), font.width(hint)), names + 12 + values + (budgets > 0 ? 8 + budgets : 0)) + 8;
        int height = 10 * (lines.size() + 2) + 8;
        int right = w.getWidth() / scale - 4, left = right - width, top = 4;
        g.pose().pushPose();
        g.pose().scale(s, s, 1f);
        g.fill(left, top, right, top + height, 0x80000000);
        int x = left + 4, y = top + 4;
        g.drawString(font, title, x, y, 0xFFFFFFFF, false);
        g.drawString(font, hint, x, y + 10, 0xFF9A9A9A, false);
        y += 20;
        int valueRight = right - 4 - (budgets > 0 ? budgets + 8 : 0);
        for (Line l : lines) {
            g.drawString(font, l.name, x, y, 0xFFD0D0D0, false);
            g.drawString(font, l.value, valueRight - font.width(l.value), y, l.colour, false);
            g.drawString(font, l.budget, right - 4 - font.width(l.budget), y, 0xFF9A9A9A, false);
            y += 10;
        }
        g.pose().popPose();
    }

    // ---- the pages

    private static List<Line> page(int p) {
        List<Line> l = new ArrayList<>();
        switch (p) {
            case 0 -> {
                double f = Prof.avg("frame");
                timing(l, "Frame time", f, FRAME);
                timing(l, "1% low", Prof.low1("frame"), FRAME_HARD);
                text(l, "Frames per second", Double.isNaN(f) || f <= 0 ? "-" : String.format(Locale.ROOT, "%.0f", 1000 / f));
                timing(l, "GPU, all passes", sum("gpu.raster", "gpu.entityAs", "gpu.tlas", "gpu.primary", "gpu.sky", "gpu.shade", "gpu.denoise", "gpu.post"), FRAME);
                timing(l, "CPU, renderer work", sum("cpu.scheduler", "cpu.entities", "cpu.tlas", "cpu.passes"), 2.0);
            }
            case 1 -> {
                timing(l, "Chunk structures", Prof.avg("gpu.accel"), 0.3);
                timing(l, "Foliage sway", Prof.avg("gpu.sway"), 0.25);
                timing(l, "Sky", Prof.avg("gpu.skyRaster"), 0.1);
                timing(l, "Terrain", Prof.avg("gpu.terrain"), 0.8);
                timing(l, "Entities", Prof.avg("gpu.entities"), 0.3);
                timing(l, "Water, particles, weather", Prof.avg("gpu.translucent+particles+weather"), 0.3);
                timing(l, "Interface and other", Prof.avg("gpu.rest"), 0.2);
                timing(l, "Total", Prof.avg("gpu.raster"), 2.25);
            }
            case 2 -> {
                timing(l, "Entity structures", Prof.avg("gpu.entityAs"), 0.15);
                timing(l, "Top level", Prof.avg("gpu.tlas"), 0.15);
                timing(l, "Primary rays", Prof.avg("gpu.primary"), 0.8);
                timing(l, "Sky tables", Prof.avg("gpu.sky"), 0.1);
                timing(l, "Shading and bounces", Prof.avg("gpu.shade"), 4.2);
                timing(l, "Exposure and upscale", Prof.avg("gpu.post"), 0.5);
                timing(l, "Total", sum("gpu.entityAs", "gpu.tlas", "gpu.primary", "gpu.sky", "gpu.shade", "gpu.denoise", "gpu.post"), 5.9);
            }
            case 3 -> {
                timing(l, "Chunk structure scheduler", Prof.avg("cpu.scheduler"), 0.8);
                timing(l, "Entity capture", Prof.avg("cpu.entities"), 0.4);
                timing(l, "Top level", Prof.avg("cpu.tlas"), 0.4);
                timing(l, "Ray pass recording", Prof.avg("cpu.passes"), 0.4);
            }
            case 4 -> scene(l);
            default -> memory(l);
        }
        return l;
    }

    private static double sum(String... keys) {
        double t = 0;
        boolean any = false;
        for (String k : keys) {
            double v = Prof.avg(k);
            if (Double.isNaN(v)) continue;
            t += v;
            any = true;
        }
        return any ? t : Double.NaN;
    }

    private static void timing(List<Line> l, String name, double ms, double budget) {
        String value = Double.isNaN(ms) ? "-" : String.format(Locale.ROOT, "%.2f ms", ms);
        int colour = Double.isNaN(ms) || budget == NONE ? 0xFFFFFFFF : ms <= 0.8 * budget ? 0xFF55FF55 : ms <= budget ? 0xFFFFFF55 : 0xFFFF5555;
        l.add(new Line(name, value, budget == NONE ? "" : String.format(Locale.ROOT, "/ %.2f", budget), colour));
    }

    private static void text(List<Line> l, String name, String value) { l.add(new Line(name, value, "", 0xFFFFFFFF)); }

    private static void scene(List<Line> l) {
        var g = PrimaryPass.gbuffer();
        Window w = Minecraft.getInstance().getWindow();
        text(l, "Window", w.getWidth() + " x " + w.getHeight());
        text(l, "Ray size", g == null ? "-" : g.width + " x " + g.height);
        text(l, "Upscaler", UpscalePass.kind.label + ", " + UpscalePass.quality.label);
        text(l, "View", PrimaryPass.VIEWS[PrimaryPass.debugView]);
        text(l, "Bounces", Integer.toString(PrimaryPass.bounces()));
        SceneAccel scene = AccelFrame.scene();
        text(l, "Instances", scene == null ? "-" : Integer.toString(scene.liveCount()));
        AccelScheduler sch = AccelFrame.scheduler();
        if (sch != null) {
            Map<String, Object> sway = sch.swayReport();
            text(l, "Sway distance", Integer.toString(Math.round(SwayClock.radius())));
            text(l, "Wind in plants", SwayClock.wind());
            text(l, "Waves", net.vulkanmod.halcyon.rt.PrimaryPass.waves());
            text(l, "Swaying structures", String.valueOf(sway.get("structures")));
            text(l, "Swaying triangles", String.valueOf(sway.get("triangles")));
        }
        text(l, "Lights in the tree", LightList.used() + " (" + LightList.entries() * 16 / 1024 + " KB)");
    }

    private static void memory(List<Line> l) {
        AccelScheduler sch = AccelFrame.scheduler();
        SceneAccel scene = AccelFrame.scene();
        if (sch != null) {
            mb(l, "Chunk structures", sch.compactedBytes() + sch.uncompactedBytes());
            mb(l, "Build scratch", sch.scratchTotalBytes());
            text(l, "Sway copies", sch.swayReport().get("MB") + " MB");
        }
        if (scene != null) mb(l, "Top level", scene.ringBytes());
        if (AccelFrame.ENABLED) mb(l, "Entity structures", EntityCapture.get().bytes());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
            var properties = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget.address());
            VK11.vkGetPhysicalDeviceMemoryProperties2(DeviceManager.physicalDevice, properties);
            var heaps = VmaBudget.calloc(VK10.VK_MAX_MEMORY_HEAPS, stack);
            Vma.vmaGetHeapBudgets(Vulkan.getAllocator(), heaps);
            long ours = 0, used = 0, limit = 0;
            var memory = properties.memoryProperties();
            for (int i = 0; i < memory.memoryHeapCount(); i++) {
                if ((memory.memoryHeaps(i).flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) == 0) continue;
                ours += heaps.get(i).statistics().blockBytes();
                used += budget.heapUsage(i);
                limit += budget.heapBudget(i);
            }
            mb(l, "Video memory, allocator", ours);
            if (used > 0) l.add(new Line("Video memory, process", (used >> 20) + " MB", "/ " + (limit >> 20),
                    used <= 0.8 * limit ? 0xFF55FF55 : used <= limit ? 0xFFFFFF55 : 0xFFFF5555));
        }
        Runtime r = Runtime.getRuntime();
        l.add(new Line("Java heap", ((r.totalMemory() - r.freeMemory()) >> 20) + " MB", "/ " + (r.maxMemory() >> 20), 0xFFFFFFFF));
    }

    private static void mb(List<Line> l, String name, long bytes) { text(l, name, String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)); }
}
