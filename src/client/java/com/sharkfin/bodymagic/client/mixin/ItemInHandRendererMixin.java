package com.sharkfin.bodymagic.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.client.FirstPersonBlood;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一人称の手の動き */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void bodymagic$move(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                float swing, ItemStack stack, float equip, PoseStack pose,
                                SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        if (hand != InteractionHand.MAIN_HAND) return;
        float t = ForgeAnim.time(player.getId());
        if (t < 0) return;
        float bite = ForgeAnim.bite(t);
        float reach = ForgeAnim.reach(t);
        float shake = ForgeAnim.shake(t);
        // 口元へ寄せる
        pose.translate(-0.42F * bite + shake * 0.3F, 0.22F * bite + shake * 0.2F, 0.18F * bite);
        pose.mulPose(Axis.YP.rotationDegrees(28F * bite));
        pose.mulPose(Axis.ZP.rotationDegrees(18F * bite + shake * 60F));
        // 画面の中ほどへ突き出す
        pose.translate(-0.2F * reach + shake * 0.3F, 0.14F * reach + shake * 0.2F, -0.3F * reach);
        pose.mulPose(Axis.XP.rotationDegrees(-10F * reach));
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
