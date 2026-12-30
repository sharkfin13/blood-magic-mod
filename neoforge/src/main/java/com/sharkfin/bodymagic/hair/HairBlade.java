package com.sharkfin.bodymagic.hair;

import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.ItemStack;

/** 髪を固めた刀。使うほど傷んで、切れた分の髪は戻らない */
public class HairBlade extends SwordItem {
    public static final int USES = 40;

    public HairBlade(Properties properties) {
        super(Tiers.IRON, properties);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return USES;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return false;
    }
}
