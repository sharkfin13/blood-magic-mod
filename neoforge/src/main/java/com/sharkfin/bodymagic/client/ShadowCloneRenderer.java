package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.shadow.ShadowCloneEntity;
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
}
