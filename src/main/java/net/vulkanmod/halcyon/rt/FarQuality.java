package net.vulkanmod.halcyon.rt;

import net.vulkanmod.vulkan.device.DeviceManager;

import static org.lwjgl.vulkan.VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT;

/**
 * The player's choices for far land (docs/plans/M7/far-settings.md). FarLand is laid out from them once; when one that matters changes it is thrown away
 * and made anew. Knows nothing of Farfield's classes, so the settings screen may ask it without the mod.
 */
public final class FarQuality {
    /** How far the full detail goes; it halves each time the distance doubles. */
    public enum Detail {
        /** By the card's memory. */
        AUTO(0),
        /** 256 blocks. */
        LOW(4),
        /** 512 blocks. */
        HIGH(8),
        /** 1024 blocks. */
        ULTRA(16);

        /** Half the side of every square of tiles, in tiles (FarView.half): a power of two, farwalk.glsl counts on it. */
        final int half;

        Detail(int half) { this.half = half; }

        /** The name in any case; anything else gives the default. */
        public static Detail parse(String s) {
            for (Detail d : values()) if (d.name().equalsIgnoreCase(s)) return d;
            return AUTO;
        }
    }

    /** In chunks; 0 is off. */
    public static final int[] DISTANCES = {0, 256, 512, 1024, 2048, 4096, 8192};
    /** Real textures on far land: so many times the render distance far; 0 is off. */
    public static final int[] TEXTURES = {0, 2, 4};
    public static final int USUAL = 4096, MOST_THREADS = 8;
    /** level and origin in farparams.glsl have so many places; FarTile.CAVES must be more. */
    static final int MOST_LEVELS = 10;

    public static int chunks = distance(Integer.getInteger("halcyon.farDistance", USUAL));
    public static Detail detail = Detail.parse(System.getProperty("halcyon.farDetail"));
    /** Big caverns beyond the loaded chunks. */
    public static boolean caves = !"false".equals(System.getProperty("halcyon.farCaves"));
    public static int textures = textures(Integer.getInteger("halcyon.farTextures", 2));
    /** Their resolution: how often it is halved, 0 to 2. */
    public static int textureHalved = halved(Integer.getInteger("halcyon.farTextureHalved", 1));
    /** Threads that make far land; 0: as many as suit the processor. */
    public static int threads = threads(Integer.getInteger("halcyon.farThreads", 0));

    /** When Farfield makes the real chunks around the player: 0 never, 1 while they stand still, 2 whenever there is time to spare (FarWorld.AHEAD_*). */
    public static int ahead = ahead(Integer.getInteger("halcyon.farAhead", 2));

    private FarQuality() {}

    /** The nearest offered distance that is not farther; the nearest one for anything between it and off. */
    public static int distance(int chunks) {
        if (chunks <= 0) return 0;
        int best = DISTANCES[1];
        for (int d : DISTANCES) if (d <= chunks && d > best) best = d;
        return best;
    }

    public static int textures(int times) { return times <= 0 ? 0 : times < 4 ? 2 : 4; }
    public static int halved(int n) { return Math.max(0, Math.min(2, n)); }
    /** For farparams.glsl's lens.w: blocks from the eye to where the textures end, as the fraction the resolution. */
    static float textureLens(int renderDistance) { return textures == 0 ? 0 : textures * renderDistance * 16 + textureHalved * 0.25f; }

    public static int ahead(int when) { return Math.max(0, Math.min(2, when)); }
    public static int threads(int n) { return Math.max(0, Math.min(MOST_THREADS, n)); }

    /** What is drawn: AUTO decided. Cards of 6 GB and less get LOW. */
    public static Detail detail() { return detail != Detail.AUTO ? detail : automatic(cardBytes()); }

    static Detail automatic(long bytes) { return bytes < 7L << 30 ? Detail.LOW : Detail.HIGH; }

    private static long cardBytes() {
        var memory = DeviceManager.memoryProperties;
        if (memory == null) return Long.MAX_VALUE;
        long most = 0;
        for (int i = 0; i < memory.memoryHeapCount(); i++)
            if ((memory.memoryHeaps(i).flags() & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) most = Math.max(most, memory.memoryHeaps(i).size());
        return most;
    }

    /** Squares of tiles for a distance: the first reaches 64 * half blocks, every further one twice as far. */
    static int levels(int half, int chunks) {
        int levels = 1;
        while (levels < MOST_LEVELS && (long) half * 4 << levels - 1 < chunks) levels++;
        return levels;
    }

    /** Squares with caves under them: 2048 blocks, with LOW 1024. */
    static int caveLevels(int half) { return caves ? half >= 16 ? 2 : 3 : 0; }

    /** Why far land cannot be shown, or null. */
    public static String problem() { return FarPass.MOD ? null : "Needs the mod Farfield, and a Geoforge world."; }
}
