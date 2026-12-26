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
    /** 柄を握る位置と、そこから見たひじの向き(画面の右下・手前) */
    private static final Vector3f GRIP = new Vector3f(0.61F, -0.43F, -0.77F);
    private static final Vector3f ELBOW = new Vector3f(0.26F, -0.62F, 0.34F);

    @SuppressWarnings("unchecked")
    public static void draw(AbstractClientPlayer player, PoseStack pose, SubmitNodeCollector collector, int light) {
        if (player.isInvisible()) return;
        var renderer = (AvatarRenderer<AbstractClientPlayer>) (Object) Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(player);
        pose.pushPose();
        pose.translate(GRIP.x, GRIP.y, GRIP.z);
        // 腕の模型は+Y側が手先なので、ひじから手へ向ける
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(ELBOW).negate().normalize()));
        pose.scale(0.68F, 1.25F, 0.68F); // 少し細く長くして、武器を隠さず、付け根は画面の外へ
        pose.translate(0.375F, -0.7F, 0);
        renderer.renderRightHand(pose, collector, light, player.getSkin().body().texturePath(),
                player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        pose.popPose();
    }
}
