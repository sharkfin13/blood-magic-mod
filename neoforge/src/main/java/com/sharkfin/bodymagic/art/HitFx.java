package com.sharkfin.bodymagic.art;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.BloodBlade;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 血の武器と髪の刀が当たった時の手ごたえ: 画面の揺れ。3回続けて当てると強く揺れて重い音が鳴る */
public final class HitFx {
    private static final Map<UUID, int[]> COMBO = new HashMap<>(); // 最後に当てた時刻と、続けた回数

    private static void hit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getSource().getDirectEntity() != p
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getNewDamage() <= 0) return;
        ItemStack held = p.getMainHandItem();
        if (!(held.getItem() instanceof BloodBlade) && !held.is(BloodRegistry.HAIR_BLADE.get())) return;
        int now = (int) p.serverLevel().getGameTime();
        int[] combo = COMBO.computeIfAbsent(p.getUUID(), id -> new int[]{-100, 0});
        if (combo[0] == now) return; // 1回の振りで何体当たっても1回
        combo[1] = now - combo[0] <= 30 ? combo[1] + 1 : 1;
        combo[0] = now;
        boolean strong = combo[1] % 3 == 0;
        if (strong) {
            Meter.sound(p.serverLevel(), event.getEntity().position(), SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.7F);
        }
        PacketDistributor.sendToPlayer(p, new Net.Shake(strong ? 10 : 4));
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(HitFx::hit);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> COMBO.clear());
    }
}
