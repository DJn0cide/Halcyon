package net.vulkanmod.halcyon.bench;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.prof.FrameStats;
import net.vulkanmod.halcyon.prof.GpuTimers;
import net.vulkanmod.halcyon.rt.OffViewMeshing;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.profiling.Profiler;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Runs scenes unattended in one game instance: open the world, then per scene set up, wait for chunks, warm up, record, write JSON;
 * quit after the last. Active only with -Dhalcyon.bench.scene=file[,file...] (result: -Dhalcyon.bench.out=file, or a folder for
 * one <scene name>.json each). All scenes of a launch use the first one's world. docs/profiler.
 */
public final class BenchRunner {
    private enum State { TITLE, JOINING, SETTLING, WARMUP, RECORD, DONE }

    private static final String SCENE_FILE = System.getProperty("halcyon.bench.scene");
    // Waits end on readiness, not on the clock: SETTLE_NS without a new or re-meshed chunk, then WARMUP_NS and everything meshed.
    private static final long SETTLE_NS = Long.getLong("halcyon.bench.settleMs", 2000) * 1_000_000L, SETTLE_TIMEOUT_NS = 600_000_000_000L;
    private static final long WARMUP_NS = Long.getLong("halcyon.bench.warmupMs", 1500) * 1_000_000L;
    /** Caps of a scene's recordSeconds in seconds (0: none): still scenes, and flights or memory logs. */
    private static final int RECORD_CAP = Integer.getInteger("halcyon.bench.record", 0), FLIGHT_CAP = Integer.getInteger("halcyon.bench.flight", 0);
    private static int recordSeconds;
    private static final int READY_FRAMES = 30;
    private static int readyFrames;

    /** "I know what I'm doing!" (existing world) and "Proceed" / "Yes" (new world). */
    private static final Set<String> CONFIRM_KEYS = Set.of("selectWorld.backupJoinSkipButton", "gui.proceed", "gui.yes");

    private static Scene scene;
    private static int index;
    private static int startView = -1;
    private static State state = State.TITLE;
    private static long stateStart, lastFrame, stableSince;
    private static int lastSections, lastChunks;
    private static boolean settleTimedOut;
    private static double settleSeconds;
    private static final FrameStats frames = new FrameStats();
    private static final Map<String, FrameStats> cpu = new LinkedHashMap<>();
    /** Server-thread round trip: a long one means it is still generating chunks (or stuck in a command). */
    private static volatile long pingSent, pingNanos;
    private static volatile boolean pingPending;

    public static boolean active() {
        return SCENE_FILE != null;
    }

