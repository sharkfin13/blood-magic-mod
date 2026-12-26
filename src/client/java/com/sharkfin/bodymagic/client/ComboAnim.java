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

    // 一人称: {時刻, x, y, z, X回転, Y回転, Z回転, つなぎ方(0=なめらか 1=加速 2=減速)}。ためて、一気に振り抜いて、重く戻す
    private static final float[][][] FIRST = {
            { // 横斬り(右から左)
                    {0, 0, 0, 0, 0, 0, 0, 0}, {2, 0.22F, 0.2F, 0.08F, -5, -35, -70, 2}, {4, -0.75F, 0.16F, -0.25F, -55, 35, 85, 1},
                    {6.5F, -0.88F, 0.06F, -0.18F, -60, 45, 100, 2}, {11, 0, 0, 0, 0, 0, 0, 0}},
            { // 返し斬り(左から右)
                    {0, 0, 0, 0, 0, 0, 0, 0}, {2, -0.72F, 0.24F, 0, -10, 35, 90, 2}, {4, 0.12F, 0.18F, -0.25F, -55, -30, -65, 1},
                    {6.5F, 0.22F, 0.06F, -0.18F, -60, -40, -85, 2}, {11, 0, 0, 0, 0, 0, 0, 0}},
            { // 振り下ろし
                    {0, 0, 0, 0, 0, 0, 0, 0}, {2.5F, -0.3F, 0.5F, 0.15F, 55, 0, 15, 2}, {4.5F, -0.42F, 0, -0.45F, -100, 0, 22, 1},
                    {7.5F, -0.42F, -0.28F, -0.4F, -118, 0, 26, 2}, {11, 0, 0, 0, 0, 0, 0, 0}}};

    /** 斬った瞬間の視点の揺れ {左右, 上下}。見た目だけで、狙いは変わらない */
    public static float[] shake() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return null;
        float[] s = swinging(mc.player);
        if (s == null) return null;
        float t = s[1] - 2;
        if (t <= 0 || t >= 6) return null;
        float k = Mth.sin(t / 6 * Mth.PI) * (1 - t / 6);
        return switch ((int) s[0]) {
            case 0 -> new float[]{-4 * k, k};
            case 1 -> new float[]{4 * k, k};
            default -> new float[]{0, 6 * k};
        };
    }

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
        int ease = b.length > 7 ? (int) b[7] : 0;
        k = ease == 1 ? k * k * k : ease == 2 ? 1 - (1 - k) * (1 - k) * (1 - k) : k * k * (3 - 2 * k);
        float[] out = new float[a.length];
        for (int j = 0; j < a.length; j++) out[j] = Mth.lerp(k, a[j], b[j]);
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
