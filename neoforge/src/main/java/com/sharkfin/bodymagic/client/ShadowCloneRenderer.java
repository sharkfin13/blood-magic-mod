package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.shadow.ShadowCloneEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 影分身の描画。目だけ光る */
final class ShadowCloneRenderer extends GeoEntityRenderer<ShadowCloneEntity> {
    ShadowCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(
                ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "shadow_clone")));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        withScale(0.9375F);
        shadowRadius = 0.6F;
        shadowStrength = 1F;
    }

    /** GeckoLibは生き物以外の向きを回さないので、ここで体の向きを合わせる */
    @Override
    public void render(ShadowCloneEntity clone, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-clone.getViewYRot(partialTick)));
        super.render(clone, entityYaw, partialTick, pose, buffers, light);
        pose.popPose();
    }
}
