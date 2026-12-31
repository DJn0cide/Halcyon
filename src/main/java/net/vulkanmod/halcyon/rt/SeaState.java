package net.vulkanmod.halcyon.rt;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.vulkanmod.halcyon.api.WaterSource;

import java.util.concurrent.ExecutorService;

/**
 * What the sea around the camera is like (docs/plans/V2/water.md, "Waves"): how high each wave train is on places 2,048 blocks apart, and how high waves may get at all, from the planet and,
 * close by, from the loaded chunks: what stands in the water or on it calms the sea around it. No Vulkan here: {@link WavePass} brings it to the card.
 */
final class SeaState {
    static final int TRAINS = WaterSource.TRAINS, PLACES = 6, NEAR = 64, FAR = 128, NEAR_STEP = 8, FAR_STEP = 64;
    /** Blocks of height the limit may rise a block of way: calm water at a pier is a full sea 24 blocks farther. */
    private static final double RISE = 0.625;
    /** Blocks of height a second: nothing jumps when a chunk arrives or somebody builds. */
    private static final double EASE = 1.5;
    private static final int SCANS = 2, DEEP = 113;

    /** Strengths [place z][place x][train]; limits near [z][x], then far. */
    final float[] strong = new float[PLACES * PLACES * TRAINS], limits = new float[NEAR * NEAR + FAR * FAR];
    /** World places and points where the grids begin. */
    int placeX, placeZ, nearX, nearZ;
    double farX = Double.NaN, farZ;
    float highest;
    /** Goes up with every change of the limits. */
    int version;
    private int frame;
    /** The source knows what is calm: the chunks are only looked at for the wind's shelter. */
    private boolean toldOf;

    private record Slot(long slot, int x, int z, float[] strong) {}
    private volatile Slot first, second;
    private volatile float[] farReady;
    private volatile double farReadyX, farReadyZ;
    private boolean farAsked, placed;
    private volatile boolean asked;
    private double shiftAsked = Double.NaN;

    /** Of the loaded chunks, by place modulo NEAR: the limit there, NaN: not known; which chunk it was of. */
    private final float[] own = new float[NEAR * NEAR];
    private final long[] ownOf = new long[NEAR * NEAR / 4];
    private final float[] goal = new float[NEAR * NEAR], wanted = new float[PLACES * PLACES * TRAINS];
    private float[] feel;
    /** Off while the player wants a flat sea. */
    boolean drawn = true;
    private int cursor, scans;
    private double[] windWas;            // the wind that wanted was reckoned from, when one holds everywhere
    long spentStrengths, spentLimits, spentScan;         // for WavePass' log, ns; the scan is part of the limits
    final Shelter shelter = new Shelter();

    SeaState() {
        java.util.Arrays.fill(own, Float.NaN);
        java.util.Arrays.fill(ownOf, Long.MIN_VALUE);
    }

    /** Once a frame. wind: x, z, roughness that hold everywhere, or null: those of the world. */
    void update(ClientLevel level, WaterSource source, ExecutorService worker, double x, double z, double dt, double[] wind) {
        long a = System.nanoTime();
        strengths(source, worker, x, z, dt, wind);
        long b = System.nanoTime();
        limits(level, source, worker, x, z, dt);
        long c = System.nanoTime();
        spentStrengths += b - a;
        spentLimits += c - b;
    }

