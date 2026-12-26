package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.levelgen.Heightmap;
import net.vulkanmod.halcyon.api.WeatherSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lightning (docs/plans/V2/rain.md): the game's own bolts, and farther off the strikes of storms, which are only seen and heard. Those are a function of place and time, the same for
 * everyone. Their light is laid over the picture after everything that collects frames (cloud_lay.comp, flash.comp), so it comes and goes in one frame. Render thread.
 */
final class Lightning {
    private static final int CELL = 4096, SLOT = 4, REACH = 2;                     // blocks a cell, seconds a slot, cells to every side that are asked (some 10 km)
    private static final int SIDE = 2 * REACH + 1, TRIES = 3;                       // places of a cell tried for one that lies in the storm
    private static final float CHANCE = 0.35f;                                      // of a strike in a cell in a slot: a storm all around strikes 0.8 times a second
    private static final double NEAR = 200;                                         // closer than this the server strikes, with damage
    private static final float SOUND = 340, LASTS = 0.6f;

    /** A strike: where, its ground and the foot of its cloud, when by the world's clock, whether a bolt reaches the ground and is ours to draw. */
    private static final class Strike {
        final double x, z, ground, foot, at;
        final int seed;
        final boolean bolt;
        long fired;                                                                  // nanoTime, 0: not yet
        boolean heard;
        Strike(double x, double z, double ground, double foot, double at, int seed, boolean bolt) {
            this.x = x; this.z = z; this.ground = ground; this.foot = foot; this.at = at; this.seed = seed; this.bolt = bolt;
        }
    }

    private static final List<Strike> strikes = new ArrayList<>();
    private static final Set<Integer> seen = new HashSet<>();
    private static final float[] air = new float[WeatherSource.VALUES];
    private static ClientLevel of;
    private static long planned = Long.MIN_VALUE;                                    // the slot whose strikes are being planned
    private static int next;
    private static double last;

    /** The flash that is brightest now: from the camera, x y z of its middle in the cloud, and its strength 0 to about 1.5 (0: none). */
    static float x, y, z, light;
    /** Its bolt, from the camera: the height of its foot and of its cloud; its seed; 0 to 1.5 how bright (0: none to draw). */
    static float boltFoot, boltTop, bolt;
    static int seed;

    static void update(double camX, double camY, double camZ) {
        light = bolt = 0;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long now = System.nanoTime();
        boolean glow = !mc.options.hideLightningFlash().get();
        float[] held = HazeAir.fixedFlash();
        if (held != null) {                                                          // bench scenes: one flash that stays
            double foot = CloudPass.rainTop() == Integer.MAX_VALUE ? camY + 300 : CloudPass.rainTop();
            x = (float) (held[1] - camX); y = (float) (foot + 150 - camY); z = (float) (held[2] - camZ);
            light = held[0];
            boltFoot = (float) (64 - camY); boltTop = (float) (foot + 40 - camY); bolt = held[0]; seed = 7;
            return;
        }
        double seconds = HazeAir.clock(level);
        if (level != of || Math.abs(seconds - last) > 2) { strikes.clear(); seen.clear(); planned = Long.MIN_VALUE; of = level; }
        last = seconds;
        int rainTop = CloudPass.rainTop();
        if (rainTop == Integer.MAX_VALUE) return;                                    // no clouds, no lightning
        plan(level, seconds, camX, camZ, rainTop);
        games(level, rainTop, now);

        float best = 0;
        for (int i = strikes.size() - 1; i >= 0; i--) {
            Strike s = strikes.get(i);
            double dx = s.x - camX, dz = s.z - camZ, far = Math.sqrt(dx * dx + dz * dz);
            if (s.fired == 0) {
                if (seconds < s.at) continue;
                s.fired = now;
            }
            float age = (now - s.fired) * 1e-9f;
            double comes = far / SOUND;
            if (!s.heard && age >= comes) {
                s.heard = true;
                float loud = (float) Math.max(0, 1 - far / 7000);
                if (s.bolt && loud > 0) {                                            // the game's own bolts it lets be heard itself
                    double near = Math.min(8, far);
                    level.playLocalSound(camX + dx / Math.max(far, 1) * near, camY, camZ + dz / Math.max(far, 1) * near, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
                            loud * loud, 0.5f + 0.2f * hash(s.seed, 3), false);
                }
            }
            if (age > LASTS && s.heard) { strikes.remove(i); continue; }
            if (age > LASTS) continue;
            float e = envelope(age);
            float counts = (float) (e / (1 + far * far / (1500.0 * 1500.0)));
            if (counts <= best) continue;
            best = counts;
            x = (float) dx; y = (float) (s.foot + 150 - camY); z = (float) dz;
            light = glow ? e : 0;
            boltFoot = (float) (s.ground - camY); boltTop = (float) (s.foot + 40 - camY); seed = s.seed;
            bolt = s.bolt ? e : 0;
        }
    }

