package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** 血で作る武器。右クリックで型ごとの技 */
public final class BloodWeapon extends Item {
    public BloodWeapon(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.getCooldowns().isOnCooldown(player.getItemInHand(hand))) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && BloodMagic.weaponSkill(sp, this)) {
            player.getCooldowns().addCooldown(player.getItemInHand(hand), 30);
        }
        return InteractionResult.SUCCESS;
    }
}