    private void strengths(WaterSource source, ExecutorService worker, double x, double z, double dt, double[] wind) {
        int px = (int) Math.floor(x / WaterSource.PLACE) - 2, pz = (int) Math.floor(z / WaterSource.PLACE) - 2;
        boolean moved = !placed || px != placeX || pz != placeZ, near = placed && Math.abs(px - placeX) < PLACES && Math.abs(pz - placeZ) < PLACES;
        float[] to = wanted;
        if (wind != null) {
            if (moved || !java.util.Arrays.equals(wind, windWas)) for (int i = 0; i < PLACES * PLACES; i++) {
                double far = wind[5] <= 0 ? 0 : Math.hypot((px + i % PLACES) * WaterSource.PLACE - wind[3], (pz + i / PLACES) * WaterSource.PLACE - wind[4]) / wind[5], in = 0.1 + 0.9 * Math.clamp(1.5 - far, 0, 1);
                source.strengths(wind[0] * in, wind[1] * in, wind[2], to, i * TRAINS);
            }
            windWas = wind.clone();
        } else {
            windWas = null;
            double t = source.seconds() / WaterSource.SLOT, shift = source.shift();
            long slot = (long) Math.floor(t);
            Slot a = first, b = second;
            boolean good = a != null && b != null && a.x == px && a.z == pz && a.slot == slot && Math.abs(shift - shiftAsked) < 5;
            if (!good && !asked) {
                asked = true;
                shiftAsked = shift;
                worker.execute(() -> {
                    try {
                        Slot p = ask(source, slot, shift, px, pz);
                        second = ask(source, slot + 1, shift, px, pz);
                        first = p;
                    } finally { asked = false; }
                });
            }
            if (a == null || b == null || a.x != px || a.z != pz) {
                if (!near) { placed = false; java.util.Arrays.fill(strong, 0); placeX = px; placeZ = pz; }
                return;                       // the old ones go on where they are
            }
            float f = (float) Math.clamp(t - a.slot, 0, 1);
            for (int i = 0; i < to.length; i++) to[i] = a.strong[i] + (b.strong[i] - a.strong[i]) * f;
        }
        if (moved && near) {                 // what was shown moves along
            float[] old = strong.clone();
            for (int j = 0; j < PLACES; j++) for (int i = 0; i < PLACES; i++) {
                int oi = i + px - placeX, oj = j + pz - placeZ;
                boolean had = oi >= 0 && oj >= 0 && oi < PLACES && oj < PLACES;
                System.arraycopy(had ? old : to, had ? (oj * PLACES + oi) * TRAINS : (j * PLACES + i) * TRAINS, strong, (j * PLACES + i) * TRAINS, TRAINS);
            }
        }
        float k = near ? (float) (1 - Math.exp(-dt / 4)) : 1;
        for (int i = 0; i < to.length; i++) strong[i] += (to[i] - strong[i]) * k;
        placeX = px;
        placeZ = pz;
        placed = true;
    }

    private static Slot ask(WaterSource source, long slot, double shift, int px, int pz) {
        float[] s = new float[PLACES * PLACES * TRAINS];
        for (int j = 0; j < PLACES; j++) for (int i = 0; i < PLACES; i++) source.strengths(slot, shift, px + i, pz + j, s, (j * PLACES + i) * TRAINS);
        return new Slot(slot, px, pz, s);
    }

