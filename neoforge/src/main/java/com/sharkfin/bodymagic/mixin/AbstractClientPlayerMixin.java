package com.sharkfin.bodymagic.mixin;

import com.sharkfin.bodymagic.client.ShadowSkin;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 影を纏っている人のスキンを黒くする */
@Mixin(AbstractClientPlayer.class)
public class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void bodymagic$shadowSkin(CallbackInfoReturnable<PlayerSkin> info) {
        info.setReturnValue(ShadowSkin.apply((AbstractClientPlayer) (Object) this, info.getReturnValue()));
    }
}
