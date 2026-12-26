package com.sharkfin.bodymagic.client.mixin;

import com.sharkfin.bodymagic.client.ComboAnim;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 三人称の腕と頭の動き */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Unique
    private void bodymagic$look(int id) {
        float[] p = ComboAnim.thirdPerson(id);
        if (p == null) return;
        rightArm.xRot = Mth.lerp(p[2], rightArm.xRot, p[0]);
        rightArm.yRot = Mth.lerp(p[2], rightArm.yRot, p[1]);
        rightArm.zRot = Mth.lerp(p[2], rightArm.zRot, 0);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void bodymagic$forge(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        float t = ForgeAnim.time(avatar.id);
        if (t < 0) {
            bodymagic$look(avatar.id);
            return;
        }
        float bite = ForgeAnim.bite(t);
        float reach = ForgeAnim.reach(t);
        float shake = ForgeAnim.shake(t);
        // 右手を口元へ。噛む時は頭も下げる
        rightArm.xRot = Mth.lerp(bite, rightArm.xRot, -2.05F + shake);
        rightArm.yRot = Mth.lerp(bite, rightArm.yRot, -0.65F);
        rightArm.zRot = Mth.lerp(bite, rightArm.zRot, shake);
        head.xRot = Mth.lerp(bite, head.xRot, 0.35F + shake);
        head.yRot = Mth.lerp(bite, head.yRot, 0.15F + shake);
        // 右手を前に出して、左手で手首を押さえる
        rightArm.xRot = Mth.lerp(reach, rightArm.xRot, -1.5F + shake);
        rightArm.yRot = Mth.lerp(reach, rightArm.yRot, -0.1F + shake);
        leftArm.xRot = Mth.lerp(reach, leftArm.xRot, -1.3F + shake);
        leftArm.yRot = Mth.lerp(reach, leftArm.yRot, 0.75F);
        // 右腕を外へ大きく振り抜き、刃を出す瞬間に上へ突き上げる
        float out = ForgeAnim.swing(t);
        float thrust = ForgeAnim.thrust(t);
        rightArm.xRot = Mth.lerp(out, rightArm.xRot, -1.45F);
        rightArm.yRot = Mth.lerp(out, rightArm.yRot, 1.25F);
        rightArm.xRot = Mth.lerp(thrust, rightArm.xRot, -2.0F + shake);
        rightArm.yRot = Mth.lerp(thrust, rightArm.yRot, -0.15F);
    }
}