    /** A first stroke and two that follow it. */
    private static float envelope(float t) {
        float e = (float) Math.exp(-t / 0.05f);
        if (t >= 0.12f) e += 0.6f * (float) Math.exp(-(t - 0.12f) / 0.03f);
        if (t >= 0.22f) e += 0.8f * (float) Math.exp(-(t - 0.22f) / 0.09f);
        return Math.min(e, 1.5f);
    }

    /** The strikes of the slot after this one, at most one a cell: only a cell whose die allows a strike is asked about its weather, one place a frame. */
    private static void plan(ClientLevel level, double seconds, double camX, double camZ, int rainTop) {
        long slot = (long) Math.floor(seconds / SLOT) + 1;
        if (slot != planned) { planned = slot; next = 0; }
        int cx = Math.floorDiv((int) Math.floor(camX), CELL), cz = Math.floorDiv((int) Math.floor(camZ), CELL);
        while (next < SIDE * SIDE * TRIES) {
            int i = next++, cell = i / TRIES, spot = 6 + 2 * (i % TRIES);
            int gx = cx - REACH + cell % SIDE, gz = cz - REACH + cell / SIDE;
            int die = mix(gx * 73856093 ^ gz * 19349663 ^ (int) slot * 83492791);
            float roll = hash(die, 0);
            if (roll >= CHANCE) { next = (cell + 1) * TRIES; continue; }
            double sx = (gx + hash(die, spot)) * CELL, sz = (gz + hash(die, spot + 1)) * CELL;
            if (!HazeAir.at(level, slot * SLOT, sx, sz, air) || roll >= CHANCE * air[WeatherSource.STORM]) return;
            next = (cell + 1) * TRIES;
            double dx = sx - camX, dz = sz - camZ;
            if (dx * dx + dz * dz < NEAR * NEAR) return;
            int bx = (int) Math.floor(sx), bz = (int) Math.floor(sz);
            double ground = level.hasChunk(bx >> 4, bz >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) : air[WeatherSource.GROUND];
            strikes.add(new Strike(sx, sz, ground, rainTop, slot * SLOT + hash(die, 4) * SLOT, die, hash(die, 5) < 0.65f));
            return;
        }
    }

    private static void games(ClientLevel level, int rainTop, long now) {
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LightningBolt) || !seen.add(e.getId())) continue;
            Strike s = new Strike(e.getX(), e.getZ(), e.getY(), rainTop, 0, e.getId(), false);
            s.fired = now;
            strikes.add(s);
        }
    }

    private static int mix(int h) {
        h = (h ^ h >>> 16) * 0x45d9f3b;
        h = (h ^ h >>> 16) * 0x45d9f3b;
        return h ^ h >>> 16;
    }

    private static float hash(int die, int which) { return (mix(die + which * 0x9e3779b9) >>> 8) / 16777216f; }
}
