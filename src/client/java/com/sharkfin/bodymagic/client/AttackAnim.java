package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.blood.Combo;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;

/** コンボの全身の動き。ひじ・ひざ・腰が曲がる */
final class AttackAnim {
    private static final Identifier LAYER = BodyMagic.id("attack");

    static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, player -> {
            PlayerAnimationController controller = new PlayerAnimationController(player,
                    (c, data, setter) -> PlayState.STOP);
            // 一人称は ComboAnim の手の動きを使う
            controller.setFirstPersonMode(FirstPersonMode.NONE);
            return controller;
        });
        Combo.listen((entity, step) -> {
            if (entity instanceof Avatar avatar
                    && PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c) {
                c.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(1, EasingType.EASE_IN_OUT_SINE),
                        BodyMagic.id("combo" + (step + 1)));
            }
        });
    }
}
