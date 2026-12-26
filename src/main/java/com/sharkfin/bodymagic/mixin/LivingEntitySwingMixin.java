package com.sharkfin.bodymagic.mixin;

import com.sharkfin.bodymagic.blood.Combo;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 腕を振ったことをコンボに伝える */
@Mixin(LivingEntity.class)
public class LivingEntitySwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"))
    private void bodymagic$combo(InteractionHand hand, boolean updateSelf, CallbackInfo ci) {
        Combo.swing((LivingEntity) (Object) this, hand);
    }
}
