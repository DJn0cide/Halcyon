package net.vulkanmod.halcyon.rt;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.concurrent.ExecutorService;

/**
 * How much of the wind reaches the open water of the loaded chunks (docs/plans/V2/water.md, "Waves"), in cells of 4 blocks: a roof keeps all of it off, walls and hills the more the closer and higher
 * they stand upwind; and how far it came over water, for waves grow on their way. Looked at with SeaState's scan, worked out on its worker, read by smallwaves.glsl.
 */
final class Shelter {
    static final int SIZE = 128, STEP = 4;
    private static final int NONE = 0, UNKNOWN = 0xFFFF, BASE = 1024;
    /** Cells looked at along each of eight directions; something so many times farther than it is high is not felt. */
    private static final int[] WAY = {1, 2, 3, 5, 8, 12, 18, 27, 40, 60};
    private static final double LEE = 8;
    /** The wind behind something that stands in the water, not on its shore. */
    private static final double AROUND = 0.7;
    /** log2 of the way over water where nobody has looked: a lake, the sea. */
    static final double LAKE = 8, SEA = 11.5;
    private static final double EVERY = 0.5, EASE = 1.5;

    /** By cell modulo SIZE: the level of open water there (top of its block + BASE), the highest thing. */
    private final char[] level = new char[SIZE * SIZE];
    private final short[] high = new short[SIZE * SIZE];
    private final long[] ownerOf = new long[SIZE * SIZE / 16];

    record Map(int x, int z, float[] wind, float[] way, char[] level) {}
    private volatile Map ready;
    private volatile boolean asked;
    private Map to;
    private final float[] wind = new float[SIZE * SIZE], way = new float[SIZE * SIZE];
    private int atX, atZ;
    private boolean changed = true, easing, anew;
    private int age;
    /** Goes up when cells() has something new. */
    private int version;
    int version() { cells(); return version; }
    private double since, askedX, askedZ;

    Shelter() { java.util.Arrays.fill(level, (char) UNKNOWN); java.util.Arrays.fill(ownerOf, Long.MIN_VALUE); }

    /** What a chunk has: 4 x 4 cells. Water counts where a quarter of the cell lies open. */
    void look(LevelChunk c, Heightmap top, BlockPos.MutableBlockPos at) {
        int cx = c.getPos().x, cz = c.getPos().z;
        for (int q = 0; q < 16; q++) {
            int bx = (q & 3) * 4, bz = (q >> 2) * 4, wet = 0, water = 0, most = -BASE;
            for (int i = 0; i < 16; i++) {
                int x = bx + (i & 3), z = bz + (i >> 2), y = top.getFirstAvailable(x, z);
                at.set(c.getPos().getMinBlockX() + x, y - 1, c.getPos().getMinBlockZ() + z);
                if (!c.getFluidState(at).is(FluidTags.WATER)) {       // a lily is no roof
                    if (c.getBlockState(at).blocksMotion() || !c.getFluidState(at.move(0, -1, 0)).is(FluidTags.WATER)) { most = Math.max(most, y); continue; }
                    y--;
                }
                wet++;
                water = Math.max(water, y);
            }
            int o = at(cx * 4 + (q & 3), cz * 4 + (q >> 2));
            char l = (char) (wet >= 4 ? Math.clamp(water + BASE, 1, UNKNOWN - 1) : NONE);
            short h = (short) Math.max(most, wet >= 4 ? water : most);
            if (level[o] != l || high[o] != h) { level[o] = l; high[o] = h; changed = true; }
        }
        ownerOf[chunkAt(cx, cz)] = key(cx, cz);
    }

