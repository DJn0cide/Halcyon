package net.vulkanmod.halcyon.rt;

/**
 * The wind in the plants (sway.glsl): how far they lean, swing and rustle, and where the gusts are. What moves is added up frame by frame, so a change of the wind
 * never makes a plant jump. No Vulkan here.
 */
final class SwayWind {
    /** The numbers of sway.glsl: drift x, z, beat, turbulence; lean x, z, swing, rustle. */
    static final int VALUES = 8;
    static final double WRAP = 1024, TURN = 2 * Math.PI;
    /** Seconds in which plants take on a new wind. */
    private static final double SETTLE = 2;

    private double driftX, driftZ, beat, x, z, turbulence;
    private boolean known;

    /** How unsteady the air is, 0 to 1: restless warm air, showers and above all thunderstorms. */
    static double turbulence(double instability, double rain, double storm) {
        return Math.min(1, 0.35 + 0.25 * instability + 0.15 * rain + 0.4 * storm);
    }

    /** The gusts of sway.glsl (swayGust) at a place, x and z mod 1024: what the wind there is times this. 1 in smooth air. */
    static double gust(double x, double z, double driftX, double driftZ, double turbulence) {
        double k = TURN / WRAP, gx = (x - driftX) * k, gz = (z - driftZ) * k;
        double g = 0.75 * Math.sin(7 * gx - 5 * gz + 1.2 * Math.sin(3 * gx + 9 * gz))
                + 0.45 * Math.sin(-21 * gx + 26 * gz + 1.1 * Math.sin(17 * gx + 8 * gz))
                + 0.25 * Math.sin(71 * gx + 47 * gz);
        return Math.max(1 + turbulence * g, 0.05);
    }

    /** Blocks a plant leans on average in a wind of so many blocks a second: a hand's breadth in a fresh breeze, a third of a block in a storm. */
    static double lean(double speed) { return 0.32 * (1 - Math.exp(-Math.pow(speed / 9, 1.5))); }
    static double swing(double speed) { return 0.008 + 0.055 * (1 - Math.exp(-speed / 5)); }
    static double rustle(double speed) { double s = Math.clamp((speed - 3) / 9, 0, 1); return 0.022 * s * s * (3 - 2 * s); }
    /** Radians a second: stiffer wind, quicker swing. */
    static double pace(double speed) { return 0.26 + 0.024 * Math.min(speed, 20); }

    /** dt seconds later, in a wind of x, z blocks a second. */
    void step(double dt, double toX, double toZ, double toTurbulence) {
        double k = known ? 1 - Math.exp(-dt / SETTLE) : 1;
        known = true;
        x += (toX - x) * k;
        z += (toZ - z) * k;
        turbulence += (toTurbulence - turbulence) * k;
        advance(dt);
    }

    /** For pictures that must repeat: this wind has blown for so many seconds. */
    void at(double seconds, double windX, double windZ, double turbulent) {
        x = windX;
        z = windZ;
        turbulence = turbulent;
        driftX = driftZ = beat = 0;
        advance(seconds);
    }

    private void advance(double dt) {
        driftX = wrap(driftX + x * dt, WRAP);
        driftZ = wrap(driftZ + z * dt, WRAP);
        beat = wrap(beat + pace(Math.hypot(x, z)) * dt, TURN);
    }

    private static double wrap(double v, double by) { return v - Math.floor(v / by) * by; }

    void write(float[] out) {
        double speed = Math.hypot(x, z), l = speed < 1e-6 ? 0 : lean(speed) / speed;
        out[0] = (float) driftX;
        out[1] = (float) driftZ;
        out[2] = (float) beat;
        out[3] = (float) turbulence;
        out[4] = (float) (x * l);
        out[5] = (float) (z * l);
        out[6] = (float) swing(speed);
        out[7] = (float) rustle(speed);
    }
}
