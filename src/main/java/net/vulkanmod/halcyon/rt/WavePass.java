package net.vulkanmod.halcyon.rt;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.Initializer;
import net.vulkanmod.halcyon.api.WaterSource;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryBarrier;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;

/**
 * The waves of the sea (docs/plans/V2/water.md, "Waves"): a map of its height around the eye, made anew each frame out of 64 wave trains (wave_map.comp), and right after the first rays the pass that
 * moves what they met on the flat sea onto the waves (sea.comp). The scene's structures keep the sea flat: no chunk is built anew for a wave.
 */
final class WavePass {
    static final int PARAM_BYTES = 32;       // sea and shine in farparams.glsl
    private static final int SQUARES = 4;
    private static final int SMALL = SmallWaves.WAVES, SMALL_POINTS = 256, CHOP_POINTS = 512, LACE_POINTS = 512, SHINE_POINTS = 512, FOAM_BYTES = 7 * 16;
    private static final int HEAD = 16 + 16 * SQUARES + 16 + 32 + 16 * (3 + 1 + 1 + 3 + 1 + 3 * SMALL) + 16 * SeaState.TRAINS + Hulls.BYTES + 4 * Hulls.MOST + FOAM_BYTES, BYTES = HEAD + 4 * (SeaState.PLACES * SeaState.PLACES * SeaState.TRAINS + SeaState.NEAR * SeaState.NEAR + SeaState.FAR * SeaState.FAR + 2 * SeaState.PLACES * SeaState.PLACES + Shelter.SIZE * Shelter.SIZE) + Ripples.BYTES;
    private static final float[] STEP = {0.25f, 1, 4, 16};
    /** Steeper than this waves hardly are: how far a ray may go without a look. */
    private static final float SLOPE = 0.6f;
    /** Dev: 0 no waves; else the waves stand still at a moment, for pictures that must repeat. */
    private static final boolean OFF = Boolean.getBoolean("halcyon.noWaves");
    private static final double STILL = Double.parseDouble(System.getProperty("halcyon.waveTime", "-1"));

    /** Dev: what the sea is like, every five seconds. */
    private static final boolean LOG = Boolean.getBoolean("halcyon.waveLog");
    private static long logged;

    private static List<WaterSource> sources;
    private static OwnWaves own;
    private static ClientLevel of;
    private static WaterSource from;
    private static SeaState state;
    private static ExecutorService worker;
    private static final double[] kx = new double[SeaState.TRAINS], kz = new double[SeaState.TRAINS], omega = new double[SeaState.TRAINS], phase = new double[SeaState.TRAINS];
    private static long last;
    private static final SmallWaves small = new SmallWaves();
    private static double now;

    private static long[] buffer, alloc, ptr;
    private static ImageStage weave, sum, foam, shape, tiles, chop, walk;
    private static long[] raw, map, smallMap, chopMap, hits, lace, thin;
    private static final long[][] foams = new long[2][];        // of this frame and the last, by turns
    private static final Foam history = new Foam();
    private static final Ripples near = new Ripples();
    private static final long[] spent = new long[4];     // for the log: time on the render thread, in ns, and the frames it is of
    private static long spentRipples;
    /** What sea.comp met in a frame, for each in flight: any water, the sea's waves, water close by. Maps nobody sees stand still but for a look now and then; when water comes into the picture they
     * are old for the two or three frames the card is behind, and nobody can have seen that they stood. */
    private static long[] seen;
    private static final int SEEN = 16, REST = 30;
    private static boolean needSea, needTiles, needShine;
    private static boolean shineAnew;
    private static int shineTurn;
    private static int restSea, restTiles, restShine;
    /** World places of the squares' corners when their map was made; the first of the four that has waves in it, and of the last frames: two runs over a calm square leave it empty. */
    private static final double[] cornerX = new double[SQUARES], cornerZ = new double[SQUARES];
    private static final int[] firstWas = new int[4];
    private static int first, firstOf = -1;
    private static final int[] highOf = new int[2];
    /** Of each frame in flight: which limits and which shelter its buffer holds. */
    private static int[] limitsOf, shelterOf;
    private static float[] none;
    private static final double[] lengths = new double[SeaState.TRAINS];
    private static ImageStage ripple;
    private static long[][] skin;         // the ripples of this step and the last, by turns
    private static int skinOf, skinTurn;
    private static int turn, thinWide, thinHigh;
    private static boolean laced, foamNew;
    private static ShaderAhead.Stage spray, sprayLay;
    private static ImageStage light;
    private static long[] shine;         // the pattern of the sun's light under the waves (water_light.comp)
    private static int wide, high;
    private static WaterQuality.Waves quality;       // the maps are laid out for
    private static boolean fresh, failed, on;

