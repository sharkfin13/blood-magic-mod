package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.blood.BloodItems;
import com.sharkfin.bodymagic.blood.BloodMotion;
import com.sharkfin.bodymagic.blood.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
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
                       SubmitNodeCollector collector, int light, ItemStack[] tones) {
        void seg(Vec3 a, Vec3 b, double width, int tone) {
            Vec3 d = b.subtract(a);
            double length = d.length();
            if (length < 0.001 || width < 0.001) return;
            Vec3 mid = a.add(d.scale(0.5));
            pose.pushPose();
            pose.translate(mid.x, mid.y, mid.z);
            pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                    new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize()));
            pose.scale((float) width, (float) width, (float) length);
            renderer.renderItem(player, tones[tone], ItemDisplayContext.NONE, pose, collector, light);
            pose.popPose();
        }
    }

    public static void draw(ItemInHandRenderer renderer, AbstractClientPlayer player, PoseStack pose,
                            SubmitNodeCollector collector, int light) {
        float t = ForgeAnim.time(player.getId());
        if (t < BloodMotion.SWING || t >= 46) return; // 噛んでいる間は口元なので描かない
        Ctx c = new Ctx(renderer, player, pose, collector, light,
                new ItemStack[]{new ItemStack(BloodItems.CLOT), new ItemStack(BloodItems.FLUID),
                        new ItemStack(BloodItems.EDGE)});
        boolean blade = Style.of(BodyMagicClient.style) == Style.BLADE;
        // 刃は画面の中央上へ、紐は奥へ伸びる
        Vec3 axis = (blade ? new Vec3(-0.42, 0.8, -0.42) : new Vec3(-0.4, 0.22, -0.9)).normalize();
        BloodMotion.Frame frame = new BloodMotion.Frame(HAND, axis, new Vec3(1, 0.3, 0).normalize(),
                new Vec3(0, 0.55, -0.83), new Vec3(0.02, -0.28, -1.05), 0.55, 0.36);
        BloodMotion.draw(frame, blade, t, (weapon, a, b, width, tone) -> c.seg(a, b, width, tone));
        // 垂れてちぎれる血
        for (int i = 0; i < 3 && t >= BloodMotion.ERUPT; i++) {
            double k = ((t + i * 3) % 9) / 9.0;
            Vec3 from = HAND.add((i - 1) * 0.035, -0.04 - k * k * 0.45, 0);
            c.seg(from, from.add(0, -0.02 - k * 0.07, 0), 0.016 * (1 - k * 0.6), BloodMotion.RED);
        }
    }
}