    /** From the title screen. */
    public static void openWorld(Screen title) {
        if (!active() || state != State.TITLE) return;
        if (!load(0)) return;
        enter(State.JOINING);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.getLevelSource().levelExists(scene.world)) {
                mc.createWorldOpenFlows().openWorld(scene.world, () -> fail("the world did not open"));
                return;
            }
            LevelSettings settings = new LevelSettings(scene.world, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(scene.world, settings,
                    new WorldOptions(scene.seed, true, false),
                    reg -> reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(ResourceKey.create(
                            Registries.WORLD_PRESET, ResourceLocation.parse(scene.preset))).value()
                            .createWorldDimensions(), title);
        });
    }

    private static boolean load(int i) {
        try {
            index = i;
            scene = Scene.load(Path.of(SCENE_FILE.split(",")[i]));
            return true;
        } catch (Exception e) {
            fail("cannot load the scene: " + e.getMessage());
            return false;
        }
    }

    /** The next scene of the list in the same world, everything a scene left behind put back. */
    private static void next(Minecraft mc) {
        String world = scene.world;
        if (!load(index + 1)) return;
        if (!scene.world.equals(world)) {
            fail("scene " + scene.name + " wants the world " + scene.world + ": give it a launch of its own");
            return;
        }
        mc.setScreen(null);
        Screenshots.reset();
        LiveAccelProbe.reset();
        EditProbe.reset();
        MemoryProbe.reset();
        swaySpike = accel = null;
        settleTimedOut = false;
        run(mc, "tick unfreeze");
        run(mc, "kill @e[type=!player]");
        setUp(mc);
    }

    private static final long JOIN_NS = 240_000_000_000L;
    private static long joinStart, asked;

    /** Once per frame, at the top of Minecraft.runTick. */
    public static void frame() {
        if (!active() || scene == null || state == State.DONE) return;
        long now = System.nanoTime();
        double ms = (now - lastFrame) * 1e-6;
        lastFrame = now;
        if (net.vulkanmod.vulkan.Renderer.skipRendering) { stateStart += (long) (ms * 1e6); return; }   // minimised: nothing is drawn, so nothing to measure or photograph
        Minecraft mc = Minecraft.getInstance();

        if (state == State.JOINING) {
            confirmWarnings(mc);
            if (joinStart == 0) joinStart = now;
            if (now - joinStart > JOIN_NS) { fail("never got into the world, screen: " + mc.screen); return; }
            if (mc.player != null && mc.player.isDeadOrDying()) { if (now - asked > 1_000_000_000L) { asked = now; mc.player.respawn(); } return; }      // saved dead by an earlier test: the death screen waits for ever
            if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.screen == null) setUp(mc);
        } else if (state == State.SETTLING) {
            settle(mc, now);
        } else if (state == State.WARMUP) {
            if (now - stateStart >= Math.min(scene.warmupSeconds * 1_000_000_000L, WARMUP_NS) && ready(mc, now) && Screenshots.frame(mc, scene)) {
                if (net.vulkanmod.halcyon.rt.AccelFrame.ENABLED) {
                    if (!LiveAccelProbe.poll()) return;   // keeps rendering until the scheduler is idle and probed
                    swaySpike = net.vulkanmod.halcyon.rt.SwaySpike.run();
                } else {
                    accel = AccelSpike.run();
                }
                startRecording();
            }
        } else if (state == State.RECORD) {
            frames.add(ms);
            // Upstream's CPU profiler keeps a 200-frame average: take it every 200 frames.
            if (frames.count() % 200 == 0) sampleCpu();
            double t = (now - stateStart) / (recordSeconds * 1e9);
            if (scene.pathTo != null) fly(mc, Math.min(t, 1));
            remesh();
            EditProbe.frame(mc, scene, now);
            MemoryProbe.frame(scene, now);
            if (frames.count() == 60) net.vulkanmod.halcyon.rt.FrameGenDump.ask(scene.name);
            if (t >= 1) finish(mc);
        }
    }

    /** Our worlds use a custom preset, so the game asks "experimental settings, are you sure?": answer it. */
    private static void confirmWarnings(Minecraft mc) {
        if (mc.screen == null) return;
        for (var child : mc.screen.children()) {
            if (child instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t
                    && CONFIRM_KEYS.contains(t.getKey())) {
                Initializer.LOGGER.info("Bench: confirming \"{}\"", b.getMessage().getString());
                b.onPress();
                return;
            }
        }
    }

    private static void setUp(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);   // 260 = unlimited
        mc.options.renderDistance().set(scene.renderDistance);
        mc.options.hideGui = scene.hideGui;
        if (startView < 0) startView = net.vulkanmod.halcyon.rt.PrimaryPass.debugView;
        net.vulkanmod.halcyon.rt.PrimaryPass.debugView =
                "off".equals(scene.debugView) ? startView : net.vulkanmod.halcyon.rt.PrimaryPass.parseView(scene.debugView);
        SceneSettings.apply(scene.settings);
        net.vulkanmod.halcyon.rt.PrimaryPass.resetAccumulation();
        net.vulkanmod.halcyon.rt.PrimaryPass.setCamera(scene.rtCamera);
        // clouds draw into the raster depth buffer but are not in the ray tracing scene: leave them out of depth comparisons
        if (net.vulkanmod.halcyon.rt.PrimaryPass.enabled()) mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.getWindow().updateVsync(false);

        run(mc, "gamerule doDaylightCycle false");
        run(mc, "gamerule doWeatherCycle false");
        run(mc, "gamerule doMobSpawning false");
        run(mc, "weather clear");
        run(mc, "time set " + scene.time);
        run(mc, "gamemode spectator @a");
        double[] p = scene.position;
        run(mc, "tp @a " + p[0] + " " + p[1] + " " + p[2] + " " + p[3] + " " + p[4]);
        scene.commands.forEach(c -> run(mc, c));
        stableSince = System.nanoTime();
        OffViewMeshing.boost = 8;
        readyFrames = 0;
        enter(State.SETTLING);
    }

    /**
     * Everything meshed and in the ray tracing structures for READY_FRAMES in a row: a picture taken earlier can still show blocks
     * the previous scene removed. Latched once true (and given up on after a minute, so a busy scene cannot hang the run).
     */
    private static boolean ready(Minecraft mc, long now) {
        if (readyFrames >= READY_FRAMES || now - stateStart > 60_000_000_000L) return true;
        boolean idle = mc.levelRenderer.hasRenderedAllSections() && OffViewMeshing.settled();
        if (net.vulkanmod.halcyon.rt.AccelFrame.ENABLED) {
            var scheduler = net.vulkanmod.halcyon.rt.AccelFrame.scheduler();
            var structures = net.vulkanmod.halcyon.rt.AccelFrame.scene();
            idle &= scheduler != null && structures != null && scheduler.idle() && structures.liveReady() && net.vulkanmod.halcyon.rt.PrimaryPass.farSettled();
        }
        readyFrames = idle ? readyFrames + 1 : 0;
        return readyFrames >= READY_FRAMES;
    }

    /** Wait until no chunk has arrived or been re-meshed for a few seconds. */
    private static void settle(Minecraft mc, long now) {
        int sections = WorldRenderer.getInstance().getVisibleSectionsCount();
        int chunks = mc.level.getChunkSource().getLoadedChunksCount();
        ping(mc, now);
        // "Nothing changes" alone is not enough: nothing changes either while the server is busy.
        boolean serverBusy = pingNanos > 200_000_000L || (pingPending && now - pingSent > 200_000_000L);
        boolean idle = !serverBusy && sections == lastSections && chunks == lastChunks
                && chunks >= 3 * scene.renderDistance * scene.renderDistance
                && mc.levelRenderer.hasRenderedAllSections() && OffViewMeshing.settled();
        lastSections = sections;
        lastChunks = chunks;
        if (!idle) stableSince = now;
        settleTimedOut = now - stateStart > SETTLE_TIMEOUT_NS;
        if (now - stableSince >= SETTLE_NS || settleTimedOut) {
            settleSeconds = (now - stateStart) * 1e-9;
            scene.rig.forEach(c -> run(mc, c));
            if (scene.thenRenderDistance > 0) mc.options.renderDistance().set(scene.thenRenderDistance);
            run(mc, "tick freeze");
            GpuTimers.enable();
            Profiler.setActive(true);
            enter(State.WARMUP);
        }
    }

    private static void ping(Minecraft mc, long now) {
        if (pingPending) return;
        pingPending = true;
        pingSent = now;
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            pingNanos = System.nanoTime() - pingSent;
            pingPending = false;
        });
    }

    private static void sampleCpu() {
        for (Profiler.Result r : Profiler.getMainProfiler().getProfilerResults().getPartialResults())
            cpu.computeIfAbsent(r.name, x -> new FrameStats()).add(r.value);
    }

    static java.util.Map<String, Object> swaySpike;
    /** G0 result (-PhalcyonAccelSpike), written into the JSON by BenchReport. */
    static java.util.Map<String, Object> accel;

    private static void startRecording() {
        OffViewMeshing.boost = 1;
        int cap = scene.pathTo != null || scene.memoryLog ? FLIGHT_CAP : scene.edits.isEmpty() ? RECORD_CAP : 0;
        recordSeconds = cap > 0 ? Math.min(cap, scene.recordSeconds) : scene.recordSeconds;
        cpu.clear();
        frames.clear();
        net.vulkanmod.halcyon.rt.AccelFrame.resetStats();
        GpuTimers.startRecording();
        net.vulkanmod.halcyon.rt.FrameGen.report();   // counts from here
        enter(State.RECORD);
    }

    private static int remeshCursor;
    private static void remesh() {
        if (scene.remeshPerFrame > 0 && frames.count() % 40 == 0) try { Thread.sleep(60); } catch (InterruptedException ignored) { }   // a hitch: finished meshes pile up and all arrive in one frame
        var sections = WorldRenderer.getInstance().getSectionGrid().sections;
        for (int done = 0, looked = 0; done < scene.remeshPerFrame && looked < sections.length; looked++) {
            remeshCursor = (remeshCursor + 7919) % sections.length;   // a prime step: neighbours in time are far apart in space
            var s = sections[remeshCursor];
            if (!s.isCompiled() || s.isCompletelyEmpty()) continue;
            s.setDirty(false);
            done++;
        }
    }

    private static void fly(Minecraft mc, double t) {
        double[] a = scene.position, b = scene.pathTo;
        mc.player.setPos(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t);
        mc.player.setDeltaMovement(0, 0, 0);
    }

    private static void finish(Minecraft mc) {
        enter(State.DONE);
        EditProbe.restore(mc);
        var server = mc.getSingleplayerServer();
        for (String c : scene.cleanup) {
            server.submit(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c)).join();
        }
        try {
            net.vulkanmod.halcyon.rt.FrameGenDump.save();
            BenchReport.write(scene, frames, GpuTimers.stopRecording(), cpu, settleTimedOut,
                    settleSeconds);
        } catch (Exception e) {
            Initializer.LOGGER.error("Bench: cannot write the result", e);
        }
        if (index + 1 < SCENE_FILE.split(",").length) next(mc);
        else mc.stop();
    }

    static void run(Minecraft mc, String command) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private static void enter(State next) {
        state = next;
        stateStart = System.nanoTime();
        Initializer.LOGGER.info("Bench: {}", next);
    }

    private static void fail(String why) {
        Initializer.LOGGER.error("Bench failed: {}", why);
        state = State.DONE;
        Minecraft.getInstance().stop();
    }
}
