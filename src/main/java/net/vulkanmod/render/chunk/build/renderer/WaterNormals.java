package net.vulkanmod.render.chunk.build.renderer;

/**
 * Where water runs its faces fold at every block. So that it looks round, each corner has one normal that all faces around it share, taken from the heights of the four blocks around the corner
 * (docs/plans/V2/water.md, "Running water"). It lies in the corner's colour, which the rays do not need of water: a hundred and twenty-eighths of x, y and z, 128 is 0; the fourth byte is 0 where water stands
 * still against a block.
 * Heights as the game's: 1 with water above, 0 air, below 0 a solid block.
 */
final class WaterNormals {
    private WaterNormals() {}

    static final int UP = pack(0, 1, 0), DOWN = pack(0, -1, 0);

    static int pack(float x, float y, float z) {
        return Math.round(128 + 127 * x) | Math.round(128 + 127 * y) << 8 | Math.round(128 + 127 * z) << 16 | 0xFF000000;
    }

    /**
     * At the corner sx, sz (-1 or 1) of a block with water of height own. alongX: the neighbour's height at the side sx, alongZ: at sz, across: over the corner.
     * open: water ends below the block's top here; else the corner is on a wall of water and its normal level.
     */
    static int corner(float own, float alongX, float alongZ, float across, int sx, int sz, boolean open) {
        float x = alongX < 0 ? own : alongX, z = alongZ < 0 ? own : alongZ, c = across < 0 ? own : across;          // water does not climb a bank: it lies level against it
        float gx = sx * (x + c - own - z) / 2, gz = sz * (z + c - own - x) / 2, up = open ? 1 : 0, l = (float) Math.sqrt(gx * gx + gz * gz + up);
        return l < 1e-4f ? UP : pack(-gx / l, up / l, -gz / l);
    }

    /** The same for a corner of a side that looks along dx, dz: what turns away from it is the side's own. next: the height the side looks at; at a solid block it stays flat. */
    static int side(int corner, int dx, int dz, float next) {
        float x = ((corner & 255) - 128) / 127f, z = ((corner >> 16 & 255) - 128) / 127f;
        return next < 0 || x * dx + z * dz < 0.3f ? pack(dx, 0, dz) : corner;
    }
}
