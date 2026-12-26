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
    /** 柄を握る位置と、腕の付け根(画面の右下の外) */
    private static final Vector3f GRIP = new Vector3f(0.61F, -0.43F, -0.77F);
    private static final Vector3f SHOULDER = new Vector3f(0.95F, -1.15F, -0.3F);

    public static Vector3f grip() {
        return new Vector3f(GRIP);
    }

    @SuppressWarnings("unchecked")
    public static void draw(AbstractClientPlayer player, Vector3f hand, PoseStack pose,
                            SubmitNodeCollector collector, int light) {
        if (player.isInvisible()) return;
        var renderer = (AvatarRenderer<AbstractClientPlayer>) (Object) Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(player);
        Vector3f along = new Vector3f(hand).sub(SHOULDER);
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        // 腕の模型は+Y側が手先なので、付け根から手へ向ける。長さは付け根に届くように伸ばす
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(along).normalize()));
        pose.scale(0.62F, Math.max(1, Math.min(1.7F, along.length() / 0.7F)), 0.62F);
        pose.translate(0.375F, -0.7F, 0);
        renderer.renderRightHand(pose, collector, light, player.getSkin().body().texturePath(),
                player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        pose.popPose();
    }
}
