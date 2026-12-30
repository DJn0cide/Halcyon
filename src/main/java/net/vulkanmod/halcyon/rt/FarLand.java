package net.vulkanmod.halcyon.rt;

import com.farfield.api.FarWorld;
import com.farfield.core.FarTile;
import com.farfield.core.FarView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryBarrier;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static net.vulkanmod.halcyon.rt.AccelUtil.createBuffer;
import static org.lwjgl.vulkan.VK12.*;

/**
 * The far land on the graphics card: asks Farfield for the tiles around the camera, uploads what arrives, and changes to the view of a new place
 * only once all of it is there. Touched only when Farfield is there ({@link FarPass#MOD}): this class needs its classes.
 */
final class FarLand {
    private static FarLand land;

    static FarLand get() { return land == null ? land = new FarLand() : land; }
    /** The settings ask for something else than what is there. */
    static boolean outdated() {
        if (land == null) return false;
        if (FarQuality.chunks == 0) return land.tableBuf != null;
        int half = FarQuality.detail().half, levels = FarQuality.levels(half, FarQuality.chunks);
        return land.half != half || land.levels != levels || land.caveLevels != Math.min(FarQuality.caveLevels(half), levels);
    }

    /** Of the world (dimension) one is in. */
    private static FarWorld here(Level level) { return level == null ? null : FarWorld.of(level.dimension().location().toString()); }
    static double latitude(double z) { FarWorld w = here(Minecraft.getInstance().level); return w == null ? Double.NaN : w.latitude(z); }
    static double planetRadius() { FarWorld w = here(Minecraft.getInstance().level); return w == null ? 0 : w.planetRadius(); }

    // ---- sizes
    /** From the settings, fixed for the life of this object: {@link #outdated}. */
    private final int half = FarQuality.detail().half;
    private final FarView view = new FarView(half, FarQuality.levels(half, FarQuality.chunks));
    /** Caves lie under the first levels, in the same squares: nobody sees farther below ground. */
    private static final int CAVES = FarTile.CAVES;
    private final int wide = 2 * half, square = wide * wide, levels = view.levels(), caveLevels = Math.min(FarQuality.caveLevels(half), levels);
    /** Tile numbers, highest blocks of tiles and of 2 x 2 tiles, the chunks in the scene (farwalk.glsl). */
    private final int maskAt = levels * square * 9 / 4, cavesAt = maskAt + NearMask.WORDS, tableWords = cavesAt + caveLevels * square;
    /** Of a view, above and below ground: 1600 and 640 with HIGH at the full distance. While a new view is loading the old one stays. Number 0 is the empty tile. */
    private final int landTiles = square + (levels - 1) * square * 3 / 4, caveTiles = caveLevels == 0 ? 0 : square + (caveLevels - 1) * square * 3 / 4,
            tileCount = landTiles + caveTiles + Math.max(64, (landTiles + caveTiles) / 7);
    private static final int TILE_BYTES = (FarLayout.HEIGHT_WORDS + FarLayout.COLUMNS + 1) * 4;
    private static final int STAGING = 3 << 20;
    /** From this many missing tiles on a rough version comes first. */
    private static final int MANY = 200;

    private static final class Tile {
        final FarView.Place place;
        int number, runAt, runs, highest;
        int[] lamps;
        long[] open;
        int light;                 // where its light is kept, 0: dark
        long asked;                // the last request for its light
        int stage;                 // FarWorld.ROUGH, LAND, DONE
        long writtenIn;
        Tile(FarView.Place p) { place = p; }
    }
    /** A tile, or only the word that a place's tile lacks nothing (layout null). */
    private record Arrived(FarLayout layout, FarView.Place place, int stage, int round) {}

    /** Tiles with light from lamps: beyond this many the last ones stay dark. */
    private final int lit = Math.min(1024, tileCount);
    private static final int LAST_LIT = FarWorld.LAST_WITH_STRUCTURES + 1;
    private record Lit(Tile tile, int[] words, long asked) {}
    private final ConcurrentLinkedQueue<Lit> litBox = new ConcurrentLinkedQueue<>();
    private final LinkedHashSet<Tile> relight = new LinkedHashSet<>();
    private final ArrayDeque<Integer> freeLights = new ArrayDeque<>();
    private final ExecutorService lamplighter = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Halcyon far lamps");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private int lighting;          // requests on their way
    private long requests;