    private WavePass() {}

    /** There are waves in this frame's picture. */
    static boolean on() { return on; }
    static long mapView() { return map == null ? 0 : map[2]; }
    static long smallView() { return smallMap == null ? 0 : smallMap[2]; }
    /** 0: none this frame. */
    static long shineView() { return on && shine != null && WaterQuality.light ? shine[2] : 0; }
    /** Seconds the waves have run. */
    static double seconds() { return now; }
    static long hitsView() { return hits == null ? 0 : hits[2]; }
    static long address(int slot) { return buffer == null ? 0 : AccelUtil.bufferAddress(Vulkan.getVkDevice(), buffer[slot]); }

    /** For the overlay: the middle of the highest third of the waves here, and how high they may get. */
    static String text() { return on ? String.format(java.util.Locale.ROOT, "%.1f blocks high, %.1f allowed; %s, %.0f %% of it here", state.height(), state.limit(), small.text(), Math.max(0, 100 * state.shelter.here())) : "none"; }

    private static WaterSource source(ClientLevel level) {
        if (sources == null) {
            sources = new ArrayList<>();
            for (var c : FabricLoader.getInstance().getEntrypointContainers("halcyon:water", WaterSource.class)) {
                try { sources.add(c.getEntrypoint()); }
                catch (Throwable t) { Initializer.LOGGER.error("Halcyon: the sea of {} cannot be used", c.getProvider().getMetadata().getId(), t); }
            }
        }
        for (WaterSource s : sources) if (s.ready()) return s;
        if (own == null || of != level) own = new OwnWaves(level.dimension().location().hashCode() * 31L + level.getSharedSpawnPos().asLong());
        return own;
    }

    /** The eye among the waves: 0 it is not, or stands dry over the flat level; 2 dry in a trough under that; 3 in the water. */
    private static int among;
    private static double over;
    private static boolean asked;
    /** Is there water around the eye? The game counts the flat sea; in open sea the waves say. null: as the game says. */
    static Boolean wet() { return among == 0 ? null : (Boolean) (among == 3); }
    /** How high the surface stands over the flat level at the eye. */
    static double over() { return among == 0 ? 0 : over; }
    /** Are there waves, and the eye is over the flat level? Then what floats in a trough may lie below it. */
    static boolean over(double y) { return on && !failed && !OFF && state != null && from != null && highest() > 0.1f && y > from.level(); }
    static double level() { return from == null ? Double.NaN : from.level(); }

    /** Before anything of a frame is recorded: where the eye is in the waves. inWater: what the game says. */
    static void eye(double x, double y, double z, boolean inWater) {
        among = 0;
        asked = false;
        if (OFF || failed || !on || state == null || from == null || quality == WaterQuality.Waves.FLAT || of != Minecraft.getInstance().level) return;
        double level = from.level();
        if (y > level + highest() / 2 || y < level && !inWater || state.limitAt(x, z) < 0.05) return;
        now = STILL >= 0 ? STILL : from.seconds();
        asked = true;
        over = state.heightAt(x, z, kx, kz, omega, phase, now);
        if (y < level + over) among = 3;
        else if (y < level) among = 2;
    }