    /** Once a frame. windX, windZ: where it blows to; sea: the level of the sea. */
    void update(ExecutorService worker, double x, double z, double dt, double windX, double windZ, double sea) {
        since += dt;
        double speed = Math.hypot(windX, windZ), wx = speed < 0.1 ? 1 : windX / speed, wz = speed < 0.1 ? 0 : windZ / speed;
        int nx = Math.floorDiv((int) Math.floor(x), STEP) - SIZE / 2, nz = Math.floorDiv((int) Math.floor(z), STEP) - SIZE / 2;
        boolean away = to == null || Math.abs(nx - to.x) >= 4 || Math.abs(nz - to.z) >= 4, turned = wx * askedX + wz * askedZ < 0.97;
        if (!asked && (away || since > EVERY && (changed || turned))) {
            asked = true;
            changed = false;
            since = 0;
            askedX = wx;
            askedZ = wz;
            char[] l = new char[SIZE * SIZE];
            short[] h = new short[SIZE * SIZE];
            for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) {
                int o = at(nx + i, nz + j), p = j * SIZE + i;
                boolean known = ownerOf[chunkAt(nx + i >> 2, nz + j >> 2)] == key(nx + i >> 2, nz + j >> 2);
                l[p] = known ? level[o] : (char) UNKNOWN;
                h[p] = high[o];
            }
            int seaTop = (int) Math.ceil(sea) + BASE;
            worker.execute(() -> {
                try {
                    float[] a = new float[SIZE * SIZE], b = new float[SIZE * SIZE];
                    measure(l, h, wx, wz, seaTop, a, b);
                    ready = new Map(nx, nz, a, b, l);
                } finally { asked = false; }
            });
        }
        Map m = ready;
        if (m != null && m != to) {
            float[] w = wind.clone(), v = way.clone();
            for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) {       // what was shown moves along; what is new is there at once
                int p = j * SIZE + i, oi = i + m.x - atX, oj = j + m.z - atZ, q = oj * SIZE + oi;
                boolean had = to != null && oi >= 0 && oj >= 0 && oi < SIZE && oj < SIZE && to.level[q] == m.level[p];
                wind[p] = had ? w[q] : m.wind[p];
                way[p] = had ? v[q] : m.way[p];
            }
            to = m;
            easing = anew = true;
            atX = m.x;
            atZ = m.z;
        }
        if (to == null || !easing) return;
        float k = (float) (1 - Math.exp(-dt / EASE)), most = 0;
        for (int p = 0; p < wind.length; p++) {
            float a = to.wind[p] - wind[p], b = to.way[p] - way[p];
            wind[p] += a * k;
            way[p] += b * k;
            most = Math.max(most, Math.max(Math.abs(a), Math.abs(b)));
        }
        if (most > 0.002f) return;
        System.arraycopy(to.wind, 0, wind, 0, wind.length);
        System.arraycopy(to.way, 0, way, 0, way.length);
        easing = false;
        anew = true;
    }

    /** level, high: as above, row by row. wx, wz: the way the wind blows. wind: 0 to 1, way: log2 of blocks. */
    static void measure(char[] level, short[] high, double wx, double wz, int sea, float[] wind, float[] way) {
        double[] share = new double[8];
        int[] dx = new int[8 * WAY.length], dz = new int[8 * WAY.length];
        double sum = 0;
        for (int d = 0; d < 8; d++) {
            double a = Math.PI * d / 4, x = Math.cos(a), z = Math.sin(a), c = Math.max(0, -(x * wx + z * wz));        // from where it comes
            sum += share[d] = 0.04 + c * c;
            for (int s = 0; s < WAY.length; s++) { dx[d * WAY.length + s] = (int) Math.rint(x * WAY[s]); dz[d * WAY.length + s] = (int) Math.rint(z * WAY[s]); }
        }
        for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) {
            int p = j * SIZE + i, l = level[p];
            if (l == NONE || l == UNKNOWN) { wind[p] = l == NONE ? 0 : 1; way[p] = (float) LAKE; continue; }
            double open = l == sea ? SEA : LAKE, all = 0, far = 0;
            int above = high[p] + BASE - l;           // in the cell itself
            double own = above > 0 ? Math.clamp(STEP / 2.0 / (LEE * above), 0.5, 1) : 1;
            for (int d = 0; d < 8; d++) {
                double gets = 1, over = -1;
                for (int s = 0; s < WAY.length; s++) {
                    int x = i + dx[d * WAY.length + s], z = j + dz[d * WAY.length + s], blocks = WAY[s] * STEP;
                    if (x < 0 || z < 0 || x >= SIZE || z >= SIZE || level[z * SIZE + x] == UNKNOWN) { if (over < 0) over = Math.max(open, log2(blocks)); break; }
                    int o = z * SIZE + x, h = high[o] + BASE - l;
                    if (h > 0) gets = Math.min(gets, blocks / (LEE * h));
                    if (over < 0 && level[o] != l) over = log2(blocks - STEP / 2.0);
                    else if (over >= 0 && level[o] == l) {      // the same water goes on behind it: a ship, a pier, an island. Wind and waves close up again
                        gets = Math.max(gets, AROUND);
                        over = Math.max(over, log2(blocks) - 1.5);
                    }
                }
                if (over < 0) over = Math.max(open, 8);
                all += share[d] * Math.min(gets, own);
                far += share[d] * over;
            }
            wind[p] = (float) (all / sum);
            way[p] = (float) (far / sum);
        }
    }

    private static double log2(double v) { return Math.log(v) / Math.log(2); }

    /** shelterAt in waves.glsl. */
    void put(java.nio.ByteBuffer b, double x, double y, double z) {
        b.putFloat(to == null ? -1e6f : (float) (x / STEP - atX - 0.5)).putFloat((float) (z / STEP - atZ - 0.5)).putFloat(1f / STEP).putFloat((float) y);
    }

    final int[] cells = new int[SIZE * SIZE];
    /** shelter in waves.glsl. */
    int[] cells() {
        if (version > 0 && !anew && !(easing && (++age & 3) == 0)) return cells;
        anew = false;
        version++;
        for (int p = 0; p < cells.length; p++) cells[p] = to == null ? UNKNOWN << 16 : to.level[p] << 16 | Math.round(Math.clamp(way[p], 0, 12) * 21) << 8 | Math.round(Math.clamp(wind[p], 0, 1) * 255);
        return cells;
    }

    /** At the middle of the map, for the overlay; below 0: no open water. */
    float here() { int p = SIZE / 2 * SIZE + SIZE / 2; return to == null || to.level[p] == NONE || to.level[p] == UNKNOWN ? -1 : wind[p]; }

    private static int at(int i, int j) { return (j & SIZE - 1) * SIZE + (i & SIZE - 1); }
    private static int chunkAt(int cx, int cz) { return (cz & SIZE / 4 - 1) * (SIZE / 4) + (cx & SIZE / 4 - 1); }
    private static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xFFFFFFFFL; }
}
