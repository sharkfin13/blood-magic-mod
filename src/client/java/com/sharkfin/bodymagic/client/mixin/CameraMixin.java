package com.sharkfin.bodymagic.client.mixin;

import com.sharkfin.bodymagic.client.ComboAnim;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 斬った瞬間に視点を少し揺らす */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void bodymagic$shake(CallbackInfo ci) {
        float[] s = ComboAnim.shake();
        if (s != null) setRotation(yRot + s[0], xRot + s[1]);
    }
}