    private void limits(ClientLevel level, WaterSource source, ExecutorService worker, double x, double z, double dt) {
        float[] r = farReady;
        if (r != null) {
            System.arraycopy(r, 0, limits, NEAR * NEAR, r.length);
            farX = farReadyX;
            farZ = farReadyZ;
            farReady = null;
            farAsked = false;
            changed();
        }
        if (!farAsked && (Double.isNaN(farX) || Math.abs(x - farX - FAR * FAR_STEP / 2.0) > 512 || Math.abs(z - farZ - FAR * FAR_STEP / 2.0) > 512)) {
            farAsked = true;
            double cx = Math.floor(x / 512) * 512 - FAR * FAR_STEP / 2.0, cz = Math.floor(z / 512) * 512 - FAR * FAR_STEP / 2.0;
            worker.execute(() -> {
                float[] f = new float[FAR * FAR];
                source.limits(cx, cz, FAR_STEP, FAR, f);
                farReadyX = cx;
                farReadyZ = cz;
                farReady = f;
            });
        }
        long n = System.nanoTime();
        scan(level, source, x, z);
        spentScan += System.nanoTime() - n;
        toldOf = false;
        if (feel == null) feel = new float[NEAR * NEAR];
        int fx = Math.floorDiv((int) Math.floor(x), NEAR_STEP) - NEAR / 2, fz = Math.floorDiv((int) Math.floor(z), NEAR_STEP) - NEAR / 2;
        if (drawn && (toldOf = source.calm(fx, fz, NEAR, feel))) {       // things float on these waves: exactly those are drawn
            if (fx == nearX && fz == nearZ && java.util.Arrays.equals(feel, 0, feel.length, limits, 0, feel.length)) return;
            System.arraycopy(feel, 0, limits, 0, feel.length);
            nearX = fx;
            nearZ = fz;
            changed();
            return;
        }
        int nx = Math.floorDiv((int) Math.floor(x), NEAR_STEP) - NEAR / 2, nz = Math.floorDiv((int) Math.floor(z), NEAR_STEP) - NEAR / 2;
        boolean jumped = Math.abs(nx - nearX) > NEAR / 2 || Math.abs(nz - nearZ) > NEAR / 2;
        int dx = nx - nearX, dz = nz - nearZ;
        if (dx != 0 || dz != 0 || (frame++ & 7) == 0) {       // what is wanted, now and then; what is shown goes there each frame
        for (int j = 0; j < NEAR; j++) for (int i = 0; i < NEAR; i++) {
            float v = own[at(nx + i, nz + j)];
            goal[j * NEAR + i] = ownOf[chunkAt(nx + i >> 1, nz + j >> 1)] != key(nx + i >> 1, nz + j >> 1) || Float.isNaN(v) ? far((nx + i + 0.5) * NEAR_STEP, (nz + j + 0.5) * NEAR_STEP) : v;
        }
        widen(goal);
        calm(goal);
        }
        if (dx != 0 || dz != 0 || jumped) {
            float[] old = java.util.Arrays.copyOf(limits, NEAR * NEAR);
            for (int j = 0; j < NEAR; j++) for (int i = 0; i < NEAR; i++) {
                int oi = i + dx, oj = j + dz;
                limits[j * NEAR + i] = !jumped && oi >= 0 && oj >= 0 && oi < NEAR && oj < NEAR ? old[oj * NEAR + oi] : goal[j * NEAR + i];
            }
            nearX = nx;
            nearZ = nz;
            changed();
        }
        if (java.util.Arrays.equals(goal, 0, goal.length, limits, 0, goal.length)) return;
        float most = (float) (EASE * dt);
        for (int i = 0; i < NEAR * NEAR; i++) limits[i] += Math.clamp(goal[i] - limits[i], -most, most);
        changed();
    }

    private void changed() {
        version++;
        highest = 0;
        for (float v : limits) highest = Math.max(highest, v);
    }

    /** The highest limit within so many blocks of a place, seen on the grids: never too low. */
    float highest(double x, double z, double reach) {
        double u = x / NEAR_STEP - nearX, v = z / NEAR_STEP - nearZ, r = reach / NEAR_STEP + 2;
        float most = 0;
        for (int j = (int) Math.max(0, v - r); j <= Math.min(NEAR - 1, v + r); j++) for (int i = (int) Math.max(0, u - r); i <= Math.min(NEAR - 1, u + r); i++) most = Math.max(most, limits[j * NEAR + i]);
        if (Double.isNaN(farX) || Math.min(Math.min(u, NEAR - u), Math.min(v, NEAR - v)) - r > 6) return most;         // all of it lies where only the near grid counts
        u = (x - farX) / FAR_STEP;
        v = (z - farZ) / FAR_STEP;
        r = reach / FAR_STEP + 2;
        for (int j = (int) Math.max(0, v - r); j <= Math.min(FAR - 1, v + r); j++) for (int i = (int) Math.max(0, u - r); i <= Math.min(FAR - 1, u + r); i++) most = Math.max(most, limits[NEAR * NEAR + j * FAR + i]);
        return most;
    }

    /** What stands in the water may reach the edge of its cell: the cells beside it are calm, too. */
    static void widen(float[] g) {
        float[] was = java.util.Arrays.copyOf(g, NEAR * NEAR);
        for (int j = 0; j < NEAR; j++) for (int i = 0; i < NEAR; i++) {
            if (was[j * NEAR + i] > 0) continue;
            for (int b = Math.max(0, j - 1); b <= Math.min(NEAR - 1, j + 1); b++) for (int a = Math.max(0, i - 1); a <= Math.min(NEAR - 1, i + 1); a++) g[b * NEAR + a] = 0;
        }
    }

