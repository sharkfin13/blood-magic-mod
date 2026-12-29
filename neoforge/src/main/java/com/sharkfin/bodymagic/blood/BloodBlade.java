package com.sharkfin.bodymagic.blood;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;

import java.util.function.Consumer;

/** 血を固めた武器。鋭いけど脆く、使い続けると砕けて血に戻る */
public class BloodBlade extends SwordItem {
    private final Blade blade;

    public BloodBlade(Blade blade, Properties properties) {
        super(Tiers.IRON, properties);
        this.blade = blade;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return blade.uses;
    }

    /** 銃は撃つたびに耐久が減るので、そのたびに持ち直す動きが出ないようにする */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        if (blade.isGun() && !slotChanged && oldStack.is(newStack.getItem())) return false;
        return super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
    }

    /** 鉄で直せないようにする */
    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return false;
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<Item> onBroken) {
        if (entity instanceof ServerPlayer p && !p.isCreative() && stack.getDamageValue() + amount >= blade.uses) {
            var level = p.serverLevel();
            var hand = p.position().add(0, p.getBbHeight() * 0.6, 0).add(p.getLookAngle().scale(0.6));
            level.sendParticles(BloodRegistry.DROP.get(), hand.x, hand.y, hand.z, 40, 0.35, 0.35, 0.35, 0);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2F, 0.7F);
            p.displayClientMessage(Component.literal(blade.label + "が砕けた").withStyle(style -> style.withColor(0xFF6070)), true);
        }
        return amount;
    }
}