    /** With far land's numbers: where the sea is, for all shaders (sea in farparams.glsl), and the waves' own buffer. x, y, z: the eye. far: there is far land; without its tables the sea is
     * flat, and nobody may ask the source for its calm places: it takes that for a sign that waves are seen. */
    static void prepare(int slot, double x, double y, double z, ByteBuffer b, boolean far) {
        boolean known = on;
        on = false;
        if (!known) among = 0;
        int at = b.position();
        for (int i = 0; i < 8; i++) b.putFloat(0);
        ClientLevel level = Minecraft.getInstance().level;
        if (OFF || failed || !far || level == null || !level.dimensionType().hasSkyLight() || level.dimensionType().ultraWarm()) return;
        try {
            WaterSource s = source(level);
            if (level != of || s != from) {
                of = level;
                from = s;
                state = new SeaState();
                s.trains(kx, kz, omega, phase);
                for (int i = 0; i < lengths.length; i++) lengths[i] = 2 * Math.PI / Math.hypot(kx[i], kz[i]);
                stale();
            }
            if (worker == null) worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Halcyon waves"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
            long n = System.nanoTime();
            double dt = Math.min((n - last) * 1e-9, 0.25);
            if (!asked) now = STILL >= 0 ? STILL : s.seconds();       // else as eye() had it: one moment for the whole frame
            asked = false;
            last = n;
            spent[0] -= n;
            state.drawn = quality != WaterQuality.Waves.FLAT;
            state.update(level, s, worker, x, z, dt, HazeAir.fixedWind());
            small.update(dt, now);
            long n1 = System.nanoTime();
            state.shelter.update(worker, x, z, dt, small.windX(), small.windZ(), s.level());
            long n2 = System.nanoTime();
            if (buffer == null) init();
            layOut();
            needed(slot, x, z);
            write(slot, x, y, z, s.level());
            b.putFloat(at, (float) (s.level() - y)).putFloat(at + 4, highest() / 2).putFloat(at + 8, PrimaryPass.waterRow()).putFloat(at + 12, among == 0 ? 1 : among);
            b.putFloat(at + 16, (float) (x - 256 * Math.floor(x / 256))).putFloat(at + 20, (float) (z - 256 * Math.floor(z / 256))).putFloat(at + 24, WaterQuality.light ? 1 : 0).putFloat(at + 28, (float) (now - 4096 * Math.floor(now / 4096)));
            on = true;
            long n3 = System.nanoTime();
            spent[0] += n1; spent[1] += n2 - n1; spent[2] += n3 - n2; spent[3]++;
            if (LOG && n - logged > 5_000_000_000L) {
                logged = n;
                Initializer.LOGGER.info("Halcyon: waves cost a frame {} us for the sea, {} for the shelter, {} to write, {} of it ripples", spent[0] / 1000 / spent[3], spent[1] / 1000 / spent[3], spent[2] / 1000 / spent[3], spentRipples / 1000 / spent[3]);
                long count = spent[3];
                java.util.Arrays.fill(spent, 0);
                spentRipples = 0;
                Initializer.LOGGER.info("Halcyon: of the sea's time {} us the strengths, {} the limits, {} of it chunks looked at", state.spentStrengths / 1000 / count, state.spentLimits / 1000 / count, state.spentScan / 1000 / count);
                state.spentStrengths = state.spentLimits = state.spentScan = 0;
                Initializer.LOGGER.info("Halcyon: waves {}, {}", text(), around(x, z)); }
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: the sea stays flat from now on", t);
        }
    }

    /** For a test scene's place: the highest and the lowest water within 200 blocks. */
    private static String around(double x, double z) {
        double high = 0, low = 0, hx = x, hz = z, lx = x, lz = z;
        for (int i = -50; i <= 50; i++) for (int k = -50; k <= 50; k++) {
            double h = state.heightAt(x + 4 * i, z + 4 * k, kx, kz, omega, phase, now);
            if (h > high) { high = h; hx = x + 4 * i; hz = z + 4 * k; }
            if (h < low) { low = h; lx = x + 4 * i; lz = z + 4 * k; }
        }
        return String.format(java.util.Locale.ROOT, "highest %.1f at %.0f %.0f, lowest %.1f at %.0f %.0f", high, hx, hz, low, lx, lz);
    }

