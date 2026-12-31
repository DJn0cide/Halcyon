package net.vulkanmod.halcyon.rt;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.ByteBuffer;

/**
 * What the ripples around the eye are made of (docs/plans/V2/water.md, "Ripples and wakes"; ripples.comp): which columns of blocks hold open water and how high it stands, and what moves through it.
 * Drawn only, each client its own.
 */
final class Ripples {
    /** Columns the shader has room for, a side (COLUMNS in waves.glsl), and bodies a frame. */
    static final int COLUMNS = 128, MOST = 64, BYTES = 4 * 16 + 3 * 16 * MOST + 4 * COLUMNS * COLUMNS;
    /** Steps a frame at most, and how far a wave may run in one, in points: further and it blows up. */
    static final int STEPS = 4;
    private static final double FAST = 2.2, STRIDE = 0.55;
    /** How much of the water a body takes the place of shows as a wave. */
    private static final double PUSH = 0.4;
    /** Blocks looked at in a frame, about. */
    private static final int LOOKS = 1000;
    static final int OPEN = 1 << 20;
    /** Dev: a boat and a swimmer that are not there go round before the eye. */
    private static final boolean TEST = Boolean.getBoolean("halcyon.rippleTest");

    interface Waves { double at(double x, double z, double level); }

    private static final class Body { double x, z, deep; int seen; }

    private final int[] column = new int[COLUMNS * COLUMNS];
    private final Int2ObjectOpenHashMap<Body> bodies = new Int2ObjectOpenHashMap<>();
    private final float[] rows = new float[12 * MOST];
    private int count, frame, cursor, cornerX, cornerZ, wet;
    private boolean anew = true, known;
    private int version;             // goes up when a column changes or the square moves
    private int[] written = new int[0];       // which one each frame in flight has
    private long clock;
    private int steps;
    private double turned;
    /** Seconds since something last moved the water: after REST of them the last wave has run out (still in ripples.comp), and nothing is worked out or looked up until the next. */
    private double quiet = REST;
    private static final double REST = 20;

    /** The runs of ripples.comp this frame wants; 0: there is no water close by, or time stands still. */
    int steps() { return steps; }
    void forget() { quiet = REST; anew = true; known = false; bodies.clear(); java.util.Arrays.fill(column, 0); wet = 0; version++; }
    void lost() { java.util.Arrays.fill(written, -1); }

    static int code(double height, boolean open) { return Math.clamp(Math.round((height + 1024) * 64), 1, OPEN - 1) | (open ? OPEN : 0); }
    static double height(int code) { return (code & OPEN - 1) / 64.0 - 1024; }
    /** Steps for so many seconds on points so far apart. */
    static int stepsFor(double dt, double apart) { return dt <= 0 ? 0 : (int) Math.clamp(Math.ceil(FAST * dt / (STRIDE * apart)), 1, STEPS); }

