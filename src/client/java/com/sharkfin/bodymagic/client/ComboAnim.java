package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.blood.Combo;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** コンボの一人称と、「武器を眺める」の姿勢 */
public final class ComboAnim {
    private static final float INSPECT = 70;
    private static long inspectStart = -1000;

    // 一人称: {時刻, x, y, z, X回転, Y回転, Z回転}
    private static final float[][][] FIRST = {
            { // 横斬り(右から左)
                    {0, 0, 0, 0, 0, 0, 0}, {2, 0.05F, 0.12F, 0, -8, -20, -45}, {4.5F, -0.45F, 0.2F, -0.15F, -30, 25, 55},
                    {6.5F, -0.65F, 0.12F, -0.1F, -35, 35, 75}, {11, 0, 0, 0, 0, 0, 0}},
            { // 返し斬り(左から右)
                    {0, 0, 0, 0, 0, 0, 0}, {2, -0.5F, 0.18F, -0.05F, -10, 20, 60}, {4.5F, -0.25F, 0.22F, -0.15F, -30, -15, -20},
                    {6.5F, -0.02F, 0.12F, -0.1F, -35, -25, -55}, {11, 0, 0, 0, 0, 0, 0}},
            { // 振り下ろし
                    {0, 0, 0, 0, 0, 0, 0}, {2.5F, -0.25F, 0.42F, 0.05F, 40, 0, 12}, {5, -0.35F, 0.1F, -0.35F, -75, 0, 18},
                    {7.5F, -0.35F, -0.2F, -0.35F, -105, 0, 20}, {11, 0, 0, 0, 0, 0, 0}}};

    // 眺める時の一人称: {時刻, x, y, z, X回転, Y回転, Z回転}
    private static final float[][] LOOK = {
            {0, 0, 0, 0, 0, 0, 0}, {10, -0.36F, 0.08F, -0.02F, -8, 75, 38}, {28, -0.4F, 0.11F, -0.02F, -12, 90, 52},
            {40, -0.36F, 0.1F, -0.02F, -8, -85, 45}, {56, -0.38F, 0.12F, -0.02F, -12, -100, 30}, {70, 0, 0, 0, 0, 0, 0}};

    /** キーの並びの、時刻tの値 */
    private static float[] sample(float[][] keys, float t) {
        int i = 0;
        while (i < keys.length - 2 && t > keys[i + 1][0]) i++;
        float[] a = keys[i], b = keys[i + 1];
        float k = Mth.clamp((t - a[0]) / (b[0] - a[0]), 0, 1);
        // キーの前後もつないで、区切りで止まらない曲線にする
        float[] before = keys[Math.max(i - 1, 0)], after = keys[Math.min(i + 2, keys.length - 1)];
        float[] out = new float[a.length];
        for (int j = 0; j < a.length; j++) {
            out[j] = Mth.catmullrom(k, before[j], a[j], b[j], after[j]);
        }
        return out;
    }

    private static float now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    static void inspect() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && Combo.weapon(mc.player)) inspectStart = mc.level.getGameTime();
    }

    /** 振っている途中なら、その段と経過tick。違えば null */
    private static float[] swinging(LivingEntity entity) {
        Combo.Swing s = Combo.client(entity);
        if (s == null || !Combo.weapon(entity)) return null;
        float t = now() - s.start();
        return t >= 0 && t < Combo.LENGTH ? new float[]{s.step(), t} : null;
    }

    /** 眺めている途中の経過tick。違えば -1。振ったらやめる */
    private static float looking(LivingEntity entity) {
        if (entity != Minecraft.getInstance().player || !Combo.weapon(entity)) return -1;
        Combo.Swing s = Combo.client(entity);
        if (s != null && s.start() >= inspectStart) return -1;
        float t = now() - inspectStart;
        return t >= 0 && t < INSPECT ? t : -1;
    }

    /** 一人称で手と武器を動かす(他の人から見た全身の動きは AttackAnim) */
    public static void firstPerson(LivingEntity player, PoseStack pose) {
        float[] swing = swinging(player);
        float look = looking(player);
        float[] p;
        if (swing != null) p = sample(FIRST[(int) swing[0]], swing[1]);
        else if (look >= 0) p = sample(LOOK, look);
        else return;
        float px = 0.55F, py = -0.45F, pz = -0.75F;
        pose.translate(px + p[1], py + p[2], pz + p[3]);
        pose.mulPose(Axis.ZP.rotationDegrees(p[6]));
        pose.mulPose(Axis.XP.rotationDegrees(p[4]));
        pose.mulPose(Axis.YP.rotationDegrees(p[5]));
        pose.translate(-px, -py, -pz);
    }

    /** 眺めている時の三人称の {右腕X, 右腕Y, 効き具合}。なければ null */
    public static float[] thirdPerson(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(entityId) instanceof LivingEntity entity)) return null;
        float look = looking(entity);
        if (look < 0) return null;
        float k = Mth.clamp(Math.min(look / 10F, (INSPECT - look) / 12F), 0, 1);
        return new float[]{-1.35F, -0.45F + Mth.sin(look * 0.12F) * 0.2F, k};
    }
}
