package net.vulkanmod.halcyon.bench;

import com.google.gson.GsonBuilder;
import net.minecraft.client.Minecraft;
import net.vulkanmod.halcyon.prof.FrameStats;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.memory.MemoryManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Writes one run as JSON; read by tools/bench.py. Field meanings: docs/profiler. */
final class BenchReport {
    static void write(Scene scene, FrameStats frames, Map<String, FrameStats> gpu,
                      Map<String, FrameStats> cpu, boolean settleTimedOut,
                      double settleSeconds)
            throws IOException {
        Minecraft mc = Minecraft.getInstance();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("scene", scene.name);
        out.put("commit", System.getProperty("halcyon.bench.commit", "unknown"));
        out.put("gpu", DeviceManager.deviceProperties.deviceNameString());
        out.put("width", mc.getWindow().getWidth());
        out.put("height", mc.getWindow().getHeight());
        out.put("renderDistance", scene.renderDistance);
        out.put("chunks", mc.level.getChunkSource().getLoadedChunksCount());
        out.put("sections", WorldRenderer.getInstance().getVisibleSectionsCount());
        long meshed = java.util.Arrays.stream(WorldRenderer.getInstance().getSectionGrid().sections)
                .filter(s -> s.isCompiled() && !s.isCompletelyEmpty()).count();
        out.put("meshedSections", meshed);
        out.put("drawnSections", WorldRenderer.getInstance().getVisibleSectionsCount());
        out.put("settleSeconds", round(settleSeconds));
        long[] geometry = MemoryProbe.geometryBytes();
        out.put("geometryReservedMB", geometry[0] >> 20);
        out.put("geometryUsedMB", geometry[1] >> 20);
        out.put("vramMB", MemoryManager.getInstance().getAllocatedDeviceMemoryMB());
        out.put("settleTimedOut", settleTimedOut);
        out.put("edits", EditProbe.report());
        out.put("releasedMB", net.vulkanmod.halcyon.rt.OffViewMeshing.releasedBytes() >> 20);
        out.put("memoryLog", MemoryProbe.report());
        out.put("census", SectionCensus.run());
        out.put("accel", BenchRunner.accel);
        out.put("swaySpike", BenchRunner.swaySpike);
        out.put("accelLive", LiveAccelProbe.report());
        out.put("waterCheck", net.vulkanmod.halcyon.rt.WaterVolumeCheck.report(scene.position));
        out.put("frameGen", net.vulkanmod.halcyon.rt.FrameGen.report());
        out.put("frames", frames.count());
        out.put("frame", stats(frames));
        out.put("frameSeries", frames.series());   // ms of every recorded frame, in order: shows whether slow frames are periodic

        Map<String, Object> g = new LinkedHashMap<>();
        gpu.forEach((name, s) -> g.put(name, stats(s)));
        out.put("gpuMs", g);

        Map<String, Object> c = new LinkedHashMap<>();
        cpu.forEach((name, s) -> c.put(name, round(s.average())));
        out.put("cpuMs", c);

        Path file = Path.of(System.getProperty("halcyon.bench.out", "bench-result.json"));
        if (!file.toString().endsWith(".json")) file = file.resolve(scene.name + ".json");
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));
    }

    private static Map<String, Object> stats(FrameStats s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("avg", round(s.average()));
        m.put("low1", round(s.low1()));
        m.put("max", round(s.max()));
        return m;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
