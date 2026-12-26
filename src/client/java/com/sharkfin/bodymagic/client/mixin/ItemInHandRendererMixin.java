package com.sharkfin.bodymagic.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.blood.Combo;
import com.sharkfin.bodymagic.client.ComboAnim;
import com.sharkfin.bodymagic.client.FirstPersonArm;
import com.sharkfin.bodymagic.client.FirstPersonBlood;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一人称の手の動き */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    /** 血の武器は、元の振り(3番目のfloat)と持ち直しの沈み込み(4番目)を消して、自前の動きにする */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private float bodymagic$noSwing(float swing, AbstractClientPlayer player) {
        return Combo.weapon(player) ? 0 : swing;
    }

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float bodymagic$noDip(float equip, AbstractClientPlayer player) {
        return Combo.weapon(player) ? 0 : equip;
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void bodymagic$move(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                float swing, ItemStack stack, float equip, PoseStack pose,
                                SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        if (hand != InteractionHand.MAIN_HAND) return;
        float t = ForgeAnim.time(player.getId());
        if (t < 0) {
            if (Combo.weapon(player)) {
                Vector3f grip = new Vector3f();
                Quaternionf turn = new Quaternionf();
                if (ComboAnim.weaponPose(player, partial, grip, turn)) {
                    FirstPersonArm.draw(player, grip, pose, collector, light);
                    // 柄の位置を中心に刃を回して、手の位置へ運ぶ
                    pose.translate(grip.x, grip.y, grip.z);
                    pose.mulPose(turn);
                    pose.scale(1.28F, 1.28F, 1.28F); // 見本のように大きく見せる
                    pose.translate(-0.56F, 0.548F, 0.637F); // 鍔が手に埋まらないよう、柄の下の方を握る
                } else {
                    // 眺める動き
                    PoseStack probe = new PoseStack();
                    bodymagic$hold(player, partial, probe);
                    FirstPersonArm.draw(player, probe.last().pose().transformPosition(FirstPersonArm.grip()),
                            pose, collector, light);
                    bodymagic$hold(player, partial, pose);
                }
            }
            return;
        }
        float bite = ForgeAnim.bite(t);
        float reach = ForgeAnim.reach(t);
        float shake = ForgeAnim.shake(t);
        // 口元へ: こぶしを中心に腕を横に倒して、画面の下の中央(口の手前)へ運ぶ。噛んだ瞬間は震える
        float px = 0.35F, py = -0.3F, pz = -0.75F;
        pose.translate((-0.08F - px) * bite + shake * 0.2F, (-0.74F - py) * bite + shake * 0.35F, (-0.66F - pz) * bite);
        pose.translate(px, py, pz);
        pose.mulPose(Axis.ZP.rotationDegrees(86F * bite + shake * 50F));
        pose.translate(-px, -py, -pz);
        // 画面の中ほどへ突き出す
        pose.translate(-0.2F * reach + shake * 0.3F, 0.14F * reach + shake * 0.2F, -0.3F * reach);
        pose.mulPose(Axis.XP.rotationDegrees(-10F * reach));
        // 外へ振り抜いてから、引き戻して突き出す
        float out = ForgeAnim.swing(t);
        float thrust = ForgeAnim.thrust(t);
        pose.translate(0.32F * out, 0.1F * out - 0.04F * thrust, -0.18F * thrust);
        pose.mulPose(Axis.ZP.rotationDegrees(-32F * out));
    }

    /** 血の武器の持ち方と動き */
    @Unique
    private static void bodymagic$hold(AbstractClientPlayer player, float partial, PoseStack pose) {
        float breath = (float) Math.sin((player.tickCount + partial) * 0.09F);
        pose.translate(-0.1F, 0.1F + breath * 0.008F, 0); // 腕と柄が見えるように少し内側へ
        ComboAnim.firstPerson(player, pose);
        // 構え: 柄を中心に、刃先を画面の内側と奥へ傾ける
        pose.translate(0.61F, -0.43F, -0.77F);
        pose.mulPose(Axis.ZP.rotationDegrees(28 + breath));
        pose.mulPose(Axis.XP.rotationDegrees(-18));
        pose.translate(-0.61F, 0.43F, 0.77F);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void bodymagic$restore(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                   float swing, ItemStack stack, float equip, PoseStack pose,
                                   SubmitNodeCollector collector, int light, CallbackInfo ci) {
        // 手の動きと同じ座標のまま、血を重ねて描く
        if (hand == InteractionHand.MAIN_HAND && ForgeAnim.time(player.getId()) >= 0) {
            FirstPersonBlood.draw((ItemInHandRenderer) (Object) this, player, pose, collector, light);
        }
        pose.popPose();
    }
}
