package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.blood.BloodItems;
import com.sharkfin.bodymagic.blood.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称では、手の位置に合わせて血を直接描く(世界に置いた立体は自分の画面では隠す) */
public final class FirstPersonBlood {
    /** 持ち物が表示されるあたり=右手の先 */
    private static final Vec3 HAND = new Vec3(0.5, -0.38, -0.78);

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.options.getCameraType().isFirstPerson() && ForgeAnim.time(mc.player.getId()) >= 0;
    }

    private record Ctx(ItemInHandRenderer renderer, AbstractClientPlayer player, PoseStack pose,
                       SubmitNodeCollector collector, int light, ItemStack fluid, ItemStack clot) {
        void seg(Vec3 a, Vec3 b, double width, boolean dark) {
            Vec3 d = b.subtract(a);
            double length = d.length();
            if (length < 0.001 || width < 0.001) return;
            Vec3 mid = a.add(d.scale(0.5));
            pose.pushPose();
            pose.translate(mid.x, mid.y, mid.z);
            pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                    new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize()));
            pose.scale((float) width, (float) width, (float) length);
            renderer.renderItem(player, dark ? clot : fluid, ItemDisplayContext.NONE, pose, collector, light);
            pose.popPose();
        }
    }

    public static void draw(ItemInHandRenderer renderer, AbstractClientPlayer player, PoseStack pose,
                            SubmitNodeCollector collector, int light) {
        float t = ForgeAnim.time(player.getId());
        if (t < 14 || t >= 46) return;
        Item fluid = BloodItems.FLUID;
        Ctx c = new Ctx(renderer, player, pose, collector, light, new ItemStack(fluid), new ItemStack(BloodItems.CLOT));
        boolean blade = Style.of(BodyMagicClient.style) == Style.BLADE;
        // 刃は画面の中央上へ、紐は奥へ伸びる
        Vec3 axis = (blade ? new Vec3(-0.38, 0.82, -0.42) : new Vec3(-0.4, 0.2, -0.9)).normalize();
        Vec3 sideA = axis.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 sideB = axis.cross(sideA).normalize();
        double length = blade ? 0.72 : 1.1;

        // 手からあふれる血の筋
        if (t < 41) {
            double head = Math.min(1, (t - 14) / 10.0);
            double tail = Math.max(0, (t - 32) / 9.0);
            for (int s = 0; s < 3; s++) {
                Vec3 last = null;
                for (int i = 0; i <= 14; i++) {
                    double k = tail + (head - tail) * i / 14.0;
                    double a = k * 8 - t * 0.5 + s * Math.PI * 2 / 3;
                    double r = 0.11 * Math.sin(Math.PI * k) + 0.008;
                    Vec3 at = HAND.add(axis.scale(k * length * 0.8))
                            .add(sideA.scale(Math.cos(a) * r)).add(sideB.scale(Math.sin(a) * r));
                    double width = 0.028 * (1 - k * 0.55) + 0.006 * Math.sin(k * 14 - t * 1.3);
                    if (last != null) c.seg(last, at, width, s == 0);
                    last = at;
                }
            }
        }
        // 脈打つ血の塊
        if (t < 36) {
            double r = Math.min(1, (t - 12) / 8.0) * (0.06 + 0.018 * Math.sin(t * 1.5));
            for (int i = 0; i < 3; i++) {
                double a = t * 0.5 + i * 1.05;
                Vec3 half = new Vec3(Math.cos(a), Math.sin(a * 1.7) * 0.6, Math.sin(a)).normalize().scale(r / 2);
                c.seg(HAND.subtract(half), HAND.add(half), r, i == 0);
            }
        }
        // 垂れてちぎれる血
        for (int i = 0; i < 3; i++) {
            double k = ((t + i * 3) % 9) / 9.0;
            Vec3 from = HAND.add((i - 1) * 0.035, -0.04 - k * k * 0.45, 0);
            c.seg(from, from.add(0, -0.02 - k * 0.07, 0), 0.016 * (1 - k * 0.6), false);
        }
        // 伸びる武器
        if (t >= 24) {
            double grow = Math.max(0.05, Math.min(1, (t - 24) / 17.0));
            boolean hard = t >= 41;
            if (blade) {
                Vec3 side = axis.cross(new Vec3(0, 0, 1)).normalize();
                for (int i = 0; i < 10 && i / 10.0 < grow; i++) {
                    Vec3 from = HAND.add(axis.scale(length * i / 10.0));
                    Vec3 to = HAND.add(axis.scale(length * Math.min(grow, (i + 1) / 10.0)));
                    double ripple = hard ? 0 : 0.008 * Math.sin(i * 2 - t * 1.4);
                    c.seg(from, to, 0.04 * (1 - i / 13.0) + ripple, hard);
                    c.seg(from.add(side.scale(0.024 * (1 - i / 11.0))), to.add(side.scale(0.024 * (1 - (i + 1) / 11.0))), 0.01, false);
                }
                double guard = Math.min(1, grow * 3) * 0.09;
                c.seg(HAND.subtract(side.scale(guard)), HAND.add(side.scale(guard)), 0.028, true);
                c.seg(HAND.subtract(axis.scale(0.12)), HAND, 0.026, true);
            } else {
                Vec3 last = HAND;
                for (int i = 1; i <= 20 && i / 20.0 <= grow + 0.01; i++) {
                    double k = i / 20.0;
                    double a = k * 11 - t * 0.7;
                    double r = 0.14 * Math.sin(Math.PI * k);
                    Vec3 at = HAND.add(axis.scale(k * length))
                            .add(sideA.scale(Math.cos(a) * r)).add(sideB.scale(Math.sin(a) * r));
                    c.seg(last, at, 0.032 * (1 - k * 0.6), hard);
                    last = at;
                }
            }
        }
    }
}