    /** A limit rises from what is calm no faster than RISE a block: twice over the grid, once from each corner. */
    static void calm(float[] g) {
        float side = (float) (RISE * NEAR_STEP), slant = side * 1.41421f;
        for (int j = 0; j < NEAR; j++) for (int i = 0; i < NEAR; i++) {
            float v = g[j * NEAR + i];
            if (i > 0) v = Math.min(v, g[j * NEAR + i - 1] + side);
            if (j > 0) {
                v = Math.min(v, g[(j - 1) * NEAR + i] + side);
                if (i > 0) v = Math.min(v, g[(j - 1) * NEAR + i - 1] + slant);
                if (i < NEAR - 1) v = Math.min(v, g[(j - 1) * NEAR + i + 1] + slant);
            }
            g[j * NEAR + i] = v;
        }
        for (int j = NEAR - 1; j >= 0; j--) for (int i = NEAR - 1; i >= 0; i--) {
            float v = g[j * NEAR + i];
            if (i < NEAR - 1) v = Math.min(v, g[j * NEAR + i + 1] + side);
            if (j < NEAR - 1) {
                v = Math.min(v, g[(j + 1) * NEAR + i] + side);
                if (i < NEAR - 1) v = Math.min(v, g[(j + 1) * NEAR + i + 1] + slant);
                if (i > 0) v = Math.min(v, g[(j + 1) * NEAR + i - 1] + slant);
            }
            g[j * NEAR + i] = v;
        }
    }

    /** The limit at a place, as limitAt in wave_map.comp. */
    double limitAt(double x, double z) {
        double u = x / NEAR_STEP - nearX - 0.5, v = z / NEAR_STEP - nearZ - 0.5, in = Math.clamp(Math.min(Math.min(u, NEAR - 1 - u), Math.min(v, NEAR - 1 - v)) / 4, 0, 1), away = in >= 1 ? 0 : far(x, z);
        if (in <= 0) return away;
        int i = (int) Math.clamp(u, 0, NEAR - 1.001), j = (int) Math.clamp(v, 0, NEAR - 1.001), o = j * NEAR + i;
        double fu = Math.clamp(u, 0, NEAR - 1.001) - i, fv = Math.clamp(v, 0, NEAR - 1.001) - j;
        return away + ((limits[o] * (1 - fu) + limits[o + 1] * fu) * (1 - fv) + (limits[o + NEAR] * (1 - fu) + limits[o + NEAR + 1] * fu) * fv - away) * in;
    }

    /** How high the surface stands over the flat level at a place, as wave_map.comp makes it: the water's points have moved aside, so the one that is there now is looked for. */
    double heightAt(double x, double z, double[] kx, double[] kz, double[] omega, double[] phase, double now) {
        double limit = limitAt(x, z);
        if (limit < 0.01 || !placed) return 0;
        double[] s = new double[3];
        double qx = x, qz = z;
        for (int n = 0; n < 4; n++) {
            sum(qx, qz, kx, kz, omega, phase, now, s);
            if (n < 3) { qx = x - s[1]; qz = z - s[2]; }
        }
        return Math.tanh(s[0] * 2 / limit) * limit / 2;
    }
    private void sum(double x, double z, double[] kx, double[] kz, double[] omega, double[] phase, double now, double[] out) {
        double u = Math.clamp(x / WaterSource.PLACE - placeX, 0, PLACES - 1.001), v = Math.clamp(z / WaterSource.PLACE - placeZ, 0, PLACES - 1.001);
        int at = ((int) v * PLACES + (int) u) * TRAINS;
        double fu = u - (int) u, fv = v - (int) v, h = 0, sx = 0, sz = 0;
        for (int i = 0; i < TRAINS; i++) {
            double s = (strong[at + i] * (1 - fu) + strong[at + TRAINS + i] * fu) * (1 - fv) + (strong[at + PLACES * TRAINS + i] * (1 - fu) + strong[at + PLACES * TRAINS + TRAINS + i] * fu) * fv;
            if (s < 1e-3) continue;
            double p = kx[i] * x + kz[i] * z - omega[i] * now + phase[i], k = Math.hypot(kx[i], kz[i]), side = -s * Math.sin(p) / k;
            h += s * Math.cos(p);
            sx += kx[i] * side;
            sz += kz[i] * side;
        }
        out[0] = h; out[1] = sx; out[2] = sz;
    }

