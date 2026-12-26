package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.blood.Combo;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;

/** コンボの全身の動き。ひじ・ひざ・腰が曲がる。一人称でも同じ体の腕が見える */
final class AttackAnim {
    private static final Identifier LAYER = BodyMagic.id("attack");

    static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, player -> {
            PlayerAnimationController controller = new PlayerAnimationController(player,
                    (c, data, setter) -> PlayState.STOP);
            controller.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
            controller.setFirstPersonConfiguration(new FirstPersonConfiguration(true, true, true, false));
            return controller;
        });
        Combo.listen((entity, step) -> {
            if (entity instanceof Avatar avatar
                    && PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c) {
                c.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, EasingType.EASE_IN_OUT_SINE),
                        BodyMagic.id("combo" + (step + 1)));
            }
        });
    }
}
