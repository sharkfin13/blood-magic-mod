package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodForge;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称では、三人称と同じ形の血を手の位置に大きめに描く(世界に置いた立体は自分の画面では隠す) */
public final class FirstPersonBlood {
    /** 三人称の握りの位置を、目の前が塞がらないように少し前へ置いた場所 */
    private static final Vec3 GRIP = new Vec3(0.28, -0.36, -1.4);
    /** 三人称と同じ向き(まっすぐ上、少し前) */
    private static final Vec3 DIR = new Vec3(0, 1, -0.3).normalize();

    /** 一人称の演出が小さく見えないようにする倍率 */
    private static final double BIG = 1.6;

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

    public static void draw(ItemInHandRenderer renderer, AbstractClientPlayer player, PoseStack pose,
                            MultiBufferSource collector, int light) {
        float t = ForgeAnim.time(player.getId());
        if (t < BloodMotion.START || t >= 46) return; // 噛んでいる間は口元なので描かない
        Ctx c = new Ctx(renderer, player, pose, collector, light,
                new ItemStack[]{new ItemStack(BloodRegistry.CLOT.get()), new ItemStack(BloodRegistry.FLUID.get()),
                        new ItemStack(BloodRegistry.EDGE.get())});
        // 形は三人称(BloodForge)と同じで、大きさと太さだけ大きくする
        Blade blade = Blade.values()[ForgeAnim.blade(player.getId())];
        // 銃は三人称(BloodForge)と同じ、前の少し内向きへ
        Vec3 dir = !blade.isGun() ? DIR
                : (blade == Blade.DUAL ? new Vec3(-0.45, 0.12, -0.9) : new Vec3(-0.8, 0.12, -0.6)).normalize();
        BloodMotion.Frame frame = new BloodMotion.Frame(GRIP, dir, new Vec3(1, 0.6, 0).normalize(),
                blade.isGun() ? new Vec3(0, 1, 0) : new Vec3(0, 0, -1), BIG, BIG);
        BloodMotion.draw(frame, t, c::seg);
        // 本物の武器の形が、三人称と同じように縦に伸びていく
        if (blade.isGun() && t >= BloodMotion.ERUPT && t < BloodMotion.HARD) {
            ItemStack part = new ItemStack(BloodRegistry.gunPart(blade, t));
            float size = 0.85F;
            Vec3 top = new Vec3(0, 1, 0).subtract(dir.scale(dir.y)).normalize();
            for (int i = 0; i < (blade == Blade.DUAL ? 2 : 1); i++) {
                Vec3 at = BloodForge.gunCenter(GRIP.add(-0.56 * i, 0, 0), top, dir, size);
                pose.pushPose();
                pose.translate(at.x, at.y, at.z);
                pose.mulPose(BloodForge.gunTurn(top, dir));
                pose.scale(size, size, size);
                renderer.renderItem(player, part, ItemDisplayContext.NONE, false, pose, collector, light);
                pose.popPose();
            }
        } else if (t >= BloodMotion.ERUPT && t < BloodMotion.HARD) {
            ItemStack weapon = new ItemStack(Blade.values()[ForgeAnim.blade(player.getId())].item.get());
            // 伸びる間は渦に合わせた大きさで、固まる直前に手に持つ大きさへ寄せる
            float size = 0.8F * BloodMotion.grow(t)
                    * Mth.lerp(Mth.clamp((t - BloodMotion.HARD + 4) / 3F, 0F, 1F), 1.35F, 1F);
            Vec3 at = GRIP.add(DIR.scale(0.375 * size));
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                    new Vector3f((float) DIR.x, (float) DIR.y, (float) DIR.z))
                    .rotateY(-0.35F)); // 刃の平らな面をこちらに向ける(横からだと線にしか見えない)
            pose.scale(size, size, size);
            renderer.renderItem(player, weapon, ItemDisplayContext.NONE, false, pose, collector, light);
            pose.popPose();
        }
    }
}