    /** Once a frame. dt: seconds since the last; points, reach: the player's choice. */
    void put(ByteBuffer b, int slot, ClientLevel level, double x, double y, double z, double dt, int points, int reach, float rain, Waves waves) {
        int start = b.position(), side = 2 * reach, cx = Mth.floor(x) - reach, cz = Mth.floor(z) - reach, dx = cx - cornerX, dz = cz - cornerZ;
        if (TEST) { long n = System.nanoTime(); dt = clock == 0 ? 0 : Math.min((n - clock) * 1e-9, 0.25); clock = n; }
        if (points == 0) { steps = 0; forget(); b.position(start + BYTES); b.putFloat(start + 8, 0); return; }
        if (Math.abs(dx) >= side || Math.abs(dz) >= side) forget();
        look(level, cx, cz, side, y);
        if (dx != 0 || dz != 0) version++;
        cornerX = cx;
        cornerZ = cz;
        if (written.length <= slot) { int was = written.length; written = java.util.Arrays.copyOf(written, slot + 1); java.util.Arrays.fill(written, was, slot + 1, -1); }
        double apart = (double) side / points;
        gather(level, x, y, z, reach, Math.max(1.5 * apart, 0.15), dt, waves);
        quiet = count > 0 || rain > 0 ? 0 : quiet + dt;
        boolean rests = wet == 0 || quiet >= REST;
        steps = rests ? 0 : stepsFor(dt, apart);
        if (rests) anew = true;
        double step = steps == 0 ? 0 : Math.min(dt / steps, STRIDE * apart / FAST);
        b.putFloat((float) (x - cx)).putFloat((float) (z - cz)).putFloat(rests ? 0 : (float) apart).putFloat(1f / side);
        b.putFloat((float) step).putFloat(rain).putFloat(count).putFloat(frame & 0xFFFF);
        int per = points / side;           // the square goes on by whole blocks, so by whole points
        b.putInt(dx * per).putInt(dz * per).putInt(anew ? 1 : 0).putInt(points);
        b.putInt(0).putInt(0).putInt(0).putInt(0);
        for (int i = 0; i < 12 * count; i++) b.putFloat(rows[i]);
        b.position(start + BYTES - 4 * COLUMNS * COLUMNS);
        if (written[slot] != version) for (int j = 0; j < side; j++) {
            int at = b.position() + 4 * j * COLUMNS;
            for (int i = 0; i < side; i++) b.putInt(at + 4 * i, column[index(cx + i, cz + j)]);
        }
        written[slot] = version;
        b.position(start + BYTES);
        if (steps > 0) anew = false;
        frame++;
    }

    private static int index(int x, int z) { return (z & COLUMNS - 1) * COLUMNS + (x & COLUMNS - 1); }

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int looked;
    private ClientLevel of;