    private final int frames = Math.max(1, Renderer.getFramesNum());
    private final ConcurrentLinkedQueue<Arrived> inbox = new ConcurrentLinkedQueue<>();
    private final Map<FarView.Place, Tile> tiles = new HashMap<>();
    private final ArrayDeque<Integer> freeNumbers = new ArrayDeque<>();
    private FarColours colours = new FarColours();
    private RunPool pool;
    /** The next, bigger buffer of runs, made on a thread of its own: 3 to 9 ms that a frame does not have. */
    private java.util.concurrent.CompletableFuture<long[]> next;
    private int nextSize;
    private final NearMask mask = new NearMask();
    private FarWorld world;
    private int threads, realAhead;            // what it was told
    /** Counts what was thrown away: tiles of an earlier round are of another world or have old colours. */
    private volatile int round;
    /** The camera's block when the view was laid out: where it should be, and what is drawn. Null: nothing drawn yet. */
    private int[] wantedAt, drawnAt;
    private volatile Set<FarView.Place> wanted = Set.of(), drawn = Set.of();       // never changed once they are here: Farfield's threads look, too
    private int missing;                       // of the wanted
    /** The camera is below ground: caves are wanted, too. */
    private boolean below;
    /** So far below ground that no air of the sky lies before the eye; whether far caverns are drawn or not. */
    private boolean deep;
    /** Haze over the loaded chunks: 1 in the open, 0 deep below ground, a second from one to the other. */
    private float haze = 1;
    private long hazeAt;
    private final int[] table = new int[tableWords], tops = new int[levels * square];   // tops: each tile's own highest block
    private boolean tableNew, fresh;
    private int highest, coloursUp, coloursAt;

    // ---- memory on the card: {buffer, allocation, pointer}, addresses
    private long[] tableBuf, heightBuf, columnBuf, baseBuf, runBuf, colourBuf, lightBuf;
    private final long[][] staging = new long[frames][];
    private record Old(long[] buffer, long frame) {}
    private final ArrayDeque<Old> old = new ArrayDeque<>();
    private long frame;

    // ---- what the bench asks
    private long askedAt;
    double cavesMs = -1, nearMs = -1, roughMs = -1, fullMs = -1, builtMs = -1, cpuMsMax, cpuMsSum;
    long cpuFrames, uploaded;

    /** Once per frame before the far pass: true when there is land to draw. */
    boolean update(VkCommandBuffer cb, int slot, MemoryStack stack, double x, double y, double z, AccelScheduler structures) {
        long t0 = System.nanoTime();
        frame++;
        while (!old.isEmpty() && old.peek().frame + frames + 1 < frame) free(old.poll().buffer);
        var level = Minecraft.getInstance().level;
        FarWorld now = here(level);
        if (now != world) { forget(); world = now; threads = realAhead = -1; colours.roofed = level != null && SkyPass.around(level) == SkyPass.Around.NOTHING; if (now != null) colours.plant = now::plant; }
        if (world == null) return false;
        if (threads != FarQuality.threads) world.threads(threads = FarQuality.threads);
        if (realAhead != FarQuality.ahead) world.ahead(realAhead = FarQuality.ahead);
        if (tableBuf == null) create();
        boolean was = below;
        deep = deep(level, x, y, z);
        below = deep && caveLevels > 0 && world.caves();
        haze = Math.clamp(haze + (deep ? -1 : 1) * Math.min(t0 - hazeAt, 1_000_000_000L) * 1e-9f, 0f, 1f);
        hazeAt = t0;
        follow(was != below, (int) Math.floor(x) + (FarPass.mode == 3 ? 20 : 0), (int) Math.floor(z));      // 3: the squares as they lie for someone 20 blocks on, to see what changes with them
        begin(cb, stack);
        if (fresh) clearTile0(cb);
        fresh = false;
        take(cb, slot, stack);
        settle();
        seasons(cb, t0, level.getSeaLevel());
        if (mask.update(level, Minecraft.getInstance().options.getEffectiveRenderDistance(), x, z, structures)) {
            System.arraycopy(mask.bits, 0, table, maskAt, NearMask.WORDS);
            views++;
            tableNew = true;
        }
        if (tableNew) {
            tableNew = false;
            for (int at = 0; at < tableWords; at += 16384) {          // 64 KB is the most a command takes
                int n = Math.min(tableWords - at, 16384);
                ByteBuffer b = MemoryUtil.memAlloc(n * 4);
                b.asIntBuffer().put(table, at, n);
                vkCmdUpdateBuffer(cb, tableBuf[0], at * 4L, b);
                MemoryUtil.memFree(b);
            }
        }
        end(cb, stack);
        double ms = (System.nanoTime() - t0) * 1e-6;
        cpuMsMax = Math.max(cpuMsMax, ms); cpuMsSum += ms; cpuFrames++;
        return drawnAt != null;
    }

