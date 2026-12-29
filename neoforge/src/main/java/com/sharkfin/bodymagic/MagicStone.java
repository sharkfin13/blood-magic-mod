package com.sharkfin.bodymagic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** クリエイティブ専用。右クリックで能力を選ぶ画面を開く */
public final class MagicStone extends Item {
    public MagicStone(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            if (p.isCreative()) PacketDistributor.sendToPlayer(p, new Net.OpenMenu(0));
            else p.displayClientMessage(Component.literal("この石はクリエイティブでだけ使える")
                    .withStyle(style -> style.withColor(0xB490F0)), true);
            p.getCooldowns().addCooldown(this, 10);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
