package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.blood.Combo;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** コンボの一人称と、「武器を眺める」の姿勢 */
public final class ComboAnim {
    private static final float INSPECT = 70;
    private static long inspectStart = -1000;

    // 一人称は、画面の中の「握る手の位置」と「刃先の向き」を直接決める(x=右, y=上, z=手前)
    // {時刻, 手x, 手y, 手z, 刃x, 刃y, 刃z, ひねり(度)}
    private static final float[] REST = {0, 0.55F, -0.20F, -0.70F, -0.265F, 0.656F, 0.707F, -95}; // 調整ツールで決めた構え
    private static final float[][][] FIRST = {
            { // 横斬り: 右上に振りかぶって、左下へ
                    {3, 0.52F, -0.14F, -0.70F, 0.40F, 0.88F, 0.15F, 0}, {4.3F, 0.10F, -0.27F, -0.78F, -0.60F, 0.50F, -0.62F, 0},
                    {5.6F, -0.24F, -0.30F, -0.72F, -0.90F, 0.15F, -0.42F, 0}, {8, -0.28F, -0.33F, -0.71F, -0.90F, 0.0F, -0.45F, 0}},
            { // 返し斬り: 左上から右下へ
                    {3, -0.28F, -0.16F, -0.72F, -0.65F, 0.74F, 0.15F, 0}, {4.3F, 0.12F, -0.28F, -0.80F, 0.25F, 0.66F, -0.70F, 0},
                    {5.6F, 0.42F, -0.28F, -0.72F, 0.85F, 0.25F, -0.45F, 0}, {8, 0.46F, -0.31F, -0.71F, 0.85F, 0.08F, -0.50F, 0}},
            { // 振り下ろし: 頭の上から正面の下へ
                    {3, 0.28F, -0.14F, -0.70F, -0.05F, 0.80F, 0.60F, 0}, {4.3F, 0.20F, -0.14F, -0.82F, -0.12F, 0.65F, -0.75F, 0},
                    {5.6F, 0.14F, -0.28F, -0.76F, -0.38F, 0.20F, -0.90F, 0}, {8, 0.14F, -0.31F, -0.75F, -0.40F, 0.06F, -0.91F, 0}}};
    /** 刃の模型の、何も回していない時の刃先の向きと、平らな面の向き */
    private static final Vector3f BLADE = new Vector3f(0, 0.906F, -0.423F);
    private static final Vector3f FLAT = new Vector3f(-1, 0, 0);

    private static float[] last = REST;
    private static float[] from = REST;
    private static long swingStart = -1;

    /** 今の一人称の手の位置と刃の回し方を入れる。眺めている時は false */
    public static boolean weaponPose(LivingEntity player, float partial, Vector3f hand, Quaternionf turn) {
        if (looking(player) >= 0) return false;
        float[] p = REST;
        float[] swing = swinging(player);
        if (swing != null) {
            long start = Combo.client(player).start();
            if (start != swingStart) { // 前の振りの途中からでも、今の形からつなぐ
                swingStart = start;
                from = last;
            }
            float[][] keys = FIRST[(int) swing[0]];
            float[][] path = {from.clone(), keys[0], keys[1], keys[2], keys[3], REST.clone()};
            path[0][0] = 0;
            path[5][0] = Combo.LENGTH;
            p = sample(path, swing[1]);
        }
        last = p;
        float breath = Mth.sin((player.tickCount + partial) * 0.09F);
        hand.set(p[1], p[2] + breath * 0.006F, p[3]);
        Vector3f tip = new Vector3f(p[4], p[5], p[6]).normalize();
        // 平らな面はなるべくこちらに向けて、刃が細い線に見えないようにする
        Vector3f face = new Vector3f(0, 0, 1);
        face.sub(new Vector3f(tip).mul(face.dot(tip))).normalize();
        face.rotateAxis(p[7] * Mth.DEG_TO_RAD, tip.x, tip.y, tip.z); // 構えのひねり。振る間は0へ
        Matrix3f rest = new Matrix3f(BLADE, FLAT, new Vector3f(BLADE).cross(FLAT)).transpose();
        new Matrix3f(tip, face, new Vector3f(tip).cross(face)).mul(rest).getNormalizedRotation(turn);
        return true;
    }

    /** 斬った瞬間の視点の揺れ {左右, 上下}。見た目だけで、狙いは変わらない */
    public static float[] shake() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return null;
        float[] s = swinging(mc.player);
        if (s == null) return null;
        float t = s[1] - 3.5F;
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
        k = k * k * (3 - 2 * k);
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
        float look = looking(player);
        if (look < 0) return;
        float[] p = sample(LOOK, look);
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
