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
    /** Block offsets from the camera, toggled in turn while recording (EditProbe). */
    public List<int[]> edits = List.of();
    public double editSeconds = 1;
    /** Sample memory once a second while recording (MemoryProbe). */
    public boolean memoryLog;
    public int warmupSeconds = 10;
    public int recordSeconds = 20;

    public static Scene load(Path file) throws IOException {
        Scene s = new Gson().fromJson(Files.readString(file), Scene.class);
        if (s.name == null || s.position == null || s.position.length != 5)
            throw new IOException(file + ": needs \"name\" and \"position\": [x, y, z, yaw, pitch]");
        return s;
    }
}
