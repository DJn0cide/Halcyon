package net.vulkanmod.halcyon.rt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.halcyon.material.LampColour;
import net.vulkanmod.halcyon.material.Materials;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Glowing items in the hands of players and mobs: the few lights that move freely, so they are not in the light tree but in a short list
 * of their own (lighttree.glsl, heldLight in shade.comp). The nearest {@link #MOST} are kept. Render thread.
 */
final class HeldLights {
    static final int MOST = 8, BYTES = MOST * 32;
    /** Mobs further off than this are not asked what they hold. */
    private static final double RANGE = 64;

    private static final double[] dist = new double[MOST];
    private static final float[] at = new float[MOST * 4], colour = new float[MOST * 3];
    private static final Map<BlockState, Integer> COLOURS = new HashMap<>();
    private static int count;

    private HeldLights() {}

    static int count() { return count; }

    /** Finds this frame's lights; places are relative to the scene's origin, as the rays are. */
    static void update(ClientLevel level, double originX, double originY, double originZ) {
        count = 0;
        if (level == null) return;
        var mc = Minecraft.getInstance();
        float part = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 eye = new Vec3(FrameCamera.x, FrameCamera.y, FrameCamera.z), origin = new Vec3(originX, originY, originZ);
        for (var e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity holder) || holder.isSpectator() || !holder.isAlive()) continue;
            BlockState right = glowing(holder.getMainHandItem()), left = glowing(holder.getOffhandItem());
            if (right == null && left == null || holder.distanceToSqr(eye) > RANGE * RANGE) continue;
            boolean own = holder == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            boolean rightHanded = holder.getMainArm() == HumanoidArm.RIGHT;
            if (right != null) add(level, holder, own, rightHanded, right, part, eye, origin);
            if (left != null) add(level, holder, own, !rightHanded, left, part, eye, origin);
        }
    }

    /** The block whose light an item gives, null for one that does not glow. */
    private static BlockState glowing(ItemStack stack) {
        if (stack.isEmpty()) return null;
        BlockState s;
        if (stack.is(Items.LAVA_BUCKET)) s = Blocks.LAVA.defaultBlockState();
        else if (stack.getItem() instanceof BlockItem b) {
            s = b.getBlock().defaultBlockState();
            if (s.hasProperty(CaveVines.BERRIES)) s = s.setValue(CaveVines.BERRIES, true);
        } else return null;
        return Materials.light(s) > 0 ? s : null;
    }

    private static void add(ClientLevel level, LivingEntity holder, boolean own, boolean right, BlockState s, float part, Vec3 eye, Vec3 origin) {
        float side = right ? 1f : -1f;
        Vec3 from, to;
        if (own) {      // where the hand is on the screen
            Vector3f v = new Vector3f(0.4f * side, -0.3f, -0.6f);
            FrameCamera.view.transpose3x3(new org.joml.Matrix3f()).transform(v);
            from = eye;
            to = eye.add(v.x, v.y, v.z);
        } else {
            float turn = Mth.rotLerp(part, holder.yBodyRotO, holder.yBodyRot) * Mth.DEG_TO_RAD, size = holder.getBbHeight() / 1.8f;
            double ahead = 0.45 * size, out = 0.36 * size * side;
            Vec3 feet = holder.getPosition(part);
            from = feet.add(0, 0.95 * size, 0);
            to = from.add(-Math.sin(turn) * ahead - Math.cos(turn) * out, 0, Math.cos(turn) * ahead - Math.sin(turn) * out);
        }
        // a hand can reach into a wall, its light would then shine in the room behind
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, holder));
        if (hit.getType() != HitResult.Type.MISS) to = from.lerp(hit.getLocation(), Math.max(0.0, 1.0 - 0.15 / Math.max(from.distanceTo(hit.getLocation()), 0.15)));
        double d = own ? 0 : to.distanceToSqr(eye);
        if (count == MOST && dist[MOST - 1] <= d) return;
        int i = count < MOST ? count++ : MOST - 1;      // the farthest makes room
        while (i > 0 && dist[i - 1] > d) { move(i - 1, i); i--; }
        int rgb = COLOURS.computeIfAbsent(s, LampColour::of);
        dist[i] = d;
        at[4 * i] = (float) (to.x - origin.x); at[4 * i + 1] = (float) (to.y - origin.y); at[4 * i + 2] = (float) (to.z - origin.z);
        at[4 * i + 3] = Materials.light(s);
        for (int c = 0; c < 3; c++) colour[3 * i + c] = (rgb >> 16 - 8 * c & 255) / 255f;
    }

    private static void move(int a, int b) {
        dist[b] = dist[a];
        System.arraycopy(at, 4 * a, at, 4 * b, 4);
        System.arraycopy(colour, 3 * a, colour, 3 * b, 3);
    }

    /** Place and light level, then colour. */
    static void write(long p) {
        for (int i = 0; i < count; i++) {
            for (int k = 0; k < 4; k++) MemoryUtil.memPutFloat(p + 32L * i + 4L * k, at[4 * i + k]);
            for (int k = 0; k < 3; k++) MemoryUtil.memPutFloat(p + 32L * i + 16 + 4L * k, colour[3 * i + k]);
        }
    }

    /** For the air close by (fog, near_air.comp): place from the eye and how far it shines, then the light it sends to a place a block off from all sides, mean of all directions. eye: in the scene. */
    static void writeAir(java.nio.ByteBuffer b, double[] eye, float power, float reach) {
        for (int i = 0; i < count; i++) {
            for (int k = 0; k < 3; k++) b.putFloat((float) (at[4 * i + k] - eye[k]));
            float level = at[4 * i + 3];
            b.putFloat(Math.max(level, 0.5f) * reach);
            for (int k = 0; k < 3; k++) b.putFloat(colour[3 * i + k] * power * level * level / (float) (4 * Math.PI));
            b.putFloat(0);
        }
    }

    /** Resource packs changed. */
    static void recolour() { COLOURS.clear(); }
}
