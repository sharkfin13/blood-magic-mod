package com.sharkfin.bodymagic.mixin;

import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.Gun;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 三人称の腕と頭の動き */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bodymagic$forge(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        // 二丁拳銃は両腕を前に伸ばす
        if (Gun.held(player) == Blade.DUAL) {
            rightArm.xRot = -Mth.HALF_PI + head.xRot;
            rightArm.yRot = head.yRot - 0.08F;
            rightArm.zRot = 0;
            leftArm.xRot = -Mth.HALF_PI + head.xRot;
            leftArm.yRot = head.yRot + 0.08F;
            leftArm.zRot = 0;
        }
        float t = ForgeAnim.time(entity.getId());
        if (t < 0) return;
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
        hat.copyFrom(head);
    }
}