    // ---- seasons
    private static final long LOOK_AGAIN = 2_000_000_000L;
    private record Season(FarWorld world, int[] words) {}
    private volatile Season season;            // from the worker
    private int[] seasonUp;                    // what the card has, null: nothing of this world
    private int[] seasonOf;                    // the view it was asked for
    private long seasonAt;
    private volatile boolean asking;

    /** Every two seconds, and at once for another view: a few ms on the lamps' thread, and an upload only if something is new (eight times a day). */
    private void seasons(VkCommandBuffer cb, long now, int sea) {
        Season s = season;
        if (s != null) {
            season = null;
            if (s.world == world && !Arrays.equals(s.words, seasonUp)) {
                for (int at = 0; at < FarSeasons.WORDS; at += 16384) words(cb, colourBuf, FarSeasons.AT + at, Arrays.copyOfRange(s.words, at, Math.min(at + 16384, FarSeasons.WORDS)));
                seasonUp = s.words;
            }
        }
        if (asking || drawnAt == null || seasonOf == drawnAt && now - seasonAt < LOOK_AGAIN) return;
        asking = true;
        seasonOf = drawnAt;
        seasonAt = now;
        FarWorld of = world;
        int l = levels - 1, blocks = FarLayout.N << l;
        int x0 = view.first(l, drawnAt[0]) * blocks, z0 = view.first(l, drawnAt[1]) * blocks, rise = Math.max(1, Math.ceilDiv(highest - sea, 256)) * 256;
        lamplighter.execute(() -> {
            try { season = new Season(of, FarSeasons.grid(of, x0, z0, (float) (wide * (double) blocks / (FarSeasons.ACROSS - 1)), sea, rise / (FarSeasons.HIGH - 1f))); }
            finally { asking = false; }
        });
    }

    /** At most 16,384. */
    private static void words(VkCommandBuffer cb, long[] to, long at, int[] words) {
        ByteBuffer b = MemoryUtil.memAlloc(words.length * 4);
        b.asIntBuffer().put(words);
        vkCmdUpdateBuffer(cb, to[0], at * 4L, b);
        MemoryUtil.memFree(b);
    }

