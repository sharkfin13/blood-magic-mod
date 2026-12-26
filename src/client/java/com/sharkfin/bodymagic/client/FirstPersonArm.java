package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称で、血の武器を握っている腕を描く */
public final class FirstPersonArm {
    /** 柄を握る位置(眺める動きの基準)と、手からひじへの向き(画面の下の外) */
    private static final Vector3f GRIP = new Vector3f(0.56F, -0.513F, -0.653F);
    private static final Vector3f ELBOW = new Vector3f(0.156F, -0.624F, 0.766F);

    public static Vector3f grip() {
        return new Vector3f(GRIP);
    }

    @SuppressWarnings("unchecked")
    public static void draw(AbstractClientPlayer player, Vector3f hand, PoseStack pose,
                            SubmitNodeCollector collector, int light) {
        if (player.isInvisible()) return;
        var renderer = (AvatarRenderer<AbstractClientPlayer>) (Object) Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(player);
        Vector3f along = new Vector3f(ELBOW).negate();
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        // 腕の模型は+Y側が手先なので、ひじから手へ向ける。長さは変えない(伸ばすと板に見える)
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(along).normalize()));
        pose.scale(0.88F, 1.10F, 0.88F);
        // 腕の模型は少し傾いて描かれるので、横のずれを足して柄を手の真ん中にする。鍔はこぶしのすぐ上
        pose.translate(0.425F, -0.7F, 0);
        renderer.renderRightHand(pose, collector, light, player.getSkin().body().texturePath(),
                player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        pose.popPose();
    }
}
