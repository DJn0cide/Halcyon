package net.vulkanmod.halcyon.bench;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.vulkanmod.halcyon.rt.SwayClock;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Photographs a scene's "views" once warm-up is over, for the few steps whose change has to be judged by eye
 * (rules: screenshots only for visual changes). Off unless -Dhalcyon.bench.shots=<path prefix> is given; the file
 * is <prefix>_<scene>_<view>.png, to be renamed per debug naming (scene_view_time_weather_before|after).
 */
final class Screenshots {
    private static final String PREFIX = System.getProperty("halcyon.bench.shots");
    private static final int SETTLE_FRAMES = 30;
    /** Samples (frames at 1 per pixel) of a reference picture; 0 keeps the scene's own shotFrames. */
    private static final int SAMPLES = Integer.getInteger("halcyon.bench.samples", 0);
    private static int view, wait, taken;
    private static final java.util.Map<net.minecraft.world.entity.Entity, net.minecraft.world.phys.Vec3> MOBS = new java.util.HashMap<>();

    private Screenshots() {}

    /** Block changes seen when the scene's commands were run (-1: not waiting), and frames waited: a server tick takes 0-50 ms to answer. */
    private static int changesBefore = -1, held;

    static void reset() { view = wait = taken = 0; changesBefore = -1; MOBS.clear(); }