    // ---- which tiles
    /** The big caves begin 40 blocks under the ground: they are asked for a little before. Where daylight gets in it is no cave: a roof, a bridge or a tree high above is ground to the columns, too. */
    private boolean deep(net.minecraft.client.multiplayer.ClientLevel level, double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!level.hasChunk(bx >> 4, bz >> 4)) return deep;
        if (level.dimensionType().hasSkyLight() && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, net.minecraft.core.BlockPos.containing(x, y, z)) > 0) return false;
        return y < CaveCut.ground(level.getChunk(bx >> 4, bz >> 4), bx & 15, bz & 15) - (deep ? 8 : 24);
    }

    private void follow(boolean turned, int x, int z) {
        if (!turned && wantedAt != null && same(wantedAt, x, z)) return;
        wantedAt = new int[]{x, z};
        List<FarView.Place> land = view.tiles(x, z), all = land;
        if (below) {                             // first: they are all one sees
            all = new ArrayList<>();
            for (var p : land) if (p.level() < caveLevels) all.add(new FarView.Place(CAVES + p.level(), p.x(), p.z()));
            all.addAll(land);
        }
        wanted = new HashSet<>(all);
        int kept = 0;
        for (var p : all) if (drawn.contains(p)) kept++;
        if (drawnAt == null || kept < all.size() / 2 || turned && same(drawnAt, x, z)) show();       // another part of the world: fill it as it comes
        drop();
        List<FarView.Place> none = new ArrayList<>(), full = new ArrayList<>(), built = new ArrayList<>();
        for (var p : all) {
            Tile t = tiles.get(p);
            if (t == null) none.add(p);
            if (t == null || t.stage < FarWorld.LAND) full.add(p);
            if (p.level() <= FarWorld.LAST_WITH_STRUCTURES && (t == null || t.stage < FarWorld.DONE)) built.add(p);
        }
        missing = none.size();
        if (missing > MANY) { askedAt = System.nanoTime(); cavesMs = nearMs = roughMs = fullMs = builtMs = -1; }
        int mine = round, floor = world.floor();
        FarColours look = colours;
        world.request(missing > MANY ? none : List.of(), full, built, new FarWorld.Ready() {
            @Override public void tile(FarTile t, int stage) {
                if (mine == round) inbox.add(new Arrived(new FarLayout(t, floor, look), new FarView.Place(t.level, t.x, t.z), stage, mine));
            }
            @Override public boolean wants(FarView.Place p) { return mine == round && (wanted.contains(p) || drawn.contains(p)); }
            @Override public void done(FarView.Place p) { inbox.add(new Arrived(null, p, FarWorld.DONE, mine)); }
        });
        if (missing == 0) show();
    }

    private boolean same(int[] at, int x, int z) {
        for (int l = 0; l < levels; l++) if (view.first(l, at[0]) != view.first(l, x) || view.first(l, at[1]) != view.first(l, z)) return false;
        return true;
    }

    /** Draw the wanted view from now on. */
    private void show() {
        drawn = wanted;
        drawnAt = wantedAt;
        drop();
        rebuildTable();
    }

    private void drop() {
        for (var it = tiles.values().iterator(); it.hasNext(); ) {
            Tile t = it.next();
            if (wanted.contains(t.place) || drawn.contains(t.place)) continue;
            release(t);
            it.remove();
        }
    }

    private void release(Tile t) {
        freeNumbers.add(t.number);
        pool.give(t.runAt, t.runs);
        if (t.light != 0) freeLights.add(t.light);
        t.light = 0;
        t.asked = -1;
        relight.remove(t);
    }

    /** Is everything asked for there? Then change over. */
    private void settle() {
        if (missing > 0 && !freeNumbers.isEmpty() || drawnAt == wantedAt) return;
        show();
    }

    boolean settled() { return world == null || drawnAt != null && drawnAt == wantedAt && builtMs >= 0 && inbox.isEmpty() && relight.isEmpty() && lighting == 0; }

    // ---- uploads
    private void take(VkCommandBuffer cb, int slot, MemoryStack stack) {
        long at = lamps(cb, slot, stack), t0 = System.nanoTime();
        boolean anyDrawn = false, news = drawnAt != wantedAt && missing == 0;
        for (Arrived a; (a = inbox.peek()) != null; ) {
            FarLayout f = a.layout;
            if (f == null) {
                inbox.poll();
                Tile t = a.round == round ? tiles.get(a.place) : null;
                if (t != null && t.stage == FarWorld.LAND) { t.stage = FarWorld.DONE; news = true; }
                continue;
            }
            long need = TILE_BYTES + f.runs.length * 4L;
            if (at > 0 && (at + need > STAGING - 16 || System.nanoTime() - t0 > 700_000)) break;      // a part of the frame's 2 ms
            var place = a.place;
            Tile t = tiles.get(place);
            if (t != null && t.writtenIn == frame) break;       // never two copies to one place in a frame
            if (a.round != round || !wanted.contains(place) && !drawn.contains(place) || t != null && a.stage != FarWorld.NEWER && a.stage <= t.stage) { inbox.poll(); continue; }     // no longer wanted, or older than what is there
            if (need > STAGING - 16) { inbox.poll(); System.out.println("[Halcyon] far tile left out: " + f.runs.length + " runs"); continue; }
            int runAt = pool.take(f.runs.length);
            if (runAt < 0) {
                if (!grow(cb, stack, f.runs.length)) break;        // it waits for a few frames
                runAt = pool.take(f.runs.length);
            }
            inbox.poll();
            if (t == null) {
                if (freeNumbers.isEmpty()) {          // the old view gives way: a tile is asked for only once, none may be lost
                    show();
                    if (!wanted.contains(place) || freeNumbers.isEmpty()) { pool.give(runAt, f.runs.length); continue; }
                }
                t = new Tile(place);
                t.number = freeNumbers.poll();
                tiles.put(place, t);
                if (wanted.contains(place)) missing--;
            } else pool.give(t.runAt, t.runs);
            t.runs = f.runs.length;
            t.runAt = runAt;
            t.stage = Math.min(a.stage, FarWorld.DONE);
            t.writtenIn = frame;
            news = true;
            t.highest = f.highest;
            t.open = f.open;
            lampsChanged(t, f.lamps);
            long[] s = staging[slot];
            at = copy(cb, stack, s, at, f.heights, heightBuf, (long) t.number * FarLayout.HEIGHT_WORDS * 4);
            at = copy(cb, stack, s, at, f.columns, columnBuf, (long) t.number * FarLayout.COLUMNS * 4);
            at = copy(cb, stack, s, at, f.runs, runBuf, t.runAt * 4L);
            at = copy(cb, stack, s, at, new int[]{t.runAt, t.light}, baseBuf, t.number * 8L);
            if (drawn.contains(place)) { enter(t); anyDrawn = true; }
            uploaded++;
        }
        int known = colours.count();
        for (; coloursUp < known; ) {        // before the land that uses them is drawn: a tile's colours exist before it arrives
            int n = Math.min(known - coloursUp, 16384 / FarColours.FACE);
            words(cb, colourBuf, coloursUp, colours.range(coloursUp, coloursUp + n));
            words(cb, colourBuf, FarColours.MOST + coloursUp, colours.plants(coloursUp, coloursUp + n));
            words(cb, colourBuf, FarSeasons.FACES + coloursUp * FarColours.FACE, colours.faces(coloursUp, coloursUp + n));
            coloursUp += n;
        }
        if (pool.size() - pool.used() < ahead) prepare(0);
        if (anyDrawn) rebuildHeights();
        if (news) measure();
    }

    // ---- light of lamps
    private void lampsChanged(Tile t, int[] lamps) {
        boolean before = t.lamps != null;
        t.lamps = lamps;
        if (FarTile.plain(t.place.level()) > LAST_LIT) return;
        if (t.open != null) {
            int r = CaveSpace.around(t.place.level());
            for (int z = -r; z <= r; z++) for (int x = -r; x <= r; x++) { Tile n = beside(t, x, z); if (n != null) relight.add(n); }
            return;
        }
        for (int i = 0; i < 9; i++) {
            Tile n = beside(t, i);
            if (n == null) continue;
            if (lamps != null || before) relight.add(n);
            if (n.lamps != null) relight.add(t);
        }
    }

    private Tile beside(Tile t, int i) { return i == 4 ? t : beside(t, i % 3 - 1, i / 3 - 1); }
    private Tile beside(Tile t, int x, int z) { return tiles.get(new FarView.Place(t.place.level(), t.place.x() + x, t.place.z() + z)); }

    /** Asks for the light of tiles whose lamps, or whose neighbours' lamps, are new, and uploads what is ready. Returns how much of the staging buffer it took. */
    private long lamps(VkCommandBuffer cb, int slot, MemoryStack stack) {
        for (var it = relight.iterator(); lighting < 8 && it.hasNext(); ) {
            Tile t = it.next();
            it.remove();
            int r = t.open == null ? 1 : CaveSpace.around(t.place.level()), side = 2 * r + 1;
            int[][] around = new int[side * side][];
            long[][] open = t.open == null ? null : new long[side * side][];
            boolean wait = false;
            for (int i = 0; i < side * side; i++) {
                Tile n = beside(t, i % side - r, i / side - r);
                around[i] = n == null ? null : n.lamps;
                if (open == null) continue;
                if (n != null) open[i] = n.open;
                else if (wanted.contains(new FarView.Place(t.place.level(), t.place.x() + i % side - r, t.place.z() + i / side - r))) wait = true;      // its arrival puts this one on the list again
            }
            if (wait) continue;
            long asked = t.asked = ++requests;
            boolean roofed = colours.roofed;
            lighting++;
            lamplighter.execute(() -> litBox.add(new Lit(t, open == null ? FarLamps.light(around, t.place.level(), roofed) : CaveSpace.light(around, open, t.place.level()), asked)));
        }
        long at = 0;
        for (Lit l; at < STAGING / 8 && (l = litBox.poll()) != null; ) {
            lighting--;
            Tile t = l.tile;
            if (t.asked != l.asked) continue;                  // given back since, or asked again
            int before = t.light;
            if (l.words == null) {
                if (before == 0) continue;
                freeLights.add(before);
                t.light = 0;
            } else if (before == 0) {
                if (freeLights.isEmpty()) continue;
                t.light = freeLights.poll();
            }
            t.writtenIn = frame;
            if (l.words != null) at = copy(cb, stack, staging[slot], at, l.words, lightBuf, (long) t.light * FarLamps.WORDS * 4);
            if (t.light != before) at = copy(cb, stack, staging[slot], at, new int[]{t.light}, baseBuf, t.number * 8L + 4);
        }
        return at;
    }

    private long copy(VkCommandBuffer cb, MemoryStack outer, long[] from, long at, int[] words, long[] to, long toAt) {
        MemoryUtil.memIntBuffer(from[2] + at, words.length).put(words);
        try (MemoryStack stack = outer.push()) {
            vkCmdCopyBuffer(cb, from[0], to[0], VkBufferCopy.calloc(1, stack).srcOffset(at).dstOffset(toAt).size(words.length * 4L));
        }
        return at + words.length * 4L;
    }

    /** More room for runs: a larger buffer, the old one copied over and freed when no frame reads it any more. */
    private final int step = share(6 << 20), ahead = share(2 << 20);      // runs
    /** Of what 1600 tiles need. */
    private int share(int runs) { return (int) ((long) runs * landTiles / 1600); }

    private void prepare(int need) {
        if (next != null) return;
        int to = nextSize = pool.size() + Math.max(step, need);
        next = java.util.concurrent.CompletableFuture.supplyAsync(() -> onCard(to * 4L), r -> { Thread t = new Thread(r, "Halcyon far memory"); t.setDaemon(true); t.start(); });
    }

    /** False: the bigger buffer is not there yet. */
    private boolean grow(VkCommandBuffer cb, MemoryStack outer, int need) {
        prepare(need);
        if (!next.isDone()) return false;
        int before = pool.size(), to = nextSize;
        long[] bigger = next.join();
        next = null;
        try (MemoryStack stack = outer.push()) {
            barrier(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT);
            vkCmdCopyBuffer(cb, runBuf[0], bigger[0], VkBufferCopy.calloc(1, stack).size(before * 4L));
            barrier(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
        }
        old.add(new Old(runBuf, frame));
        runBuf = bigger;
        pool.grow(to);
        return pool.canTake(need);
    }

    private int views;
    /** Changes with everything that is drawn. */
    int views() { return views; }
    int complete() { return mask.complete; }

    private void rebuildTable() {
        Arrays.fill(table, 0, levels * square, 0);
        Arrays.fill(table, cavesAt, tableWords, 0);
        Arrays.fill(tops, 0);
        for (Tile t : tiles.values()) if (drawn.contains(t.place)) enter(t);
        rebuildHeights();
    }

    /** A tile that is drawn takes its place in the table. */
    private void enter(Tile t) {
        int l = FarTile.plain(t.place.level()), i = (l * wide + t.place.z() - view.first(l, drawnAt[1])) * wide + t.place.x() - view.first(l, drawnAt[0]);
        if (t.place.level() >= CAVES) { table[cavesAt + i] = t.number; return; }
        table[i] = t.number;
        tops[i] = t.highest;
    }

    /** Highest blocks of tiles, with the finer ones that lie on them, and of 2 x 2 of them. */
    private void rebuildHeights() {
        views++;
        System.arraycopy(tops, 0, table, levels * square, levels * square);
        Arrays.fill(table, 2 * levels * square, maskAt, 0);
        int most = 0;
        for (int l = 0; l < levels; l++) for (int z = 0; z < wide; z++) for (int x = 0; x < wide; x++) {
            int i = levels * square + (l * wide + z) * wide + x;
            if (l > 0) {                         // where the finer square lies: its highest
                int fx = 2 * (x + view.first(l, drawnAt[0])) - view.first(l - 1, drawnAt[0]), fz = 2 * (z + view.first(l, drawnAt[1])) - view.first(l - 1, drawnAt[1]);
                if (fx >= 0 && fx < wide && fz >= 0 && fz < wide)
                    for (int j = 0; j < 4; j++) table[i] = Math.max(table[i], table[levels * square + ((l - 1) * wide + fz + (j >> 1)) * wide + fx + (j & 1)]);
            }
            int up = 2 * levels * square + (l * wide / 2 + z / 2) * wide / 2 + x / 2;
            table[up] = Math.max(table[up], table[i]);
            most = Math.max(most, table[i]);
        }
        highest = most + (world == null ? 0 : world.floor());
        tableNew = true;
    }

    private void measure() {
        if (askedAt == 0 || builtMs >= 0) return;
        double ms = (System.nanoTime() - askedAt) * 1e-6;
        if (below && cavesMs < 0 && wanted.stream().allMatch(p -> p.level() < CAVES || tiles.containsKey(p))) cavesMs = ms;
        boolean near = true, all = missing == 0, full = all, built = all;
        for (var p : wanted) {
            Tile t = tiles.get(p);
            if (t == null) { if (p.level() == 0) { near = false; break; } }
            else {
                if (t.stage < FarWorld.LAND) full = false;
                if (t.stage < FarWorld.DONE && p.level() <= FarWorld.LAST_WITH_STRUCTURES) built = false;
            }
        }
        if (near && nearMs < 0) nearMs = ms;
        if (all && roughMs < 0) roughMs = ms;
        if (full && all && fullMs < 0) fullMs = ms;
        if (built && full && all) builtMs = ms;
    }

    // ---- the pass's parameters
    /** Writes the part of FarParams (farwalk.glsl) after the camera, from {@code level} on. */
    void put(ByteBuffer b, double x, double z) {
        int at = b.position();
        for (int l = 0; l < levels; l++) {
            int step = 1 << l, cx = view.first(l, drawnAt[0]) * FarLayout.N, cz = view.first(l, drawnAt[1]) * FarLayout.N;
            b.putFloat((float) (x - (double) cx * step)).putFloat((float) (z - (double) cz * step)).putFloat(step).putFloat(1f / step);
        }
        b.position(at + 16 * FarQuality.MOST_LEVELS);       // the arrays have room for the most there can be
        for (int l = 0; l < levels; l++) {
            int cx = view.first(l, drawnAt[0]) * FarLayout.N, cz = view.first(l, drawnAt[1]) * FarLayout.N;
            b.putInt(cx).putInt(cz);
            if (l == 0) b.putInt(below ? caveLevels : 0).putInt(cavesAt);
            else b.putInt(view.first(l - 1, drawnAt[0]) * FarLayout.N / 2 - cx).putInt(view.first(l - 1, drawnAt[1]) * FarLayout.N / 2 - cz);
        }
        b.position(at + 32 * FarQuality.MOST_LEVELS);
        for (long[] q : new long[][]{tableBuf, heightBuf, columnBuf, baseBuf, runBuf, colourBuf, lightBuf}) b.putLong(AccelUtil.bufferAddress(Vulkan.getVkDevice(), q[0]));
    }

    int levels() { return levels; }
    float haze() { return SkyPass.airless() ? 0 : haze; }
    int wide() { return wide; }
    int reach() { return view.reach(); }
    int highest() { return highest; }
    int floor() { return world.floor(); }

    Map<String, Object> report() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tiles", tiles.size()); m.put("below", below);
        m.put("cavesMs", Math.round(cavesMs)); m.put("nearMs", Math.round(nearMs)); m.put("roughMs", Math.round(roughMs)); m.put("fullMs", Math.round(fullMs)); m.put("builtMs", Math.round(builtMs));
        m.put("megabytes", bytes() >> 20);
        m.put("runsUsed", pool == null ? 0 : pool.used()); m.put("colours", colours.count()); m.put("chunksShown", mask.shown);
        m.put("cpuMsAverage", cpuFrames == 0 ? 0 : Math.round(cpuMsSum / cpuFrames * 1000) / 1000.0); m.put("cpuMsMax", Math.round(cpuMsMax * 1000) / 1000.0);
        m.put("lit", lightBuf == null ? 0 : lit - 1 - freeLights.size());
        m.put("uploaded", uploaded); m.put("waiting", missing);
        return m;
    }

    void resetStats() { cpuMsMax = cpuMsSum = 0; cpuFrames = uploaded = 0; }

    private long bytes() {
        return tableBuf == null ? 0 : (long) tileCount * TILE_BYTES + pool.size() * 4L + FarSeasons.ALL * 4L + tableWords * 4L + (long) lit * FarLamps.WORDS * 4 + (long) frames * STAGING;
    }

    // ---- life
    private static final int USE = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
    private static long[] onCard(long bytes) { return createBuffer(Vulkan.getAllocator(), bytes, USE, false); }

    private void create() {
        tableBuf = onCard(tableWords * 4L);
        heightBuf = onCard((long) tileCount * FarLayout.HEIGHT_WORDS * 4);
        columnBuf = onCard((long) tileCount * FarLayout.COLUMNS * 4);
        baseBuf = onCard(tileCount * 8L);
        lightBuf = onCard((long) lit * FarLamps.WORDS * 4);
        for (int i = 1; i < lit; i++) freeLights.add(i);
        colourBuf = onCard(FarSeasons.ALL * 4L);
        pool = new RunPool(share(14 << 20));
        runBuf = onCard(pool.size() * 4L);
        for (int i = 0; i < frames; i++) staging[i] = createBuffer(Vulkan.getAllocator(), STAGING, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, true);
        for (int i = 1; i < tileCount; i++) freeNumbers.add(i);
        tableNew = fresh = true;
    }

    /** Tile 0 has no blocks: rays pass wherever no tile is loaded. */
    private void clearTile0(VkCommandBuffer cb) {
        vkCmdFillBuffer(cb, heightBuf[0], 0, FarLayout.HEIGHT_WORDS * 4L, 0);
        vkCmdFillBuffer(cb, columnBuf[0], 0, FarLayout.COLUMNS * 4L, 0);
        vkCmdFillBuffer(cb, baseBuf[0], 0, 8, 0);
        vkCmdFillBuffer(cb, colourBuf[0], FarSeasons.AT * 4L, FarSeasons.HEAD * 4L, 0);
    }

    /** Everything goes: another world, or the textures changed. */
    void forget() {
        round++;
        inbox.clear();
        for (Tile t : tiles.values()) release(t);
        tiles.clear();
        wanted = drawn = Set.of();
        wantedAt = drawnAt = null;
        missing = 0;
        cavesMs = nearMs = roughMs = fullMs = builtMs = -1;
        askedAt = 0;
        FarColours before = colours;
        colours = new FarColours();             // the textures may be new, the world the same
        colours.plant = before.plant;
        colours.roofed = before.roofed;
        coloursUp = 0;
        seasonUp = seasonOf = null;
        Arrays.fill(table, 0, maskAt, 0);
        Arrays.fill(table, cavesAt, tableWords, 0);
        below = deep = false;
        tableNew = true;
    }

    static void texturesChanged() { if (land != null) land.forget(); }

    private static void begin(VkCommandBuffer cb, MemoryStack stack) {
        barrier(cb, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
    }

    private static void end(VkCommandBuffer cb, MemoryStack stack) {
        barrier(cb, stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
    }

    private static void barrier(VkCommandBuffer cb, MemoryStack outer, int from, int fromAccess, int to, int toAccess) {
        try (MemoryStack stack = outer.push()) {
            vkCmdPipelineBarrier(cb, from, to, 0, VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(fromAccess).dstAccessMask(toAccess), null, null);
        }
    }

    private static void free(long[] b) { if (b != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), b[0], b[1]); }

    /** No frame may be using it any more. The next {@link #get} makes one from the settings as they are then. */
    static void close() {
        if (land == null) return;
        if (land.world != null) land.world.request(List.of(), List.of(), List.of(), new FarWorld.Ready() {      // nothing more: its threads rest
            @Override public void tile(FarTile t, int stage) {}
            @Override public boolean wants(FarView.Place p) { return false; }
            @Override public void done(FarView.Place p) {}
        });
        for (long[] b : new long[][]{land.tableBuf, land.heightBuf, land.columnBuf, land.baseBuf, land.runBuf, land.colourBuf, land.lightBuf}) free(b);
        land.lamplighter.shutdownNow();
        for (long[] b : land.staging) free(b);
        for (Old o : land.old) free(o.buffer);
        if (land.next != null) free(land.next.join());
        land.round++;
        land = null;
    }
}
