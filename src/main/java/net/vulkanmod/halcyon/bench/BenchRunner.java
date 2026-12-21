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
 * Runs one scene unattended: open world, set up, wait for chunks, warm up, record, write JSON, quit.
 * Active only with -Dhalcyon.bench.scene=file (result: -Dhalcyon.bench.out=file). docs/profiler.
 */
public final class BenchRunner {
    private enum State { TITLE, JOINING, SETTLING, WARMUP, RECORD, DONE }

    private static final String SCENE_FILE = System.getProperty("halcyon.bench.scene");
    private static final long SETTLE_NS = 8_000_000_000L, SETTLE_TIMEOUT_NS = 600_000_000_000L;

    /** "I know what I'm doing!" (existing world) and "Proceed" / "Yes" (new world). */
    private static final Set<String> CONFIRM_KEYS = Set.of("selectWorld.backupJoinSkipButton", "gui.proceed", "gui.yes");

    private static Scene scene;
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
        try {
            scene = Scene.load(Path.of(SCENE_FILE));
        } catch (Exception e) {
            fail("cannot load the scene: " + e.getMessage());
            return;
        }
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

    /** Once per frame, at the top of Minecraft.runTick. */
    public static void frame() {
        if (!active() || scene == null || state == State.DONE) return;
        long now = System.nanoTime();
        double ms = (now - lastFrame) * 1e-6;
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();

        if (state == State.JOINING) {
            confirmWarnings(mc);
            if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.screen == null) setUp(mc);
        } else if (state == State.SETTLING) {
            settle(mc, now);
        } else if (state == State.WARMUP) {
            if (now - stateStart >= scene.warmupSeconds * 1_000_000_000L && Screenshots.frame(mc, scene)) {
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
            double t = (now - stateStart) / (scene.recordSeconds * 1e9);
            if (scene.pathTo != null) fly(mc, Math.min(t, 1));
            EditProbe.frame(mc, scene, now);
            MemoryProbe.frame(scene, now);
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
        if (!"off".equals(scene.debugView)) net.vulkanmod.halcyon.rt.PrimaryPass.debugView =
                net.vulkanmod.halcyon.rt.PrimaryPass.parseView(scene.debugView);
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
        enter(State.SETTLING);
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
        cpu.clear();
        net.vulkanmod.halcyon.rt.AccelFrame.resetStats();
        GpuTimers.startRecording();
        enter(State.RECORD);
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
            BenchReport.write(scene, frames, GpuTimers.stopRecording(), cpu, settleTimedOut,
                    settleSeconds);
        } catch (Exception e) {
            Initializer.LOGGER.error("Bench: cannot write the result", e);
        }
        mc.stop();
    }

    private static void run(Minecraft mc, String command) {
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
