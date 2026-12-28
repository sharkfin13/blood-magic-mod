package com.sharkfin.bodymagic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.blood.BloodMotion;
import com.sharkfin.bodymagic.client.FirstPersonBlood;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一人称の噛む手の動き */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void bodymagic$move(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                float swing, ItemStack stack, float equip, PoseStack pose,
                                MultiBufferSource buffer, int light, CallbackInfo ci) {
        pose.pushPose();
        if (hand != InteractionHand.MAIN_HAND) return;
        float t = ForgeAnim.time(player.getId());
        if (t < 0) return;
        // 手に収まる時に、持ち替えの「下がって上がる」動きを出さない
        if (t >= BloodMotion.ERUPT) pose.translate(0F, 0.6F * equip, 0F);
        float bite = ForgeAnim.bite(t);
        float reach = ForgeAnim.reach(t);
        float shake = ForgeAnim.shake(t);
        // 口元へ: こぶしを中心に腕を横に倒して、画面の下の中央(口の手前)へ運ぶ。噛んだ瞬間は震える
        float px = 0.35F, py = -0.3F, pz = -0.75F;
        pose.translate((-0.08F - px) * bite + shake * 0.2F, (-0.74F - py) * bite + shake * 0.35F, (-0.66F - pz) * bite);
        pose.translate(px, py, pz);
        pose.mulPose(Axis.ZP.rotationDegrees(86F * bite + shake * 50F));
        pose.translate(-px, -py, -pz);
        // 画面の中ほどまで持ち上げて突き出す(渦と武器がこの手から出る)
        pose.translate(-0.26F * reach + shake * 0.3F, 0.32F * reach + shake * 0.2F, -0.3F * reach);
        pose.mulPose(Axis.XP.rotationDegrees(-10F * reach));
        // 外へ振り抜いてから、引き戻して突き出す
        float out = ForgeAnim.swing(t);
        float thrust = ForgeAnim.thrust(t);
        pose.translate(0.32F * out, 0.1F * out - 0.04F * thrust, -0.18F * thrust);
        pose.mulPose(Axis.ZP.rotationDegrees(-32F * out));
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void bodymagic$restore(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                   float swing, ItemStack stack, float equip, PoseStack pose,
                                   MultiBufferSource buffer, int light, CallbackInfo ci) {
        pose.popPose();
        // 腕の動きで傾かないように、戻してから血を描く
        if (hand == InteractionHand.MAIN_HAND && ForgeAnim.time(player.getId()) >= 0) {
            FirstPersonBlood.draw((ItemInHandRenderer) (Object) this, player, pose, buffer, light);
        }
    }
}