    /** Middle of the highest third of the waves around the camera, and the limit there. */
    double height() { double e = 0; for (int i = 0; i < TRAINS; i++) { float a = strong[(2 * PLACES + 2) * TRAINS + i]; e += a * a; } return Math.min(4 * Math.sqrt(e / 2), limit()); }
    float limit() { return limits[NEAR / 2 * NEAR + NEAR / 2]; }
    /** steep in waves.glsl: of each place the variance of the slopes of all trains, and the middle of the highest third of its waves. */
    float[] steep(double[] kx, double[] kz) {
        if (steepX == placeX && steepZ == placeZ && (++steepAge & 7) != 0) return steep;       // the wind takes seconds to change them
        steepX = placeX;
        steepZ = placeZ;
        for (int p = 0; p < PLACES * PLACES; p++) {
            double v = 0, e = 0;
            for (int i = 0; i < TRAINS; i++) { double a = strong[p * TRAINS + i]; v += a * a * (kx[i] * kx[i] + kz[i] * kz[i]) / 2; e += a * a; }
            steep[2 * p] = (float) v;
            steep[2 * p + 1] = (float) (4 * Math.sqrt(e / 2));
        }
        return steep;
    }
    private final float[] steep = new float[2 * PLACES * PLACES];
    private int steepX = Integer.MIN_VALUE, steepZ, steepAge;

    private float far(double x, double z) {
        if (Double.isNaN(farX)) return 0;
        double u = Math.clamp((x - farX) / FAR_STEP, 0, FAR - 1.001), v = Math.clamp((z - farZ) / FAR_STEP, 0, FAR - 1.001);
        int i = (int) u, j = (int) v, o = NEAR * NEAR + j * FAR + i;
        double fu = u - i, fv = v - j;
        return (float) ((limits[o] * (1 - fu) + limits[o + 1] * fu) * (1 - fv) + (limits[o + FAR] * (1 - fu) + limits[o + FAR + 1] * fu) * fv);
    }

    private static int at(int i, int j) { return (j & NEAR - 1) * NEAR + (i & NEAR - 1); }
    private static int chunkAt(int cx, int cz) { return (cz & NEAR / 2 - 1) * (NEAR / 2) + (cx & NEAR / 2 - 1); }
    private static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xFFFFFFFFL; }

    /** Some loaded chunks a frame, each again every few seconds, those nobody has looked at first. */
    private void scan(ClientLevel level, WaterSource source, double x, double z) {
        int cx = (int) Math.floor(x) >> 4, cz = (int) Math.floor(z) >> 4, half = NEAR / 4 - 1, side = 2 * half + 1, left = SCANS, sea = (int) Math.floor(source.level());
        boolean idle = toldOf && (++scans & 1) != 0;             // only what is new
        for (int n = 0; n < 96 && left > 0; n++) {
            cursor = (cursor + 1) % (side * side);
            int x1 = cx - half + cursor % side, z1 = cz - half + cursor / side;
            boolean known = ownOf[chunkAt(x1, z1)] == key(x1, z1);
            if (known && (idle || n >= SCANS && left < SCANS || toldOf && left < SCANS)) continue;
            LevelChunk c = level.getChunkSource().getChunk(x1, z1, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
            if (c == null || c.isEmpty()) continue;
            look(c, source, sea);
            left--;
        }
    }

    private void look(LevelChunk c, WaterSource source, int sea) {
        int x0 = c.getPos().x * 2, z0 = c.getPos().z * 2;
        var top = c.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE);
        var at = new BlockPos.MutableBlockPos();
        if (!toldOf) for (int q = 0; q < 4; q++) {
            int bx = (q & 1) * 8, bz = (q >> 1) * 8, depth = DEEP;
            for (int i = 0; i < 64 && depth > 0; i++) if (top.getFirstAvailable(bx + (i & 7), bz + (i >> 3)) != sea + 1) depth = 0;       // it stands above the water, or there is none
            for (int i = 0; i < 4 && depth > 0; i++) {
                int px = c.getPos().getMinBlockX() + bx + 2 + (i & 1) * 4, pz = c.getPos().getMinBlockZ() + bz + 2 + (i >> 1) * 4, d = 0;
                while (d < depth && c.getFluidState(at.set(px, sea - d, pz)).is(FluidTags.WATER)) d++;
                depth = d;
            }
            own[at(x0 + (q & 1), z0 + (q >> 1))] = (float) source.limit(depth);
        }
        ownOf[chunkAt(c.getPos().x, c.getPos().z)] = key(c.getPos().x, c.getPos().z);
        shelter.look(c, top, at);
    }
}