    private static void write(int slot, double x, double y, double z, double level) {
        ByteBuffer b = MemoryUtil.memByteBuffer(ptr[slot], BYTES).order(ByteOrder.nativeOrder());
        b.putFloat((float) (level - y)).putFloat(highest() / 2 + 0.01f).putFloat(PrimaryPass.waterRow()).putFloat(SLOPE);
        for (int c = 0; c < SQUARES; c++) {
            float step = STEP[c] * quality.spacing;
            if (needSea || c < first) {
                cornerX[c] = (Math.floor(x / step) - quality.points / 2.0) * step;      // whole points: they stay where they are in the world
                cornerZ[c] = (Math.floor(z / step) - quality.points / 2.0) * step;
            }
            b.putFloat((float) (x - cornerX[c])).putFloat((float) (z - cornerZ[c])).putFloat(step).putFloat(1 / (step * quality.points));
        }
        b.putFloat((float) (x / WaterSource.PLACE - state.placeX)).putFloat((float) (z / WaterSource.PLACE - state.placeZ)).putFloat((float) (1 / WaterSource.PLACE)).putFloat(quality.points);
        b.putFloat((float) (x / SeaState.NEAR_STEP - state.nearX - 0.5)).putFloat((float) (z / SeaState.NEAR_STEP - state.nearZ - 0.5)).putFloat(1f / SeaState.NEAR_STEP).putFloat(quality.steps);
        boolean far = !Double.isNaN(state.farX);
        b.putFloat(far ? (float) ((x - state.farX) / SeaState.FAR_STEP) : 0).putFloat(far ? (float) ((z - state.farZ) / SeaState.FAR_STEP) : 0).putFloat(1f / SeaState.FAR_STEP).putFloat((float) (now - 1536 * Math.floor(now / 1536)));      // whole turns of runningwater.glsl
        history.put(b, x, z, now, STEP, quality.spacing, quality.points, small.windX(), small.windZ(), foamNew, needSea && first < SQUARES, first);
        if (needSea && first < SQUARES) foamNew = false;
        boolean flat = quality == WaterQuality.Waves.FLAT;
        small.put(b, x, z, WaterQuality.relief);
        state.shelter.put(b, x, y, z);
        if (needTiles) small.waves(b); else b.position(b.position() + 3 * 16 * SMALL);
        for (int i = 0; i < SeaState.TRAINS; i++) {
            double p = kx[i] * x + kz[i] * z - omega[i] * now + phase[i];
            b.putFloat((float) kx[i]).putFloat((float) kz[i]).putFloat((float) (p - 2 * Math.PI * Math.floor(p / (2 * Math.PI)))).putFloat((float) lengths[i]);
        }
        Hulls.put(b, b.position());
        b.position(b.position() + Hulls.BYTES);
        Hulls.speeds(b, x, z, history.dt());
        var f = b.asFloatBuffer();
        f.put(state.strong);
        if (limitsOf[slot] != state.version) f.put(flat ? none : state.limits); else f.position(f.position() + state.limits.length);
        limitsOf[slot] = state.version;
        f.put(flat ? none : state.steep(kx, kz), 0, 2 * SeaState.PLACES * SeaState.PLACES);
        b.position(b.position() + 4 * f.position());
        int shelter = state.shelter.version();
        if (shelterOf[slot] != shelter) b.asIntBuffer().put(state.shelter.cells);
        shelterOf[slot] = shelter;
        b.position(b.position() + 4 * Shelter.SIZE * Shelter.SIZE);
        long before = System.nanoTime();
        near.put(b, slot, of, x, y, z, history.dt(), WaterQuality.ripples.points, WaterQuality.rippleDistance, RainPass.ringing(),
                (px, pz, at) -> flat || Math.abs(at - level) > 0.2 ? 0 : state.heightAt(px, pz, kx, kz, omega, phase, now));
        spentRipples += System.nanoTime() - before;
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), alloc[slot], 0, BYTES);
    }

    /** What this frame makes anew, from what the last one the card is done with has met. */
    private static void needed(int slot, double x, double z) {
        ByteBuffer b = MemoryUtil.memByteBuffer(seen[2] + (long) SEEN * slot, SEEN).order(ByteOrder.nativeOrder());
        Vma.vmaInvalidateAllocation(Vulkan.getAllocator(), seen[1], (long) SEEN * slot, SEEN);
        boolean in = among != 0 || ShadePass.cameraInWater(), any = in || b.getInt(0) != 0, sea = in || b.getInt(4) != 0, close = in || b.getInt(8) != 0;
        b.putInt(0, 0).putInt(4, 0).putInt(8, 0);
        Vma.vmaFlushAllocation(Vulkan.getAllocator(), seen[1], (long) SEEN * slot, SEEN);
        needSea = fresh || sea || ++restSea >= REST;
        needTiles = fresh || any || ++restTiles >= REST + 3;
        needShine = fresh || close || ++restShine >= REST + 6;
        if (needSea) restSea = 0;
        if (needTiles) restTiles = 0;
        if (needShine) { shineAnew |= restShine > 1; restShine = 0; }
        if (!needSea) return;
        int now = firstWas[0];
        if (firstOf != state.version || highOf[0] != (int) Math.floor(x / 8) || highOf[1] != (int) Math.floor(z / 8)) {
            now = quality == WaterQuality.Waves.FLAT ? SQUARES : 0;
            while (now < SQUARES && state.highest(x, z, STEP[now] * quality.spacing * quality.points / 2.0) < 0.01f) now++;
            firstOf = state.version;
            highOf[0] = (int) Math.floor(x / 8);
            highOf[1] = (int) Math.floor(z / 8);
        }
        System.arraycopy(firstWas, 0, firstWas, 1, firstWas.length - 1);
        firstWas[0] = now;
        first = SQUARES;
        for (int f : firstWas) first = Math.min(first, f);
    }

    /** All maps and buffers from the beginning. */
    private static void stale() {
        java.util.Arrays.fill(firstWas, 0);
        firstOf = -1;
        if (limitsOf != null) { java.util.Arrays.fill(limitsOf, -1); java.util.Arrays.fill(shelterOf, -1); }
        near.lost();
    }

    private static void init() {
        int frames = Math.max(1, Renderer.getFramesNum());
        seen = AccelUtil.createBuffer(Vulkan.getAllocator(), (long) SEEN * frames, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
        MemoryUtil.memSet(seen[2], 0, (long) SEEN * frames);
        limitsOf = new int[frames];
        shelterOf = new int[frames];
        none = new float[SeaState.NEAR * SeaState.NEAR + SeaState.FAR * SeaState.FAR];
        stale();
        buffer = new long[frames]; alloc = new long[frames]; ptr = new long[frames];
        for (int i = 0; i < frames; i++) {
            long[] b = AccelUtil.createBuffer(Vulkan.getAllocator(), BYTES, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, true);
            buffer[i] = b[0]; alloc[i] = b[1]; ptr[i] = b[2];
        }
        sum = new ImageStage("wave_map.comp", "wave trains", 0, 1, false, 12, 1, "SUM");
        foam = new ImageStage("wave_map.comp", "foam", 5, 1, false, 20, 1, "FOAM").linear(0, 1, 2, 3).repeating(4);
        shape = new ImageStage("wave_map.comp", "wave shape", 2, 1, false, 12, 1).linear(0, 1);
        tiles = new ImageStage("wave_small.comp", "small waves", 0, 1, false, 8, 1);
        chop = new ImageStage("wave_chop.comp", "short waves", 3, 1, false, 16, 1).linear(1, 2).repeating(0);
        walk = new ImageStage("sea.comp", "sea walk", 8, 7, false, 24, 1).linear(0, 2, 3, 5, 6, 7).repeating(1, 4);
        spray = new ShaderAhead.Stage("spray", () -> new ImageStage("spray.comp", "spray", 8, 1, true, 20, 1).linear(1, 2, 4, 5, 6, 7).repeating(3));
        sprayLay = new ShaderAhead.Stage("spray over the picture", () -> new ImageStage("spray.comp", "spray over the picture", 1, 1, false, 0, 1, "LAY").linear(0));
        spray.ahead();
        sprayLay.ahead();
        light = new ImageStage("water_light.comp", "light through waves", 5, 1, true, 20, 1).linear(0, 2, 3, 4).repeating(1);
        ripple = new ImageStage("ripples.comp", "ripples", 1, 1, false, 12, Ripples.STEPS);
        weave = new ImageStage("foam_lace.comp", "foam pattern", 0, 1, false, 0, 1);
        lace = FarPass.table(LACE_POINTS, LACE_POINTS, VK_FORMAT_R16G16_SFLOAT);
        laced = false;
        smallMap = FarPass.sheets(SMALL_POINTS, SMALL_POINTS, 6, VK_FORMAT_R16G16B16A16_SFLOAT);
        chopMap = FarPass.sheets(CHOP_POINTS, CHOP_POINTS, 2, VK_FORMAT_R16G16_SFLOAT);
    }

    private static float highest() { return quality == WaterQuality.Waves.FLAT ? 0 : state.highest; }

    /** The maps, for the player's choice. */
    private static void layOut() {
        WaterQuality.Waves q = WaterQuality.waves;
        if (q == quality && map != null) return;
        if (map != null) { Vulkan.waitIdle(); drop(raw); drop(map); drop(foams[0]); drop(foams[1]); }
        quality = q;
        raw = FarPass.sheets(q.points, q.points, SQUARES, VK_FORMAT_R16G16B16A16_SFLOAT);
        map = FarPass.sheets(q.points, q.points, SQUARES, VK_FORMAT_R16G16B16A16_SFLOAT);
        for (int i = 0; i < 2; i++) foams[i] = FarPass.sheets(q.points, q.points, SQUARES, VK_FORMAT_R16G16_SFLOAT);
        fresh = foamNew = true;
        stale();
    }

    /** After the first rays, before the shading. */
    static void record(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g) {
        if (!on || failed || !FarPass.ready()) { on = false; return; }
        try (MemoryStack stack = outer.push()) {
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "waves");
            if (hits == null || wide != g.width || high != g.height) {
                if (hits != null) { Vulkan.waitIdle(); drop(hits); }
                hits = FarPass.table(wide = g.width, high = g.height, VK_FORMAT_R32G32B32A32_UINT);
                CloudPass.toGeneral(cb, stack, hits);
            }
            if (fresh) CloudPass.toGeneral(cb, stack, raw, map, smallMap, chopMap, foams[0], foams[1]);
            fresh = false;
            if (!laced) {
                CloudPass.toGeneral(cb, stack, lace);
                weave.record(cb, slot, 0, stack, new long[0], new long[]{lace[2]}, 0, 0, LACE_POINTS, LACE_POINTS, null);
                laced = true;
            }
            long own = address(slot);
            CloudPass.barrier(cb, stack);
            boolean sea = needSea && first < SQUARES;
            int rows = quality.points * (SQUARES - first);
            if (sea) sum.record(cb, slot, 0, stack, new long[0], new long[]{raw[2]}, 0, 0, quality.points, rows, stack.malloc(12).putLong(0, own).putInt(8, first));
            if (needTiles) tiles.record(cb, slot, 0, stack, new long[0], new long[]{smallMap[2]}, 0, 0, SMALL_POINTS, SMALL_POINTS * 3, stack.malloc(8).putLong(0, own));
            if (sea) {
            CloudPass.barrier(cb, stack);
            turn ^= 1;
            foam.record(cb, slot, 0, stack, new long[]{raw[2], foams[turn ^ 1][2], FarPass.weatherView(0), FarPass.weatherView(1), lace[2]}, new long[]{foams[turn][2]}, 0, 0, quality.points, rows,
                    stack.malloc(20).putLong(0, own).putLong(8, FarPass.paramsAddress(slot)).putInt(16, first));
            CloudPass.barrier(cb, stack);
            shape.record(cb, slot, 0, stack, new long[]{raw[2], foams[turn][2]}, new long[]{map[2]}, 0, 0, quality.points, rows, stack.malloc(12).putLong(0, own).putInt(8, first));
            }
            if (needSea && WaterQuality.relief == WaterQuality.Relief.DISPLACEMENT && quality != WaterQuality.Waves.FLAT) {
                if (!sea) CloudPass.barrier(cb, stack);
                chop.record(cb, slot, 0, stack, new long[]{smallMap[2], FarPass.weatherView(0), FarPass.weatherView(1)}, new long[]{chopMap[2]}, 0, 0, CHOP_POINTS, CHOP_POINTS * 2,
                        stack.malloc(16).putLong(0, FarPass.paramsAddress(slot)).putLong(8, own));
            }
            if (needSea || needTiles) CloudPass.barrier(cb, stack);
            ripples(cb, slot, stack, own);
            walk.record(cb, slot, 0, stack, new long[]{map[2], smallMap[2], FarPass.weatherView(0), FarPass.weatherView(1), lace[2], raw[2], skin == null ? lace[2] : skin[skinTurn][2], chopMap[2]}, new long[]{g.view[GBuffer.HIT_T], g.view[GBuffer.BEHIND_T], g.view[GBuffer.NORMAL], g.view[GBuffer.IDS], g.view[GBuffer.MOTION], g.view[GBuffer.SHADE_NORMAL], hits[2]},
                    0, 0, g.width, g.height, stack.malloc(24).putLong(0, FarPass.paramsAddress(slot)).putLong(8, own).putLong(16, AccelUtil.bufferAddress(Vulkan.getVkDevice(), seen[0]) + (long) SEEN * slot));
            var told = VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_HOST_READ_BIT);
            vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_HOST_BIT, 0, told, null, null);
            if (WaterQuality.light && (needShine || shine == null)) shine(cb, slot, stack, own);
        } catch (Throwable t) {
            failed = true;
            on = false;
            Initializer.LOGGER.error("Halcyon: the sea stays flat from now on", t);
        }
    }

    private static void shine(VkCommandBuffer cb, int slot, MemoryStack stack, long own) {
        boolean whole = shine == null || shineAnew;
        shineAnew = false;
        shineTurn ^= 1;
        if (shine == null) CloudPass.toGeneral(cb, stack, shine = FarPass.table(SHINE_POINTS, SHINE_POINTS, 2, VK_FORMAT_R16G16_SFLOAT));
        light.record(cb, slot, 0, stack, new long[]{map[2], smallMap[2], FarPass.weatherView(0), FarPass.weatherView(1), skin == null ? lace[2] : skin[skinTurn][2]}, new long[]{shine[2]}, SkyPass.ubo(slot), 64,
                SHINE_POINTS, whole ? SHINE_POINTS * 2 : SHINE_POINTS * 3 / 2, stack.malloc(20).putLong(0, FarPass.paramsAddress(slot)).putLong(8, own).putInt(16, whole ? 2 : shineTurn));
        CloudPass.barrier(cb, stack);
    }

    private static void ripples(VkCommandBuffer cb, int slot, MemoryStack stack, long own) {
        int points = WaterQuality.ripples.points;
        if (points != skinOf) {
            if (skin != null) { Vulkan.waitIdle(); for (long[] s : skin) drop(s); skin = null; }
            skinOf = points;
            near.forget();
            if (points > 0) {
                skin = new long[][]{FarPass.table(points, points, VK_FORMAT_R16G16B16A16_SFLOAT), FarPass.table(points, points, VK_FORMAT_R16G16B16A16_SFLOAT)};
                CloudPass.toGeneral(cb, stack, skin);
            }
        }
        if (skin == null) return;
        for (int i = 0; i < near.steps(); i++) {
            ripple.record(cb, slot, i, stack, new long[]{skin[skinTurn][2]}, new long[]{skin[skinTurn ^ 1][2]}, 0, 0, points, points, stack.malloc(12).putLong(0, own).putInt(8, i));
            skinTurn ^= 1;
            CloudPass.barrier(cb, stack);
        }
    }

    /** Spray over the picture, once all water in it is drawn. Only in a wind that tears it off. */
    static void spray(VkCommandBuffer cb, int slot, MemoryStack outer, GBuffer g, long colourView) {
        if (!on || failed || !needSea || among == 3 || highest() < 1 || Math.hypot(small.windX(), small.windZ()) < 8) return;
        try (MemoryStack stack = outer.push()) {
            net.vulkanmod.halcyon.prof.CrashRecorder.step(cb, "spray");
            int w = (g.width + 1) / 2, h = (g.height + 1) / 2;
            if (thin == null || w != thinWide || h != thinHigh) {
                if (thin != null) { Vulkan.waitIdle(); drop(thin); }
                thin = FarPass.table(thinWide = w, thinHigh = h, VK_FORMAT_R16G16B16A16_SFLOAT);
                CloudPass.toGeneral(cb, stack, thin);
            }
            long rays = NearAir.raysView();
            CloudPass.barrier(cb, stack);
            spray.get().record(cb, slot, 0, stack, new long[]{g.view[GBuffer.HIT_T], map[2], foams[turn][2], lace[2], SkyPass.transView(), FarPass.airView(), rays != 0 ? rays : FarPass.airView(), FarPass.cloudLight()},
                    new long[]{thin[2]}, SkyPass.ubo(slot), 64, w, h, stack.malloc(20).putLong(0, FarPass.paramsAddress(slot)).putLong(8, address(slot)).putInt(16, rays != 0 ? 1 : 0));
            CloudPass.barrier(cb, stack);
            sprayLay.get().record(cb, slot, 0, stack, new long[]{thin[2]}, new long[]{colourView}, 0, 0, g.width, g.height, null);
            CloudPass.barrier(cb, stack);
        } catch (Throwable t) {
            failed = true;
            Initializer.LOGGER.error("Halcyon: the sea stays flat from now on", t);
        }
    }

    private static void drop(long[] t) {
        if (t == null) return;
        vkDestroyImageView(Vulkan.getVkDevice(), t[2], null);
        Vma.vmaDestroyImage(Vulkan.getAllocator(), t[0], t[1]);
    }

    static void close() {
        if (worker != null) worker.shutdownNow();
        worker = null;
        for (ImageStage s : new ImageStage[]{weave, sum, foam, shape, tiles, chop, walk, ripple, light}) if (s != null) s.close();
        for (ShaderAhead.Stage s : new ShaderAhead.Stage[]{spray, sprayLay}) if (s != null) s.close();
        spray = sprayLay = null;
        weave = sum = foam = shape = tiles = chop = walk = ripple = light = null;
        if (skin != null) for (long[] s : skin) drop(s);
        skin = null;
        skinOf = 0;
        near.forget();
        for (long[] t : new long[][]{raw, map, smallMap, chopMap, hits, lace, thin, shine, foams[0], foams[1]}) drop(t);
        raw = map = smallMap = chopMap = hits = lace = thin = shine = foams[0] = foams[1] = null;
        history.forget();
        if (buffer != null) for (int i = 0; i < buffer.length; i++) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), buffer[i], alloc[i]);
        buffer = null;
        if (seen != null) Vma.vmaDestroyBuffer(Vulkan.getAllocator(), seen[0], seen[1]);
        seen = null;
        of = null;
        from = null;
        state = null;
        on = false;
    }
}
