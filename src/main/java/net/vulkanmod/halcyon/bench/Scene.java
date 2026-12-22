package net.vulkanmod.halcyon.bench;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** One saved test scene (bench/scenes/*.json). Fields: docs/profiler. */
public final class Scene {
    public String name;
    public String world = "halcyon-bench";
    public String preset = "geoforge:planet";
    public long seed = 20261217L;
    public int time = 6000;
    public int renderDistance = 12;
    /** x, y, z, yaw, pitch */
    public double[] position;
    /** Optional camera path: fly from position to this x, y, z while recording. */
    public double[] pathTo;
    /** Chat commands run after the teleport. */
    public List<String> commands = List.of();
    /** Chat commands run once the world has loaded and settled (a test rig built in loaded chunks), before warm-up. */
    public List<String> rig = List.of();
    /** Chat commands run after recording, to put the world back (e.g. fill ... air for a built test rig). */
    public List<String> cleanup = List.of();
    /** Block offsets from the camera, toggled in turn while recording (EditProbe). */
    public List<int[]> edits = List.of();
    public double editSeconds = 1;
    /** Render distance set once the world has settled (0: not changed): the game throws all its sections away and starts again. */
    public int thenRenderDistance;
    /** Sections meshed again per frame while recording, picked evenly over the grid: as when a new world streams in and light keeps changing (with a 60 ms hitch every 40 frames). */
    public int remeshPerFrame;
    /** Extra camera views to photograph before recording (only with -Dhalcyon.bench.shots=<file prefix>). */
    public List<View> views = List.of();
    /** Frames to wait after turning to a view before photographing it (at least 30); the reference view needs hundreds. */
    public int shotFrames = 30;
    /** Chat commands run while the shot settles, SceneSettings "late" frames before the photograph (at its start without it): a lamp placed or broken. */
    public List<String> shotCommands = List.of();
    /** Camera motion while the shot settles (deterministic per frame, so every run photographs the same pose): yaw degrees and block offset per frame. */
    public double shotYawPerFrame;
    public double[] shotMovePerFrame;
    /** Motion of every mob while the shot settles, blocks per frame (set on the client, so every run photographs the same pose). */
    public double[] shotMobMovePerFrame;
    public record View(String name, float yaw, float pitch) {}
    /** Sample memory once a second while recording (MemoryProbe). */
    public boolean memoryLog;
    /** Hide the HUD (default). Vanilla draws the held item only with the HUD shown, so the entities scene turns this off. */
    public boolean hideGui = true;
    /** Primary pass debug view for the run (PrimaryPass.VIEWS names) and an optional camera for it: x, y, z, yaw, pitch. */
    public String debugView = "off";
    /** "halcyon" / "video": the Halcyon settings screen / VulkanMod's video settings is opened over the world before the photograph. */
    public String screen;
    public double[] rtCamera;
    public int warmupSeconds = 10;
    public int recordSeconds = 20;
    /** Runtime settings for this scene only (SceneSettings). */
    public java.util.Map<String, String> settings = java.util.Map.of();

    public static Scene load(Path file) throws IOException {
        Scene s = new Gson().fromJson(Files.readString(file), Scene.class);
        if (s.name == null || s.position == null || s.position.length != 5)
            throw new IOException(file + ": needs \"name\" and \"position\": [x, y, z, yaw, pitch]");
        return s;
    }
}
