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
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Unique
    private void bodymagic$combo(int id) {
        float[] p = ComboAnim.thirdPerson(id);
        if (p == null) return;
        float k = p[5];
        rightArm.xRot = Mth.lerp(k, rightArm.xRot, p[0]);
        rightArm.yRot = Mth.lerp(k, rightArm.yRot, p[1]);
        rightArm.zRot = Mth.lerp(k, rightArm.zRot, 0);
        if (p[2] == 0 && p[4] == 0) return; // 眺める時は右腕だけ
        leftArm.xRot = Mth.lerp(k, leftArm.xRot, p[2]);
        leftArm.yRot = Mth.lerp(k, leftArm.yRot, p[3]);
        // 腰をひねって、肩の位置も一緒に回す
        body.yRot = Mth.lerp(k, body.yRot, p[4]);
        head.yRot += p[4] * k * 0.15F;
        rightArm.x = -Mth.cos(body.yRot) * 5;
        rightArm.z = Mth.sin(body.yRot) * 5;
        leftArm.x = Mth.cos(body.yRot) * 5;
        leftArm.z = -Mth.sin(body.yRot) * 5;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void bodymagic$forge(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        float t = ForgeAnim.time(avatar.id);
        if (t < 0) {
            bodymagic$combo(avatar.id);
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
