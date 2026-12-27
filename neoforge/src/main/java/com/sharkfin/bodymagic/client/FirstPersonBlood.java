package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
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
                       MultiBufferSource collector, int light, ItemStack[] tones) {
        void seg(Vec3 a, Vec3 b, double width, int tone) {
            Vec3 d = b.subtract(a);
            double length = d.length();
            if (length < 0.001 || width < 0.001) return;
            Vec3 mid = a.add(d.scale(0.5));
            // 両端を少し重ねて、ぶつ切りに見えないようにする
            length *= 1.36;
            pose.pushPose();
            pose.translate(mid.x, mid.y, mid.z);
            pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                    new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize()));
            pose.scale((float) width, (float) width, (float) length);
            renderer.renderItem(player, tones[tone], ItemDisplayContext.NONE, false, pose, collector, light);
            pose.popPose();
        }
    }

    public static void draw(ItemInHandRenderer renderer, AbstractClientPlayer player, ItemStack held, PoseStack pose,
                            MultiBufferSource collector, int light) {
        float t = ForgeAnim.time(player.getId());
        if (t < BloodMotion.START || t >= 46) return; // 噛んでいる間は口元なので描かない
        Ctx c = new Ctx(renderer, player, pose, collector, light,
                new ItemStack[]{new ItemStack(BloodRegistry.CLOT.get()), new ItemStack(BloodRegistry.FLUID.get()),
                        new ItemStack(BloodRegistry.EDGE.get())});
        // 刃は画面の中央上へ伸びる
        Vec3 axis = new Vec3(-0.42, 0.8, -0.42).normalize();
        BloodMotion.Frame frame = new BloodMotion.Frame(HAND, axis, new Vec3(1, 0.3, 0).normalize(),
                new Vec3(0, 0.55, -0.83), 0.55, 0.36);
        BloodMotion.draw(frame, t, c::seg);
        // 手に収まる前は、本物の武器を持つ時と同じ位置に、伸びていく形を描く
        if (held.isEmpty() && t >= BloodMotion.ERUPT) {
            ItemStack weapon = new ItemStack(Blade.values()[ForgeAnim.blade(player.getId())].item.get());
            float size = BloodMotion.grow(t);
            pose.pushPose();
            pose.translate(0.56F, -0.52F, -0.72F);
            pose.scale(size, size, size);
            renderer.renderItem(player, weapon, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, pose, collector, light);
            pose.popPose();
        }
        // 垂れてちぎれる血
        for (int i = 0; i < 3 && t >= BloodMotion.ERUPT; i++) {
            double k = ((t + i * 3) % 9) / 9.0;
            Vec3 from = HAND.add((i - 1) * 0.035, -0.04 - k * k * 0.45, 0);
            c.seg(from, from.add(0, -0.02 - k * 0.07, 0), 0.016 * (1 - k * 0.6), BloodMotion.RED);
        }
    }
}