    /** Columns new in the square at once, the others by turns: blocks are placed and broken. */
    private void look(ClientLevel level, int cx, int cz, int side, double y) {
        int dx = cx - cornerX, dz = cz - cornerZ;
        if (level != of) { forget(); of = level; }
        boolean all = !known;
        known = true;
        chunk = null;
        looked = 0;
        if (all || dx != 0 || dz != 0) for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) {
            if (all || i + dx < 0 || i + dx >= side || j + dz < 0 || j + dz >= side) set(level, cx + i, cz + j, y);
        }
        if (all) { wet = 0; for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) if (column[index(cx + i, cz + j)] != 0) wet++; }
        else if (dx != 0 || dz != 0) wet = Math.max(wet, 1);
        for (int k = 0; k < side * side && looked < LOOKS; k++) {
            if (cursor >= side * side) { cursor = 0; wet = found; found = 0; }
            int c = cursor++;
            set(level, cx + c % side, cz + c / side, y);
            if (column[index(cx + c % side, cz + c / side)] != 0) found++;
        }
    }
    private int found;
    private LevelChunk chunk;

    private void set(ClientLevel level, int x, int z, double y) {
        if (chunk == null || chunk.getPos().x != x >> 4 || chunk.getPos().z != z >> 4 || chunk.getLevel() != level) chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        looked += 2;
        int c = chunk == null ? 0 : water(chunk, x, z, Mth.floor(y)), at = index(x, z);
        if (column[at] != c) { column[at] = c; version++; }
        if (chunk != null && chunk.isEmpty()) chunk = null;
    }

    /** The water the sky sees, through leaves, too; under a roof the first that lies open below the eye's height. */
    private int water(LevelChunk c, int x, int z, int eye) {
        int top = c.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getFirstAvailable(x & 15, z & 15) - 1;
        boolean roofed = top > eye + 4;
        int y = roofed ? eye + 4 : top;
        boolean over = c.getFluidState(pos.set(x, y + 1, z)).is(FluidTags.WATER);
        for (int k = 0; k < 20; k++, y--) {
            looked++;
            var fluid = c.getFluidState(pos.set(x, y, z));
            if (fluid.is(FluidTags.WATER)) {
                if (!over) return code(y + fluid.getOwnHeight(), !roofed && k < 2);
                continue;
            }
            over = false;
            if (!roofed) { var s = c.getBlockState(pos); if (s.blocksMotion() && !s.is(BlockTags.LEAVES)) return 0; }
        }
        return 0;
    }

    /** How deep a body stands in the water: the part in its upper block, nothing once it has gone far under. */
    static double deep(double surface, double feet, double high) {
        double in = Math.clamp(surface - feet, 0, Math.min(high, 1)), under = surface - feet - high;
        return in * Math.clamp(1 - under / 0.7, 0, 1);
    }

    private void gather(ClientLevel level, double x, double y, double z, int reach, double least, double dt, Waves waves) {
        count = 0;
        float part = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        for (Entity e : level.entitiesForRendering()) {
            if (e.isSpectator() || e.isPassenger() || e.isRemoved() || Math.abs(e.getX() - x) > reach - 1 || Math.abs(e.getZ() - z) > reach - 1 || Math.abs(e.getY() - y) > 2 * reach) continue;
            double px = Mth.lerp(part, e.xOld, e.getX()), py = Mth.lerp(part, e.yOld, e.getY()), pz = Mth.lerp(part, e.zOld, e.getZ());
            double wide = Math.max(e.getBbWidth() / 2, least), length = wide, yaw = 0;
            if (e instanceof Boat) { length = Math.max(1.1, least); wide = Math.max(0.6, least); yaw = Math.toRadians(e.getViewYRot(part) + 90); }
            else if (e instanceof LivingEntity l && l.isVisuallySwimming()) { length = Math.max(0.9, least); yaw = Math.toRadians(l.yBodyRot + 90); }
            body(e.getId(), px, py, pz, e.getBbHeight(), length, wide, yaw, waves);
        }
        if (TEST) {
            turned += dt;
            for (int k = 0; k < 2; k++) {
                double r = k == 0 ? 9 : 4, a = turned * (k == 0 ? 7.0 : 2.0) / r + k, px = x + r * Math.cos(a), pz = z + r * Math.sin(a);
                int c = column[index(Mth.floor(px), Mth.floor(pz))];
                if (c != 0) body(-1 - k, px, height(c) - (k == 0 ? 0.4 : 1), pz, 1.2, k == 0 ? 1.1 : 0.3, k == 0 ? 0.6 : 0.3, a + Math.PI / 2, waves);
            }
        }
        if ((frame & 63) == 0) bodies.values().removeIf(v -> frame - v.seen > 2);
    }

    private void body(int id, double x, double y, double z, double high, double length, double wide, double yaw, Waves waves) {
        int c = column[index(Mth.floor(x), Mth.floor(z))];
        double level = c == 0 ? 0 : height(c), deep = c == 0 ? 0 : deep(level + waves.at(x, z, level), y, high);
        Body b = bodies.get(id);
        boolean known = b != null && frame - b.seen <= 2 && Math.abs(b.x - x) < 3 && Math.abs(b.z - z) < 3;
        if (b == null) bodies.put(id, b = new Body());
        if (known && count < MOST && c != 0 && (deep > 0 || b.deep > 0) && Math.abs(b.x - x) + Math.abs(b.z - z) + Math.abs(b.deep - deep) > 1e-4) {
            float[] r = rows;
            int o = 12 * count++;
            r[o] = (float) (x - cornerX); r[o + 1] = (float) (z - cornerZ); r[o + 2] = (float) (b.x - cornerX); r[o + 3] = (float) (b.z - cornerZ);
            r[o + 4] = (float) length; r[o + 5] = (float) wide; r[o + 6] = (float) (level + 1024); r[o + 7] = (float) PUSH;
            r[o + 8] = (float) Math.cos(yaw); r[o + 9] = (float) Math.sin(yaw); r[o + 10] = (float) deep; r[o + 11] = (float) b.deep;
        }
        b.x = x; b.z = z; b.deep = deep; b.seen = frame;
    }
}