    /** Call once per frame during warm-up; true when there is nothing (more) to photograph. */
    static boolean frame(Minecraft mc, Scene scene) {
        if (PREFIX == null || view >= scene.views.size()) return true;
        var v = scene.views.get(view);
        if ("halcyon".equals(scene.screen) && mc.screen == null)
            mc.setScreen(new net.vulkanmod.config.gui.VOptionScreen(net.minecraft.network.chat.Component.literal("Halcyon"), null,
                    net.vulkanmod.halcyon.ui.HalcyonPages::pages));
        int only = "halcyon-post".equals(scene.screen) ? 1 : "halcyon-world".equals(scene.screen) ? 2 : "halcyon-far".equals(scene.screen) ? 3 : "halcyon-sky".equals(scene.screen) ? 4 : "halcyon-water".equals(scene.screen) ? 5 : "halcyon-performance".equals(scene.screen) ? 6 : "halcyon-debug".equals(scene.screen) ? 7 : -1;
        if (only >= 0 && mc.screen == null)   // only that page: the screen always opens on its first one
            mc.setScreen(new net.vulkanmod.config.gui.VOptionScreen(net.minecraft.network.chat.Component.literal("Halcyon"), null,
                    () -> net.vulkanmod.halcyon.ui.HalcyonPages.pages().subList(only, only + 1)));
        if ("video".equals(scene.screen) && mc.screen == null)
            mc.setScreen(new net.vulkanmod.config.gui.VOptionScreen(net.minecraft.network.chat.Component.literal("Video Setting"), null));
        if (wait == 0 || scene.shotYawPerFrame == 0 && scene.shotMovePerFrame == null) {   // every frame: a nudge of the mouse turned the camera in two runs
            mc.player.setYRot(v.yaw());
            mc.player.setXRot(v.pitch());
            mc.player.yRotO = v.yaw();
            mc.player.xRotO = v.pitch();
        }
        if (wait == 0) {
            if (SceneSettings.alive && taken == 0) BenchRunner.run(mc, "tick unfreeze");
            net.vulkanmod.halcyon.rt.PrimaryPass.resetAccumulation();
        }
        if ((SceneSettings.still ? wait == 0 : wait > 0) && (scene.shotYawPerFrame != 0 || scene.shotMovePerFrame != null)) {   // moving-camera shot (4.5b): pose = start + frame * rate, no interpolation
            double[] m = scene.shotMovePerFrame == null ? new double[3] : scene.shotMovePerFrame;
            int at = SceneSettings.moving ? wait + taken * SceneSettings.gap : SceneSettings.still || taken > 0 ? scene.shotFrames - 2 : wait;   // the photograph shows the frame before the one it is taken in; a burst shows how the picture settles after the stop
            mc.player.moveTo(scene.position[0] + m[0] * at, scene.position[1] + m[1] * at, scene.position[2] + m[2] * at,
                    (float) (v.yaw() + scene.shotYawPerFrame * at), v.pitch());
            mc.player.setDeltaMovement(0, 0, 0);
        }
        if (scene.shotMobMovePerFrame != null) moveMobs(mc, scene.shotMobMovePerFrame, SceneSettings.still ? scene.shotFrames - 2 : wait);
        net.vulkanmod.halcyon.rt.ExposurePass.snapFrames = 2;
        int frames = Math.max(SETTLE_FRAMES, SAMPLES == 0 ? scene.shotFrames : net.vulkanmod.halcyon.rt.PrimaryPass.referenceView() ? SAMPLES
                : scene.shotYawPerFrame != 0 || scene.shotMovePerFrame != null || scene.shotMobMovePerFrame != null ? scene.shotFrames : Math.min(scene.shotFrames, 120));
        if (SceneSettings.wind) SwayClock.windFrame = wait - (frames - 2);   // as the poses above: the photograph shows the frame before
        if (changesBefore >= 0) {   // "late" counts from the frame the client sees the change
            if (net.vulkanmod.halcyon.rt.OffViewMeshing.changes + net.vulkanmod.halcyon.rt.PrimaryPass.sunJumps() == changesBefore && ++held < 600) return false;
            changesBefore = -1;
        } else if (wait == (SceneSettings.late > 0 ? Math.max(0, frames - 1 - SceneSettings.late) : 0)) {
            scene.shotCommands.forEach(c -> BenchRunner.run(mc, c));
            if (SceneSettings.late > 0 && !scene.shotCommands.isEmpty()) {
                changesBefore = net.vulkanmod.halcyon.rt.OffViewMeshing.changes + net.vulkanmod.halcyon.rt.PrimaryPass.sunJumps();
                held = 0;
                return false;
            }
        }
        if (++wait < frames) return false;
        // the reference restarts when a chunk changes: wait for that many frames in one piece (but not for ever)
        if (net.vulkanmod.halcyon.rt.PrimaryPass.referenceView() && net.vulkanmod.halcyon.rt.PrimaryPass.referenceFrames() < frames
                && wait < 5 * frames) return false;
        try {
            Path file = Path.of(PREFIX + "_" + scene.name + "_" + v.name() + (taken == 0 ? "" : "~" + taken) + ".png");
            Files.createDirectories(file.getParent());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                if (SceneSettings.gap > 1) {   // many in a row: a quarter of the size, or writing them would hold the game up for longer than it runs
                    try (var small = new com.mojang.blaze3d.platform.NativeImage(image.getWidth() / 4, image.getHeight() / 4, false)) {
                        image.resizeSubRectTo(0, 0, small.getWidth() * 4, small.getHeight() * 4, small);
                        small.writeToFile(file);
                    }
                } else image.writeToFile(file);
            }
        } catch (Exception e) {
            LogUtils.getLogger().error("Bench: screenshot failed", e);
        }
        if (++taken < SceneSettings.burst) {
            wait = frames - SceneSettings.gap;
            return false;
        }
        if (SceneSettings.alive) BenchRunner.run(mc, "tick freeze");
        taken = 0;
        view++;
        wait = 0;
        return view >= scene.views.size();
    }

    /** Puts every mob at its first position + frame * rate; ticks are frozen, so nothing else moves them. */
    private static void moveMobs(Minecraft mc, double[] m, int at) {
        if (MOBS.isEmpty()) for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.Mob) MOBS.put(e, e.position());
        MOBS.forEach((e, p) -> {
            e.setPos(p.x + m[0] * at, p.y + m[1] * at, p.z + m[2] * at);
            e.setOldPosAndRot();
        });
    }
}
